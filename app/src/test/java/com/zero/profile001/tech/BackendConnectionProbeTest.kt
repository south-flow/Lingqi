package com.zero.profile001.tech

import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 隔离本机 HTTP 服务，仅使用现有 JDK API，不新增测试依赖。 */
class BackendConnectionProbeTest {
    private lateinit var server: ServerSocket
    private lateinit var worker: Thread
    private lateinit var base: String
    private val requests = CopyOnWriteArrayList<List<String>>()
    @Volatile private var responseCode = 200
    @Volatile private var responseBody = ""
    @Volatile private var responseHeaders = ""
    private val healthy = """{"success":true,"data":{"status":"ok","device":"cuda","models":{},"llm":{"configured":false}}}"""

    @Before fun startServer() {
        server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        base = "http://127.0.0.1:${server.localPort}"
        worker = thread(isDaemon = true, name = "backend-probe-test") {
            while (!server.isClosed) {
                runCatching {
                    server.accept().use { socket ->
                        socket.soTimeout = 2000
                        val reader = socket.getInputStream().bufferedReader()
                        val headers = mutableListOf<String>()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            headers += line
                        }
                        requests += headers
                        val body = responseBody.toByteArray(Charsets.UTF_8)
                        val head = "HTTP/1.1 $responseCode Test\r\nContent-Length: ${body.size}\r\nConnection: close\r\n$responseHeaders\r\n"
                        socket.getOutputStream().apply {
                            write(head.toByteArray(Charsets.UTF_8))
                            write(body)
                            flush()
                        }
                    }
                }
            }
        }
    }

    @After fun stopOwnServer() {
        server.close()
        worker.join(3000)
    }

    @Test fun probesDraftPrefixWithGetAndWithoutCredentials() {
        responseBody = healthy
        val result = BackendConnectionProbe().check("$base/proxy")
        assertTrue(result.message, result.connected)
        assertEquals("GET /proxy/healthy HTTP/1.1", requests.single().first())
        assertFalse(requests.single().any { it.startsWith("Authorization:", ignoreCase = true) })
        assertTrue(result.message.contains("cuda"))
    }

    @Test fun rejectsUnrelatedServiceEvenWithHttp200() {
        responseBody = """{"status":"ok"}"""
        assertFalse(BackendConnectionProbe().check(base).connected)
    }

    @Test fun rejectsHtmlInsteadOfBackendJson() {
        responseBody = "<html>Sign in to Wi-Fi</html>"
        assertFalse(BackendConnectionProbe().check(base).connected)
    }

    @Test fun reportsWrongPortOrPath() {
        responseCode = 404
        responseBody = "{}"
        val result = BackendConnectionProbe().check(base)
        assertFalse(result.connected)
        assertTrue(result.message.contains("404"))
    }

    @Test fun doesNotFollowRedirectToAnotherServer() {
        responseCode = 302
        responseHeaders = "Location: $base/other\r\n"
        assertFalse(BackendConnectionProbe().check(base).connected)
        assertEquals(1, requests.size)
    }

    @Test fun rejectsFailureEnvelope() {
        responseBody = """{"success":false,"data":{"status":"ok","models":{},"llm":{}}}"""
        assertFalse(BackendConnectionProbe().check(base).connected)
    }
}
