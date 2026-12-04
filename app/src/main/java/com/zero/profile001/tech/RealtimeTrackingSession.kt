package com.zero.profile001.tech

/** 实时跟踪会话：负责 WebSocket 帧流、控制优先队列与重定位策略执行。 */

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong

internal fun needsTrackingRelocalization(frame: TrackingFrameResult, baseline: Double?): Boolean {
    val area = frame.areaRatio
    if (!area.isFinite() || area <= 0.0 || area > 1.0) return true
    if (frame.relocalized) return false
    if (frame.driftPixels > 26.0) return true
    return baseline?.takeIf { it > 0.0 }?.let { area / it !in 0.6..1.8 } ?: false
}

class RealtimeTrackingSession(
    private val okHttpClient: OkHttpClient,
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val onStatus: (String) -> Unit,
    private val onFrameResult: (TrackingFrameResult) -> Unit
) {
    private var socket: WebSocket? = null
    private var frameJob: Job? = null
    private val frameId = AtomicLong(0L)
    private val backpressure = FrameBackpressure()
    @Volatile private var currentControlName = ""
    @Volatile private var connected = false
    private var lastAcceptedAnchor: UiAnchorState? = null
    private var lastAcceptedNormAnchor: Pair<Float, Float>? = null
    private var baselineAreaRatio: Double? = null
    private var lastRelocalizeTs: Long = 0L
    private var currentFrameIntervalMs: Long = 90L // 约11 FPS，动态调整在 10-15 FPS 区间
    private var lastFrameSentAt: Long = 0L
    private var lastStatusTs: Long = 0L
    private var lastFrameAckTs: Long = 0L
    private var lastFrameCache: String? = null
    private val controlQueue = ConcurrentLinkedQueue<String>()
    private val frameQueue = ConcurrentLinkedQueue<String>()

    fun connect(sessionId: String) {
        val request = Request.Builder()
            .url(TechRouteConfig.WS_BASE_URL.trimEnd('/') + "/ws/tracking/$sessionId")
            .apply { AccountSession.tokenFor(TechRouteConfig.HTTP_BASE_URL).takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") } }
            .build()
        socket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                connected = true
                onStatus("WebSocket 已连接")
                lastStatusTs = System.currentTimeMillis()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch(Dispatchers.Main.immediate) {
                    val obj = runCatching { JSONObject(text) }.getOrNull() ?: return@launch
                    if (obj.optString("type") == "tracking_result") {
                        backpressure.acknowledge(obj.optLong("frame_id"))
                        if (currentControlName.isNotEmpty() && obj.optString("control") != currentControlName) return@launch
                        lastFrameAckTs = System.currentTimeMillis()
                        val imgW = obj.optInt("image_width", 0)
                        val imgH = obj.optInt("image_height", 0)
                        val cx = obj.optDouble("center_x", 0.0)
                        val cy = obj.optDouble("center_y", 0.0)
                        val normX = if (obj.has("center_norm_x")) {
                            obj.optDouble("center_norm_x", 0.5).toFloat().coerceIn(0f, 1f)
                        } else if (imgW > 0) {
                            (cx / imgW.toDouble()).toFloat().coerceIn(0f, 1f)
                        } else 0.5f
                        val normY = if (obj.has("center_norm_y")) {
                            obj.optDouble("center_norm_y", 0.5).toFloat().coerceIn(0f, 1f)
                        } else if (imgH > 0) {
                            (cy / imgH.toDouble()).toFloat().coerceIn(0f, 1f)
                        } else 0.5f
                        val bboxArr = obj.optJSONArray("bbox_norm")
                        val bboxNorm = if (bboxArr != null && bboxArr.length() == 4) {
                            List(4) { i -> bboxArr.optDouble(i, 0.0).toFloat().coerceIn(0f, 1f) }
                        } else emptyList()
                        val polyArr = obj.optJSONArray("polygon_norm")
                        val polyNorm = buildList {
                            if (polyArr != null) {
                                for (i in 0 until polyArr.length()) {
                                    val pt = polyArr.optJSONArray(i) ?: continue
                                    if (pt.length() >= 2) {
                                        add(
                                            pt.optDouble(0, 0.0).toFloat().coerceIn(0f, 1f) to
                                                pt.optDouble(1, 0.0).toFloat().coerceIn(0f, 1f)
                                        )
                                    }
                                }
                            }
                        }
                        val raw = TrackingFrameResult(
                            frameId = obj.optLong("frame_id"),
                            confidence = obj.optDouble("confidence", 0.0),
                            centerX = cx,
                            centerY = cy,
                            areaRatio = obj.optDouble("area_ratio", 0.0),
                            driftPixels = obj.optDouble("drift_pixels", 0.0),
                            relocalized = obj.optBoolean("relocalized", false),
                            centerNormX = normX,
                            centerNormY = normY,
                            bboxNorm = bboxNorm,
                            polygonNorm = polyNorm,
                            imageWidth = imgW,
                            imageHeight = imgH,
                            groundingSource = obj.optString("grounding_source", ""),
                            errorCode = obj.optString("error_code", "")
                        )
                        val filtered = withAnchorSmoothing(raw)
                        onFrameResult(filtered)
                        maybeRelocalize(filtered)
                    } else if (obj.optString("type") == "status") {
                        lastStatusTs = System.currentTimeMillis()
                        onStatus(obj.optString("message", "后端状态更新"))
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                connected = false
                frameJob?.cancel()
                onStatus("WebSocket失败：${t.message ?: t.javaClass.simpleName}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                connected = false
                frameJob?.cancel()
                onStatus("WebSocket已关闭")
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                connected = false
                frameJob?.cancel()
                webSocket.close(code, reason)
            }
        })
    }

    fun startFrameStreaming(frameProvider: () -> Bitmap?) {
        frameJob?.cancel()
        frameJob = scope.launch(Dispatchers.IO) {
            var lastCameraHint = System.currentTimeMillis()
            while (isActive) {
                if (backpressure.expired(System.currentTimeMillis())) {
                    onStatus("推理超过两分钟未响应，请退出后重新开始")
                    socket?.cancel()
                    break
                }
                if (!connected || backpressure.busy()) {
                    flushQueues()
                    delay(100)
                    continue
                }
                // PreviewView.getBitmap() checks the UI thread. Encoding and sending stay on IO.
                val bitmap = withContext(Dispatchers.Main.immediate) { frameProvider() }
                if (bitmap == null && System.currentTimeMillis() - lastCameraHint > 5000) {
                    onStatus("等待有效相机画面，请确认相机权限并对准明亮设备")
                    lastCameraHint = System.currentTimeMillis()
                }
                bitmap?.let { bmp ->
                    val id = frameId.incrementAndGet()
                    val payload = JSONObject().apply {
                        put("type", "frame")
                        put("frame_id", id)
                        put("ts", System.currentTimeMillis())
                        put("image_b64", bitmapToBase64Jpeg(bmp))
                    }
                    val payloadStr = payload.toString()
                    lastFrameCache = payloadStr
                    enqueueFrame(payloadStr)
                }
                flushQueues()
                applyAdaptiveFramePolicy()
                delay(currentFrameIntervalMs)
            }
        }
    }

    private fun requestRelocalize(reason: String, centerX: Double, centerY: Double) {
        val payload = JSONObject().apply {
            put("type", "relocalize")
            put("reason", reason)
            put("hint_center_x", centerX)
            put("hint_center_y", centerY)
            put("ts", System.currentTimeMillis())
        }
        enqueueControl(payload.toString())
    }

    fun requestRelocalizeNormalized(reason: String, normX: Float, normY: Float) {
        lastAcceptedAnchor = null
        lastAcceptedNormAnchor = null
        baselineAreaRatio = null
        val payload = JSONObject().apply {
            put("type", "relocalize")
            put("reason", reason)
            put("hint_norm_x", normX.coerceIn(0f, 1f).toDouble())
            put("hint_norm_y", normY.coerceIn(0f, 1f).toDouble())
            put("ts", System.currentTimeMillis())
        }
        enqueueControl(payload.toString())
    }

    fun switchTargetControl(control: StructuredControl) {
        currentControlName = control.control
        frameQueue.clear()
        lastAcceptedAnchor = null
        lastAcceptedNormAnchor = null
        baselineAreaRatio = null
        val payload = JSONObject().apply {
            put("type", "switch_control")
            put("control", control.control)
            put("spatial_description", control.spatialDescription)
            put("steps", JSONArray(control.steps))
            put("ts", System.currentTimeMillis())
        }
        enqueueControl(payload.toString())
    }

    // SAM2 首帧点提示扰动：在 ±3px 生成多点，提升小目标首帧分割稳定性。
    fun initializeMaskWithPointPerturbation(centerX: Double, centerY: Double) {
        val points = mutableListOf<JSONObject>()
        val deltas = listOf(-3, 0, 3)
        for (dx in deltas) {
            for (dy in deltas) {
                points += JSONObject().apply {
                    put("x", centerX + dx)
                    put("y", centerY + dy)
                }
            }
        }
        val payload = JSONObject().apply {
            put("type", "init_points")
            put("strategy", "point_jitter")
            put("points", org.json.JSONArray(points))
            put("ts", System.currentTimeMillis())
        }
        enqueueControl(payload.toString())
    }

    fun stop() {
        connected = false
        backpressure.reset()
        frameJob?.cancel()
        frameJob = null
        socket?.close(1000, "client stop")
        socket = null
        lastAcceptedAnchor = null
        lastAcceptedNormAnchor = null
        baselineAreaRatio = null
        controlQueue.clear()
        frameQueue.clear()
    }

    // EMA + jump rejection：在视频抖动/误检时保持 UI 锚点与轮廓平滑稳定。
    private fun withAnchorSmoothing(frame: TrackingFrameResult): TrackingFrameResult {
        if (frame.errorCode.isNotBlank() || frame.confidence <= 0.0 || frame.areaRatio <= 0.0) {
            lastAcceptedAnchor = null
            lastAcceptedNormAnchor = null
            baselineAreaRatio = null
            return frame
        }
        val candidate = UiAnchorState(frame.centerX.toFloat(), frame.centerY.toFloat(), isRejected = false)
        val baseline = baselineAreaRatio
        if ((baseline == null || frame.relocalized) && frame.areaRatio > 0.0 && frame.areaRatio <= 1.0) {
            baselineAreaRatio = frame.areaRatio
        } else if (baseline != null && frame.areaRatio > 0.0 && !frame.relocalized) {
            val ratio = frame.areaRatio / baseline
            // 面积波动控制：0.5x ~ 2.0x，超过视为传播失效，回退到上一帧。
            if (ratio < 0.5 || ratio > 2.0) {
                val previous = lastAcceptedAnchor
                val prevNorm = lastAcceptedNormAnchor
                if (previous != null && prevNorm != null) {
                    return frame.copy(
                        centerX = previous.x.toDouble(),
                        centerY = previous.y.toDouble(),
                        centerNormX = prevNorm.first,
                        centerNormY = prevNorm.second
                    )
                }
            }
        }
        val previous = lastAcceptedAnchor ?: run {
            lastAcceptedAnchor = candidate
            lastAcceptedNormAnchor = frame.centerNormX to frame.centerNormY
            return frame
        }
        val prevNorm = lastAcceptedNormAnchor ?: (frame.centerNormX to frame.centerNormY)
        val maxJumpPx = 180.0
        if (candidate.pixelDriftTo(previous) > maxJumpPx && !frame.relocalized) {
            return frame.copy(
                centerX = previous.x.toDouble(),
                centerY = previous.y.toDouble(),
                centerNormX = prevNorm.first,
                centerNormY = prevNorm.second
            )
        }
        val alpha = 0.65f
        val smoothX = alpha * candidate.x + (1f - alpha) * previous.x
        val smoothY = alpha * candidate.y + (1f - alpha) * previous.y
        val smoothNormX = (alpha * frame.centerNormX + (1f - alpha) * prevNorm.first).coerceIn(0f, 1f)
        val smoothNormY = (alpha * frame.centerNormY + (1f - alpha) * prevNorm.second).coerceIn(0f, 1f)
        val dxNorm = smoothNormX - frame.centerNormX
        val dyNorm = smoothNormY - frame.centerNormY
        val shiftedBbox = if (frame.bboxNorm.size == 4) {
            listOf(
                (frame.bboxNorm[0] + dxNorm).coerceIn(0f, 1f),
                (frame.bboxNorm[1] + dyNorm).coerceIn(0f, 1f),
                (frame.bboxNorm[2] + dxNorm).coerceIn(0f, 1f),
                (frame.bboxNorm[3] + dyNorm).coerceIn(0f, 1f)
            )
        } else frame.bboxNorm
        val shiftedPoly = frame.polygonNorm.map { (px, py) ->
            (px + dxNorm).coerceIn(0f, 1f) to (py + dyNorm).coerceIn(0f, 1f)
        }
        lastAcceptedAnchor = UiAnchorState(smoothX, smoothY, isRejected = false)
        lastAcceptedNormAnchor = smoothNormX to smoothNormY
        return frame.copy(
            centerX = smoothX.toDouble(),
            centerY = smoothY.toDouble(),
            centerNormX = smoothNormX,
            centerNormY = smoothNormY,
            bboxNorm = shiftedBbox,
            polygonNorm = shiftedPoly
        )
    }

    private fun maybeRelocalize(frame: TrackingFrameResult) {
        if (frame.errorCode.isNotBlank()) return
        val now = System.currentTimeMillis()
        // Molmo2 最小触发间隔强制 >= 2s
        if (now - lastRelocalizeTs < 2000) return
        // 触发条件：漂移过大或 mask 面积异常。
        if (!needsTrackingRelocalization(frame, baselineAreaRatio)) return
        lastRelocalizeTs = now
        // 自适应提示点：漂移/遮挡时用当前 mask 中心作为重捕获提示。
        requestRelocalize(
            reason = "auto_reloc drift=${"%.1f".format(frame.driftPixels)} area=${"%.2f".format(frame.areaRatio)}",
            centerX = frame.centerX,
            centerY = frame.centerY
        )
        onStatus("跟踪丢失，正在重新定位…")
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun enqueueControl(payload: String) {
        controlQueue.add(payload)
    }

    private fun enqueueFrame(payload: String) {
        // 视频帧降级策略：队列只保留最新几帧，避免阻塞控制指令
        while (frameQueue.size >= 3) {
            frameQueue.poll()
        }
        frameQueue.add(payload)
    }

    private fun flushQueues() {
        val ws = socket ?: return
        if (!connected) return
        // 控制消息优先发送
        while (true) {
            val ctrl = controlQueue.poll() ?: break
            ws.send(ctrl)
        }
        // 再发送一帧，限制发送节奏
        val now = System.currentTimeMillis()
        if (!backpressure.busy() && now - lastFrameSentAt >= currentFrameIntervalMs) {
            val frame = frameQueue.poll()
            if (frame != null) {
                val id = JSONObject(frame).getLong("frame_id")
                if (!backpressure.acquire(id, now)) return
                if (!ws.send(frame)) {
                    backpressure.acknowledge(id)
                    onStatus("视频帧发送失败，请重新开始")
                    return
                }
                lastFrameSentAt = now
            }
        }
    }

    private fun applyAdaptiveFramePolicy() {
        val now = System.currentTimeMillis()
        val staleness = if (lastFrameAckTs > 0) now - lastFrameAckTs else 0L
        val statusGap = if (lastStatusTs > 0) now - lastStatusTs else 0L
        val overloaded = staleness > 200L || statusGap > 200L
        currentFrameIntervalMs = if (overloaded) {
            // 超过 200ms 触发自动降帧 + 缓存保底
            100L // 降到约10 FPS
        } else {
            67L // 提升到约15 FPS
        }
    }
}
