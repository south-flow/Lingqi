package com.zero.profile001.tech

import org.junit.Assert.*
import org.junit.Test

class BackendAddressTest {
    @Test fun acceptsLanAddressWithoutScheme() {
        assertEquals("http://192.168.1.12:8000", BackendAddress.normalize(" 192.168.1.12:8000/ "))
    }

    @Test fun preservesHttpsAndProxyPrefix() {
        assertEquals("https://backend.example.com/techroute", BackendAddress.normalize("HTTPS://Backend.Example.com/techroute/"))
        assertEquals("wss://backend.example.com/techroute", BackendAddress.websocketBase("https://backend.example.com/techroute/"))
    }

    @Test fun supportsEmulatorUsbAndIpv6() {
        assertEquals("ws://10.0.2.2:8000", BackendAddress.websocketBase("10.0.2.2:8000"))
        assertEquals("http://127.0.0.1:8000", BackendAddress.normalize("127.0.0.1:8000"))
        assertEquals("http://[::1]:8000", BackendAddress.normalize("http://[::1]:8000/"))
    }

    @Test fun rejectsInvalidOrMisleadingAddresses() {
        listOf("", " ", "ftp://example.com", "http://", "192.168.1.1:99999", "192.168.1.1:0", "http://0.0.0.0:8000", "http://[::]:8000", "http://bad host:8000", "http:\\example.com").forEach {
            assertTrue("Should reject $it", runCatching { BackendAddress.normalize(it) }.isFailure)
        }
    }

    @Test fun rejectsCredentialsParametersAndHealthPage() {
        listOf("http://user:password@example.com", "https://example.com?token=example", "http://example.com/#help", "http://example.com:8000/healthy", "http://example.com/docs").forEach {
            assertTrue("Should reject $it", runCatching { BackendAddress.normalize(it) }.isFailure)
        }
    }
}
