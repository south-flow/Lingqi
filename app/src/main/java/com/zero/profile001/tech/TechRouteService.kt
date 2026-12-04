package com.zero.profile001.tech

/** 技术主服务：统一编排说明书解析、3D重建、多视角定位与实时引导请求。 */

import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.zero.profile001.data.LocalAppStore
import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.acos
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class TechRouteService(
    private val httpClient: OkHttpClient
) {
    suspend fun buildStructuredKnowledgeFromManual(
        context: Context,
        uri: Uri
    ): StructuredManualKnowledge? = buildStructuredKnowledgeFromManual(context, listOf(uri))

    suspend fun buildStructuredKnowledgeFromManual(
        context: Context,
        uris: List<Uri>
    ): StructuredManualKnowledge? {
        if (uris.isEmpty()) return null
        // 说明书导入是“端上多源预处理（多图/文本PDF/扫描PDF渲染/视频抽帧）+后端结构化”的组合：
        val ingestPayload = buildIngestRequest(context, uris)
        val create = callTechRouteHttp("/v2/manual/ingest", ingestPayload, showFailure = true) ?: return null
        val taskId = create.optString("task_id")
        val manualId = create.optString("manual_id")
        if (taskId.isBlank()) return null

        val knowledgeObj = waitTaskResult(taskId, showFailure = true) { status ->
            val result = status.optJSONObject("result")
            result?.optJSONObject("knowledge")
                ?: manualId.takeIf { it.isNotBlank() }?.let {
                    callTechRouteHttpGet("/v2/manual/knowledge/$it")?.optJSONObject("knowledge")
                }
        } ?: return null

        if (manualId.isNotBlank()) {
            TechRouteKnowledgeStore.latestManualId = manualId
        }

        return parseKnowledge(knowledgeObj)?.also { knowledge ->
            TechRouteKnowledgeStore.latestKnowledge = knowledge
            LocalAppStore(context).saveDeviceKnowledge(knowledge, manualId.ifBlank { null })
        }
    }

    suspend fun lookupManualByBarcode(
        context: Context,
        rawValue: String
    ): StructuredManualKnowledge? {
        val code = rawValue.trim()
        if (code.isBlank()) return null
        val payload = JSONObject().apply { put("raw_value", code) }
        val resp = callTechRouteHttp("/v2/manual/lookup_barcode", payload) ?: return null
        val manualId = resp.optString("manual_id")
        val knowledgeObj = resp.optJSONObject("knowledge") ?: return null
        if (manualId.isNotBlank()) {
            TechRouteKnowledgeStore.latestManualId = manualId
        }
        return parseKnowledge(knowledgeObj)?.also { knowledge ->
            TechRouteKnowledgeStore.latestKnowledge = knowledge
            LocalAppStore(context).saveDeviceKnowledge(knowledge, manualId.ifBlank { null })
        }
    }

    fun checkBackendHealth(): Pair<Boolean, String> {
        val obj = callTechRouteHttpGet("/healthy") ?: return false to "无法连接 ${TechRouteConfig.HTTP_BASE_URL}"
        val status = obj.optString("status")
        val llmObj = obj.optJSONObject("llm")
        val configured = llmObj?.optBoolean("configured", false) ?: false
        val model = llmObj?.optString("model").orEmpty()
        val agent = obj.optJSONObject("agentarts")
        val qaStatus = if (agent?.optBoolean("selected") == true) {
            if (agent.optBoolean("configured")) "AgentArts 已配置，实际接通以问答结果为准"
            else "AgentArts 尚缺调用配置"
        } else "问答使用本地检索或原有模型，未选择 AgentArts"
        return if (status == "ok") {
            true to "连接正常。$qaStatus（视觉/原有模型：${model.ifBlank { "默认" }}，密钥：${if (configured) "已配置" else "未配置"}）"
        } else {
            false to "健康检查返回异常状态：$status"
        }
    }

    fun updateBackendRuntimeConfig(apiKey: String?, baseUrl: String = TechRouteConfig.HTTP_BASE_URL): Boolean {
        val key = apiKey?.trim().orEmpty()
        if (key.isBlank()) return false
        val payload = JSONObject().apply { put("llm_api_key", key) }
        return callTechRouteHttp("/v2/config/runtime", payload, baseUrl) != null
    }

    suspend fun ragAnswer(
        question: String,
        manualId: String? = TechRouteKnowledgeStore.latestManualId
    ): String? {
        if (manualId.isNullOrBlank() || question.isBlank()) return null
        val payload = JSONObject().apply {
            put("manual_id", manualId)
            put("query", question)
            put("top_k", 4)
            put("use_rag", true)
        }
        // A failed cloud workflow must not silently fall through to a different chatbot.
        val resp = callTechRouteHttp("/v2/manual/rag/query", payload)
            ?: return "说明书问答未完成，请检查后端或 AgentArts 工作流状态后重试。"
        return formatRagAnswer(resp)
    }

    internal fun formatRagAnswer(resp: JSONObject): String? {
        val answer = resp.optString("answer").ifBlank { return null }
        val source = when (resp.optString("provider")) {
            "agentarts" -> "华为云 AgentArts"
            "local_agents" -> "本地角色编排（非 AgentArts 云端）"
            "external_llm" -> "外部大模型"
            else -> "本地说明书检索"
        }
        val evidence = resp.optJSONArray("evidence") ?: resp.optJSONArray("citations")
        val excerpts = if (evidence == null) "" else (0 until evidence.length()).mapNotNull { i ->
            val item = evidence.optJSONObject(i) ?: return@mapNotNull null
            val page = item.optInt("page_no", 0)
            val location = if (page > 0) "第 ${page} 页" else "页码未知"
            val text = item.optString("text").ifBlank { item.optString("control") }
            if (text.isBlank()) null else "[$location] $text"
        }.joinToString("\n")
        val execution = if (resp.isNull("execution_id")) "" else resp.optString("execution_id")
        val localRun = resp.optString("local_run_id")
        return "$answer\n\n回答来源：$source" +
            (if (resp.optString("fallback_reason") == "model_unavailable") "\n大模型暂不可用，已使用本地说明书检索。" else "") +
            (if (execution.isNotBlank()) "\n云端执行编号：$execution" else "") +
            (if (localRun.isNotBlank()) "\n本地运行编号：$localRun" else "") +
            (if (excerpts.isNotBlank()) "\n\n检索参考（不代表逐句引用）：\n$excerpts" else "")
    }

    suspend fun runThreeDModelingPipeline(
        knowledge: StructuredManualKnowledge?,
        frameDataUrls: List<String>,
        captureMode: String = "orbit",
        onProgress: (String) -> Unit = {}
    ): ThreeDModelingResult? {
        if (frameDataUrls.isEmpty()) return null
        val effectiveKnowledge = knowledge ?: fallbackKnowledge()
        val reconstruction = createReconstructionJob(effectiveKnowledge, frameDataUrls, onProgress, captureMode)
        if (reconstruction.length() == 0) return null
        val realGeometry = reconstruction.optString("geometry_source") in setOf("colmap_sparse", "colmap_dense_mesh")
        val localized = when {
            effectiveKnowledge.controls.isEmpty() -> emptyList()
            !realGeometry -> emptyList()
            reconstruction.optBoolean("anchor_localization") -> localizeFromCapturedViews(effectiveKnowledge, reconstruction)
            else -> emptyList()
        }
        // Template coordinates are illustrative; only calibrated captured views may create measured anchors.
        val meshJson = reconstruction.optJSONObject("mesh_data")
            ?: reconstruction.optString("reconstruction_id").takeIf { it.isNotBlank() }?.let { rid ->
                callTechRouteHttpGet("/v2/reconstruction/$rid/mesh")?.optJSONObject("mesh_data")
            }
        return buildModelingResult(effectiveKnowledge, reconstruction, localized, meshJson)
    }

    suspend fun startRealtimeGuide(
        knowledge: StructuredManualKnowledge,
        targetControl: StructuredControl
    ): RealtimeGuideStartResult? {
        val task = comprehendTask(knowledge, targetControl)
        val payload = JSONObject().apply {
            put("pipeline", "andesgpt+molmo2+sam2")
            put("device_name", knowledge.deviceName)
            put("control", targetControl.control)
            put("spatial_description", targetControl.spatialDescription)
            put("anchor_ref", targetControl.anchorRef)
            put("task_repr", task)
        }
        val resp = callTechRouteHttp("/v1/tracking/sam2/start", payload) ?: return null
        return RealtimeGuideStartResult(
            sessionId = resp.optString("session_id").ifBlank { "local-${System.currentTimeMillis()}" },
            confidence = resp.optDouble("confidence", 0.88),
            fpsText = resp.optString("fps", "6-12 FPS"),
            initialPointX = resp.takeIf { it.has("point_x") }?.optDouble("point_x"),
            initialPointY = resp.takeIf { it.has("point_y") }?.optDouble("point_y")
        )
    }

    fun triangulateAnchor(observations: List<CameraObservation>): Anchor3D? {
        if (observations.size < 2) return null
        var a00 = 0.0
        var a01 = 0.0
        var a02 = 0.0
        var a11 = 0.0
        var a12 = 0.0
        var a22 = 0.0
        var b0 = 0.0
        var b1 = 0.0
        var b2 = 0.0
        observations.forEach { obs ->
            val (ox, oy, oz) = obs.rayOrigin
            var (dx, dy, dz) = obs.rayDirection
            val norm = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6)
            dx /= norm
            dy /= norm
            dz /= norm
            val m00 = 1.0 - dx * dx
            val m01 = -dx * dy
            val m02 = -dx * dz
            val m11 = 1.0 - dy * dy
            val m12 = -dy * dz
            val m22 = 1.0 - dz * dz
            a00 += m00; a01 += m01; a02 += m02
            a11 += m11; a12 += m12; a22 += m22
            b0 += m00 * ox + m01 * oy + m02 * oz
            b1 += m01 * ox + m11 * oy + m12 * oz
            b2 += m02 * ox + m12 * oy + m22 * oz
        }
        val det = determinant3x3(a00, a01, a02, a01, a11, a12, a02, a12, a22)
        if (kotlin.math.abs(det) < 1e-8) return null
        val dx = determinant3x3(b0, a01, a02, b1, a11, a12, b2, a12, a22) / det
        val dy = determinant3x3(a00, b0, a02, a01, b1, a12, a02, b2, a22) / det
        val dz = determinant3x3(a00, a01, b0, a01, a11, b1, a02, a12, b2) / det
        return Anchor3D(dx, dy, dz)
    }

    fun selectBestView(anchor: Anchor3D): BestViewScore {
        val candidates = mutableListOf<BestViewScore>()
        for (yaw in -120..120 step 20) {
            for (pitch in -30..45 step 15) {
                val cam = cameraPositionForView(anchor, yaw.toDouble(), pitch.toDouble(), radius = 1.2)
                val toAnchor = normalize3(anchor.x - cam.first, anchor.y - cam.second, anchor.z - cam.third)
                val front = normalize3(-cam.first, -cam.second, -cam.third)
                val cos = (toAnchor.first * front.first + toAnchor.second * front.second + toAnchor.third * front.third)
                    .coerceIn(-1.0, 1.0)
                val vis = max(0.0, cos)
                val ori = 1.0 - (abs(pitch.toDouble()) / 60.0).coerceIn(0.0, 1.0)
                val occ = estimateOcclusion(anchor, yaw.toDouble(), pitch.toDouble())
                val score = 0.5 * vis + 0.35 * ori - 0.25 * occ
                candidates += BestViewScore(yaw.toDouble(), pitch.toDouble(), distance = 1.0, score = score)
            }
        }
        return candidates.maxByOrNull { it.score } ?: BestViewScore(0.0, 0.0, 1.0, 0.0)
    }

    suspend fun localizeControlsMultiView(
        knowledge: StructuredManualKnowledge,
        reconstructionResult: JSONObject
    ): List<ControlAnchorLocalization> {
        val viewIds = listOf(
            "front", "front_left", "front_right", "left", "right", "top_front_left",
            "top_front_right", "back", "back_left", "back_right", "top_back_left", "top_back_right"
        )
        // 多视角渲染/采样：优先取“重建产物渲染视角”，没有则回退原始帧映射。
        val rendered = renderMultiViews(reconstructionResult, viewIds)
        if (rendered.isEmpty()) return emptyList()
        val out = mutableListOf<ControlAnchorLocalization>()
        knowledge.controls.forEach { control ->
            val points = mutableListOf<CameraObservation>()
            rendered.forEach { (viewId, imageB64) ->
                val located = requestMolmo2Point(viewId, imageB64, control) ?: return@forEach
                if (located.confidence < 0.6) return@forEach
                val corrected = refinePoint(viewId, located)
                val ray = pseudoRayFromView(viewId, corrected)
                points += CameraObservation(viewId, corrected.x to corrected.y, ray.first, ray.second)
            }
            if (points.size < 3) return@forEach
            // 至少 3 视角命中才做三角化；两视角在噪声下容易退化/翻转。
            val anchor = triangulateAnchor(points) ?: return@forEach
            val errors = points.map { reprojectionErrorPx(anchor, it) }
            val filtered = points.zip(errors)
                .filter { it.second <= 20.0 }
                .map { it.first }
            if (filtered.size < 3) return@forEach
            val refinedAnchor = triangulateAnchor(filtered) ?: return@forEach
            val refinedErr = filtered.map { reprojectionErrorPx(refinedAnchor, it) }.average()
            out += ControlAnchorLocalization(
                control = control.control,
                anchor = refinedAnchor,
                supportViews = filtered.size,
                meanReprojectionErrorPx = refinedErr
            )
        }
        return out
    }

    private suspend fun createReconstructionJob(knowledge: StructuredManualKnowledge, frameDataUrls: List<String>, onProgress: (String) -> Unit, captureMode: String): JSONObject {
        // 优先上传 data_url，避免移动端临时文件路径在后端不可访问。
        val request = JSONObject().apply {
            put("device_id", knowledge.deviceName.replace(" ", "_"))
            put("frame_data_urls", JSONArray(frameDataUrls))
            put("frame_paths", JSONArray())
            put("expected_frame_count", frameDataUrls.size)
            put("target_controls", knowledge.controls.size.coerceAtLeast(1))
            put("use_real_pipeline", true)
            put("reconstruction_quality", "surface")
            put("capture_mode", captureMode)
        }
        val create = callTechRouteHttp("/v2/reconstruction/jobs", request, showFailure = true) ?: return JSONObject()
        val taskId = create.optString("task_id")
        if (taskId.isBlank()) return JSONObject()
        return waitTaskResult(taskId, maxAttempts = 800, pollDelayMs = 1500L, showFailure = true,
            onProgress = { onProgress(it.optString("message", "排队等待重建") + " · ${it.optInt("progress")}％") }) {
            it.optJSONObject("result")
        } ?: JSONObject()
    }

    private suspend fun localizeFromCapturedViews(
        knowledge: StructuredManualKnowledge,
        reconstruction: JSONObject
    ): List<ControlAnchorLocalization> {
        val views = fetchRenderedViews(reconstruction, emptyList()).take(6)
        if (views.size < 3) return emptyList()
        val observations = JSONObject()
        val anchorNames = mutableMapOf<String, String>()
        val controls = JSONArray()
        knowledge.controls.forEachIndexed { index, control ->
            val ref = control.anchorRef.ifBlank { "anchor_${index + 1}" }
            anchorNames[ref] = control.control
            controls.put(JSONObject().put("anchor_ref", ref).put("control", control.control))
            val samples = JSONArray()
            for (view in views) {
                val matrix = view.optJSONArray("projection_matrix") ?: continue
                val id = view.optString("view_id")
                val point = requestMolmo2Point(id, view.optString("image_b64"), control) ?: continue
                samples.put(JSONObject().apply {
                    put("view_id", id)
                    // COLMAP projection matrices map 3D points to pixels in this rendered view.
                    put("x", point.x * view.getInt("image_width"))
                    put("y", point.y * view.getInt("image_height"))
                    put("confidence", point.confidence)
                    put("projection_matrix", matrix)
                })
            }
            observations.put(ref, samples)
        }
        val payload = JSONObject().apply {
            put("device_id", deviceRecordId(knowledge.deviceName))
            put("controls", controls)
            put("observations", observations)
            put("auto_observe", false)
        }
        val anchors = callTechRouteHttp("/v2/localization/anchors/build", payload)?.optJSONArray("anchors")
            ?: return emptyList()
        return (0 until anchors.length()).mapNotNull { index ->
            val item = anchors.optJSONObject(index) ?: return@mapNotNull null
            val position = item.optJSONObject("position_3d") ?: return@mapNotNull null
            val name = anchorNames[item.optString("anchor_ref")] ?: return@mapNotNull null
            ControlAnchorLocalization(
                control = name,
                anchor = Anchor3D(position.getDouble("x"), position.getDouble("y"), position.getDouble("z")),
                supportViews = item.optInt("support_views"),
                meanReprojectionErrorPx = item.optDouble("reprojection_error_px")
            )
        }
    }

    private fun deviceRecordId(name: String): String =
        name.map { if (it.isWhitespace() || it in "/\\:<>\"|?*") '_' else it }.joinToString("")
            .trim('.').take(120).ifBlank { "unknown_device" }

    internal fun buildModelingResult(
        knowledge: StructuredManualKnowledge,
        result: JSONObject,
        localized: List<ControlAnchorLocalization>,
        meshJson: JSONObject?
    ): ThreeDModelingResult {
        val modelUrl = result.optString("model_url").ifBlank { null }
        val previewImageUrl = result.optString("preview_image_url").ifBlank { null }
        val reconId = result.optString("reconstruction_id").ifBlank { null }
        val meshAsset = parseMesh3DAsset(meshJson)
        val realGeometry = result.optString("geometry_source") in setOf("colmap_sparse", "colmap_dense_mesh")
        val isTemplatePreview = !realGeometry

        val reconAnchorsArr = result.optJSONArray("anchors")
        val locByControl = if (realGeometry) localized.associateBy { it.control } else emptyMap()
        val interactiveAnchors = mutableListOf<InteractiveControlAnchor>()

        if (knowledge.controls.isNotEmpty()) {
            knowledge.controls.forEachIndexed { idx, ctrl ->
                val loc = locByControl[ctrl.control]
                if (realGeometry && loc == null) return@forEachIndexed
                val reconObj = reconAnchorsArr?.optJSONObject(idx)
                val pos = loc?.anchor ?: if (reconObj != null) {
                    Anchor3D(
                        reconObj.optDouble("x", 0.0),
                        reconObj.optDouble("y", 0.0),
                        reconObj.optDouble("z", 0.28)
                    )
                } else {
                    Anchor3D((idx % 3 - 1) * 0.14, 0.06 - (idx / 3) * 0.12, 0.28)
                }
                val nbvObj = reconObj?.optJSONObject("nbv")
                val nbv = if (loc == null && nbvObj != null) {
                    BestViewScore(
                        yaw = nbvObj.optDouble("yaw", 0.0),
                        pitch = nbvObj.optDouble("pitch", 18.0),
                        distance = nbvObj.optDouble("distance", 1.35),
                        score = 0.92
                    )
                } else {
                    selectBestView(pos)
                }
                interactiveAnchors += InteractiveControlAnchor(
                    anchorRef = ctrl.anchorRef.ifBlank { "anchor_${idx + 1}" },
                    controlName = ctrl.control,
                    module = ctrl.module,
                    description = ctrl.description,
                    spatialDescription = ctrl.spatialDescription,
                    steps = ctrl.steps,
                    position = pos,
                    nbv = nbv,
                    supportViews = loc?.supportViews ?: 0,
                    reprojErrorPx = loc?.meanReprojectionErrorPx ?: 0.0,
                    source = if (loc != null) "triangulated" else "template_preview"
                )
            }
        } else if (isTemplatePreview && reconAnchorsArr != null) {
            for (i in 0 until reconAnchorsArr.length()) {
                val obj = reconAnchorsArr.optJSONObject(i) ?: continue
                val pos = Anchor3D(obj.optDouble("x"), obj.optDouble("y"), obj.optDouble("z"))
                val nbvObj = obj.optJSONObject("nbv")
                val nbv = if (nbvObj != null) {
                    BestViewScore(
                        yaw = nbvObj.optDouble("yaw", 0.0),
                        pitch = nbvObj.optDouble("pitch", 18.0),
                        distance = nbvObj.optDouble("distance", 1.35),
                        score = 0.9
                    )
                } else {
                    selectBestView(pos)
                }
                interactiveAnchors += InteractiveControlAnchor(
                    anchorRef = obj.optString("anchor_ref", "anchor_${i + 1}"),
                    controlName = obj.optString("control", "控件 ${i + 1}"),
                    module = "设备模块",
                    description = "",
                    spatialDescription = "",
                    steps = emptyList(),
                    position = pos,
                    nbv = nbv,
                    source = "template_preview"
                )
            }
        }

        val anchorCount = interactiveAnchors.size
        val ptCount = result.optInt("point_cloud_count", meshAsset?.pointCloud?.size ?: 0)
        val quality = result.optJSONObject("quality") ?: meshJson?.optJSONObject("quality")
        val warnings = quality?.optJSONObject("coverage")?.optJSONArray("warnings")
        val qualityText = if (warnings == null) "" else (0 until warnings.length()).joinToString("\n", prefix = "\n") { warnings.optString(it) }
        val pointSummaryText = if (isTemplatePreview) {
            "模板采样点 $ptCount，示意位置 $anchorCount（未测量实物位置）"
        } else if (quality?.optBoolean("planar_interpolation") == true) {
            "照片贴图 + 多视角平面拟合（含平面内部插值）；未补造未拍到的表面。$qualityText"
        } else if (result.optString("geometry_source") == "colmap_dense_mesh") {
            "实测表面 ${quality?.optInt("triangle_count") ?: 0} 个三角面，$ptCount 个顶点；未补造未拍到的表面。$qualityText"
        } else {
            "实物稀疏点云 $ptCount 点，3D 锚点 $anchorCount"
        }

        return ThreeDModelingResult(
            gaussianCountText = if (isTemplatePreview) "$ptCount 采样点" else "$ptCount 点",
            anchorCount = anchorCount,
            modelUrl = modelUrl,
            previewImageUrl = previewImageUrl,
            pointSummaryText = pointSummaryText,
            deviceName = knowledge.deviceName,
            reconstructionId = reconId,
            isTemplatePreview = isTemplatePreview,
            meshAsset = meshAsset,
            interactiveAnchors = interactiveAnchors
        )
    }

    private fun parseMesh3DAsset(meshJson: JSONObject?): Mesh3DAsset? {
        if (meshJson == null) return null
        val archetype = meshJson.optString("archetype", meshJson.optString("geometry_source", "generic_appliance"))
        val faces = mutableListOf<MeshFace3D>()
        val facesArr = meshJson.optJSONArray("faces")
        if (facesArr != null) {
            for (i in 0 until facesArr.length()) {
                val f = facesArr.optJSONObject(i) ?: continue
                val vertsArr = f.optJSONArray("verts") ?: continue
                val verts = mutableListOf<Vec3>()
                for (j in 0 until vertsArr.length()) {
                    val v = vertsArr.optJSONArray(j) ?: continue
                    if (v.length() >= 3) {
                        verts += Vec3(v.optDouble(0).toFloat(), v.optDouble(1).toFloat(), v.optDouble(2).toFloat())
                    }
                }
                val col = f.optJSONArray("color")
                val r = col?.optInt(0, 148) ?: 148
                val g = col?.optInt(1, 163) ?: 163
                val b = col?.optInt(2, 184) ?: 184
                if (verts.size >= 3) {
                    val anchors=f.optJSONArray("texture_anchors")?.let { arr ->
                        (0 until arr.length()).map { j -> arr.getJSONArray(j).let { a -> Vec3(a.getDouble(0).toFloat(),a.getDouble(1).toFloat(),a.getDouble(2).toFloat()) } }
                    }
                    val uvs=f.optJSONArray("texture_anchor_uv")?.let { arr ->
                        (0 until arr.length()).map { j -> arr.getJSONArray(j).let { a -> listOf(a.getDouble(0).toFloat(),a.getDouble(1).toFloat()) } }
                    }
                    faces += MeshFace3D(verts,r,g,b,f.optString("label"),
                        if(f.has("texture_index")) f.optInt("texture_index") else null,anchors,uvs)
                }
            }
        }
        val edges = mutableListOf<MeshEdge3D>()
        val edgesArr = meshJson.optJSONArray("edges")
        if (edgesArr != null) {
            for (i in 0 until edgesArr.length()) {
                val e = edgesArr.optJSONObject(i) ?: continue
                val aArr = e.optJSONArray("a") ?: continue
                val bArr = e.optJSONArray("b") ?: continue
                if (aArr.length() >= 3 && bArr.length() >= 3) {
                    val col = e.optJSONArray("color")
                    edges += MeshEdge3D(
                        start = Vec3(aArr.optDouble(0).toFloat(), aArr.optDouble(1).toFloat(), aArr.optDouble(2).toFloat()),
                        end = Vec3(bArr.optDouble(0).toFloat(), bArr.optDouble(1).toFloat(), bArr.optDouble(2).toFloat()),
                        r = col?.optInt(0, 100) ?: 100,
                        g = col?.optInt(1, 116) ?: 116,
                        b = col?.optInt(2, 139) ?: 139
                    )
                }
            }
        }
        val pts = mutableListOf<Point3DColor>()
        val ptsArr = meshJson.optJSONArray("point_cloud")
        if (ptsArr != null) {
            for (i in 0 until ptsArr.length()) {
                val p = ptsArr.optJSONObject(i) ?: continue
                pts += Point3DColor(
                    x = p.optDouble("x").toFloat(),
                    y = p.optDouble("y").toFloat(),
                    z = p.optDouble("z").toFloat(),
                    r = p.optInt("r", 180),
                    g = p.optInt("g", 195),
                    b = p.optInt("b", 215)
                )
            }
        }
        if (faces.isEmpty() && pts.isEmpty()) return null
        val textures=meshJson.optJSONArray("textures")?.let { arr ->
            (0 until arr.length()).map { MeshTexture(arr.getJSONObject(it).getString("data_url")) }
        }
        return Mesh3DAsset(archetype = archetype, faces = faces, edges = edges, pointCloud = pts, textures = textures)
    }

    private fun fallbackKnowledge(): StructuredManualKnowledge {
        return TechRouteKnowledgeStore.latestKnowledge ?: StructuredManualKnowledge(
            deviceName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "unknown_device",
            controls = listOf(
                StructuredControl("通用模块", "主控件", emptyList(), "", "", "anchor_1")
            )
        )
    }

    private suspend fun waitTaskResult(
        taskId: String,
        maxAttempts: Int = 120,
        pollDelayMs: Long = 400L,
        showFailure: Boolean = false,
        onProgress: (JSONObject) -> Unit = {},
        onSucceeded: (JSONObject) -> JSONObject?
    ): JSONObject? {
        // 先查统一任务接口；旧路径作为兼容回退，便于版本灰度。
        repeat(maxAttempts) {
            delay(pollDelayMs)
            val status = callTechRouteHttpGet("/v2/tasks/$taskId")
                ?: callTechRouteHttpGet("/v2/manual/ingest/$taskId")
                ?: callTechRouteHttpGet("/v2/reconstruction/jobs/$taskId")
                ?: return@repeat
            onProgress(status)
            when (status.optString("status")) {
                "succeeded" -> return onSucceeded(status)
                "failed" -> {
                    if (showFailure) error(status.optString("error", "后端任务失败"))
                    return null
                }
            }
        }
        if (showFailure) error("后端任务仍未完成，请检查后端状态后重试")
        return null
    }

    private fun parseKnowledge(obj: JSONObject): StructuredManualKnowledge? {
        val deviceName = obj.optString("device_name").ifBlank { "未知设备" }
        val arr = obj.optJSONArray("controls") ?: JSONArray()
        val controls = mutableListOf<StructuredControl>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val controlName = item.optString("control").trim()
            if (controlName.isBlank()) continue
            val steps = mutableListOf<String>()
            val stepsArr = item.optJSONArray("steps") ?: JSONArray()
            for (j in 0 until stepsArr.length()) {
                stepsArr.optString(j).takeIf { it.isNotBlank() }?.let { steps += it }
            }
            controls += StructuredControl(
                module = item.optString("module").ifBlank { "通用模块" },
                control = controlName,
                steps = steps,
                description = item.optString("description"),
                spatialDescription = item.optString("spatial_description"),
                anchorRef = item.optString("anchor_ref").ifBlank { "anchor_${i + 1}" }
            )
        }
        return StructuredManualKnowledge(deviceName, controls)
    }

    private fun buildIngestRequest(context: Context, uris: List<Uri>): JSONObject {
        val primaryUri = uris.first()
        val primaryMime = guessMimeType(context, primaryUri)
        val primaryName = queryDisplayName(context, primaryUri)
        val textParts = mutableListOf<String>()
        val imageDataUrls = mutableListOf<String>()

        uris.take(6).forEach { uri ->
            val mime = guessMimeType(context, uri)
            val displayName = queryDisplayName(context, uri)
            when {
                mime.startsWith("image/") -> {
                    val dataUrl = readUriAsDataUrl(context, uri, "image/jpeg")
                    if (dataUrl.isNotBlank()) imageDataUrls += dataUrl
                }
                mime == "application/pdf" || displayName.lowercase().endsWith(".pdf") -> {
                    val extracted = extractPdfText(context, uri).trim()
                    if (extracted.length >= 40) {
                        textParts += extracted
                    } else {
                        if (extracted.isNotBlank()) textParts += extracted
                        imageDataUrls += renderPdfPagesAsDataUrls(context, uri, maxPages = 3)
                    }
                }
                mime.startsWith("video/") || displayName.lowercase().endsWith(".mp4") -> {
                    imageDataUrls += extractVideoKeyframesAsDataUrls(context, uri, count = 3)
                }
            }
        }

        val combinedText = textParts.joinToString("\n\n").take(40_000)
        val normalizedImages = imageDataUrls.filter { it.isNotBlank() }.distinct().take(6)

        return JSONObject().apply {
            put("mime_type", primaryMime)
            put("display_name", primaryName)
            normalizedImages.firstOrNull()?.let { put("data_url", it) }
            if (normalizedImages.isNotEmpty()) put("image_data_urls", JSONArray(normalizedImages))
            if (combinedText.isNotBlank()) put("pdf_text", combinedText)
            put("use_llm", true)
            put("mllm", "andesvl")
            put("schema", "function-step-control")
            put("enable_uie", true)
            put("enable_rag_index", true)
            put("max_pages", 24)
        }
    }

    private fun parseAnchors(arr: JSONArray?): List<Anchor3D> {
        if (arr == null) return emptyList()
        val out = mutableListOf<Anchor3D>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out += Anchor3D(o.optDouble("x"), o.optDouble("y"), o.optDouble("z"))
        }
        return out
    }

    private fun comprehendTask(knowledge: StructuredManualKnowledge, target: StructuredControl): JSONObject {
        return JSONObject().apply {
            put("intent", "locate_and_guide")
            put("device_name", knowledge.deviceName)
            put("module", target.module)
            put("control", target.control)
            put("function_hint", target.description)
            put("steps", JSONArray(target.steps))
        }
    }

    private fun determinant3x3(
        a00: Double, a01: Double, a02: Double,
        a10: Double, a11: Double, a12: Double,
        a20: Double, a21: Double, a22: Double
    ): Double {
        return a00 * (a11 * a22 - a12 * a21) -
            a01 * (a10 * a22 - a12 * a20) +
            a02 * (a10 * a21 - a11 * a20)
    }

    private suspend fun renderMultiViews(result: JSONObject, viewIds: List<String>): Map<String, String> {
        return fetchRenderedViews(result, viewIds).associate { it.getString("view_id") to it.getString("image_b64") }
    }

    private suspend fun fetchRenderedViews(result: JSONObject, viewIds: List<String>): List<JSONObject> {
        val reconstructionId = result.optString("reconstruction_id")
        if (reconstructionId.isBlank()) return emptyList()
        // 返回映射结构，便于后续按 view_id 做多视角定位与融合。
        val payload = JSONObject().apply { put("views", JSONArray(viewIds)) }
        val resp = callTechRouteHttp("/v2/reconstruction/$reconstructionId/render_views", payload) ?: return emptyList()
        val arr = resp.optJSONArray("views") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { index ->
            arr.optJSONObject(index)?.takeIf {
                it.optString("view_id").isNotBlank() && it.optString("image_b64").isNotBlank()
            }
        }
    }

    private suspend fun requestMolmo2Point(viewId: String, imageB64: String, control: StructuredControl): ViewPoint2D? {
        val prompt = "请指出图像中${control.control}，其特征为${control.spatialDescription.ifBlank { control.description }}，返回中心点坐标。若未找到返回NONE。"
        val payload = JSONObject().apply {
            put("view_id", viewId)
            put("image_b64", imageB64)
            put("prompt", prompt)
            put("model", "molmo2")
        }
        val resp = callTechRouteHttp("/v2/localization/molmo2/point", payload) ?: return null
        if (resp.optString("status") == "none") return null
        val coordSpace = resp.optString("coord_space")
        val width = resp.optDouble("image_width", 0.0)
        val height = resp.optDouble("image_height", 0.0)
        val rawX = resp.optDouble("x", Double.NaN)
        val rawY = resp.optDouble("y", Double.NaN)
        val nx = if (resp.has("norm_x")) resp.optDouble("norm_x") else if (coordSpace == "pixel" && width > 1.0) rawX / width else rawX
        val ny = if (resp.has("norm_y")) resp.optDouble("norm_y") else if (coordSpace == "pixel" && height > 1.0) rawY / height else rawY
        return ViewPoint2D(
            x = nx,
            y = ny,
            confidence = resp.optDouble("confidence", 0.0)
        ).takeIf { !it.x.isNaN() && !it.y.isNaN() && it.x in 0.0..1.0 && it.y in 0.0..1.0 }
    }

    private fun refinePoint(viewId: String, p: ViewPoint2D): ViewPoint2D {
        viewId
        // `ViewPoint2D` 在此统一使用归一化坐标 [0,1]。这里做轻量的边界退让，避免点贴边导致后端置信度/纹理校准偏低。
        val margin = 0.015
        val x = p.x.coerceIn(margin, 1.0 - margin)
        val y = p.y.coerceIn(margin, 1.0 - margin)
        return p.copy(x = x, y = y)
    }

    private fun pseudoRayFromView(viewId: String, p: ViewPoint2D): Pair<Triple<Double, Double, Double>, Triple<Double, Double, Double>> {
        val cam = when (viewId) {
            "front" -> Triple(0.0, 0.0, 1.4)
            "front_left" -> Triple(-0.8, 0.0, 1.1)
            "front_right" -> Triple(0.8, 0.0, 1.1)
            "left" -> Triple(-1.3, 0.0, 0.1)
            "right" -> Triple(1.3, 0.0, 0.1)
            "top_front_left" -> Triple(-0.8, 0.7, 1.0)
            "top_front_right" -> Triple(0.8, 0.7, 1.0)
            "back" -> Triple(0.0, 0.0, -1.4)
            "back_left" -> Triple(-0.8, 0.0, -1.1)
            "back_right" -> Triple(0.8, 0.0, -1.1)
            "top_back_left" -> Triple(-0.8, 0.7, -1.0)
            else -> Triple(0.8, 0.7, -1.0)
        }
        val nx = ((p.x - 0.5) * 0.8)
        val ny = ((p.y - 0.5) * 0.8)
        val towardCenter = normalize3(-cam.first + nx, -cam.second - ny, -cam.third)
        return cam to towardCenter
    }

    private fun reprojectionErrorPx(anchor: Anchor3D, obs: CameraObservation): Double {
        val (ox, oy, oz) = obs.rayOrigin
        val (dx, dy, dz) = normalize3(obs.rayDirection.first, obs.rayDirection.second, obs.rayDirection.third)
        val vx = anchor.x - ox
        val vy = anchor.y - oy
        val vz = anchor.z - oz
        val t = max(0.0, vx * dx + vy * dy + vz * dz)
        val px = ox + t * dx
        val py = oy + t * dy
        val pz = oz + t * dz
        val dist3 = sqrt((anchor.x - px) * (anchor.x - px) + (anchor.y - py) * (anchor.y - py) + (anchor.z - pz) * (anchor.z - pz))
        return dist3 * 180.0
    }

    private fun cameraPositionForView(anchor: Anchor3D, yaw: Double, pitch: Double, radius: Double): Triple<Double, Double, Double> {
        val yawRad = Math.toRadians(yaw)
        val pitchRad = Math.toRadians(pitch)
        val x = anchor.x + radius * kotlin.math.cos(pitchRad) * kotlin.math.sin(yawRad)
        val y = anchor.y + radius * kotlin.math.sin(pitchRad)
        val z = anchor.z + radius * kotlin.math.cos(pitchRad) * kotlin.math.cos(yawRad)
        return Triple(x, y, z)
    }

    private fun estimateOcclusion(anchor: Anchor3D, yaw: Double, pitch: Double): Double {
        val polarPenalty = ((abs(pitch) - 35.0) / 25.0).coerceIn(0.0, 1.0)
        val backPenalty = ((abs(yaw) - 95.0) / 65.0).coerceIn(0.0, 1.0)
        val anchorDepthPenalty = (abs(anchor.z) / 2.0).coerceIn(0.0, 1.0) * 0.2
        return (0.55 * polarPenalty + 0.35 * backPenalty + anchorDepthPenalty).coerceIn(0.0, 1.0)
    }

    private fun normalize3(x: Double, y: Double, z: Double): Triple<Double, Double, Double> {
        val n = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-6)
        return Triple(x / n, y / n, z / n)
    }

    private fun callTechRouteHttp(path: String, body: JSONObject, baseUrl: String = TechRouteConfig.HTTP_BASE_URL, showFailure: Boolean = false): JSONObject? {
        val result = runCatching {
            val request = Request.Builder()
                .url(BackendAddress.normalize(baseUrl) + path)
                .apply { AccountSession.tokenFor(BackendAddress.normalize(baseUrl)).takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") } }
                .addHeader("Content-Type", "application/json")
                .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull()))
                .build()
            httpClient.newCall(request).execute().use { resp ->
                val txt = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val message = runCatching { JSONObject(txt).optJSONObject("error")?.optString("message") }.getOrNull()
                    error(message?.takeIf { it.isNotBlank() } ?: "后端返回 HTTP ${resp.code}")
                }
                if (txt.isBlank()) error("后端返回空结果")
                unwrapSuccessData(JSONObject(txt)) ?: error("后端未返回有效数据")
            }
        }
        if (showFailure) {
            result.exceptionOrNull()?.let { failure ->
                val message = if (failure is java.io.IOException) {
                    "无法完成后端请求（$baseUrl）。请确认电脑后端已启动、USB 调试已连接且已配置端口转发。"
                } else failure.message ?: "后端请求失败"
                throw IllegalStateException(message, failure)
            }
        }
        return result.getOrNull()
    }

    private fun callTechRouteHttpGet(path: String): JSONObject? {
        return runCatching {
            val request = Request.Builder()
                .url(TechRouteConfig.HTTP_BASE_URL.trimEnd('/') + path)
                .apply { AccountSession.tokenFor(TechRouteConfig.HTTP_BASE_URL).takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") } }
                .get()
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val txt = resp.body?.string().orEmpty()
                if (txt.isBlank()) return null
                unwrapSuccessData(JSONObject(txt))
            }
        }.getOrNull()
    }

    private fun unwrapSuccessData(obj: JSONObject): JSONObject? {
        if (!obj.has("success")) return obj
        if (!obj.optBoolean("success", false)) return null
        val data = obj.opt("data")
        return if (data is JSONObject) data else null
    }

    private fun guessMimeType(context: Context, uri: Uri): String {
        return context.contentResolver.getType(uri)
            ?: queryDisplayName(context, uri).lowercase().let { name ->
                when {
                    name.endsWith(".pdf") -> "application/pdf"
                    name.endsWith(".png") -> "image/png"
                    name.endsWith(".jpg") || name.endsWith(".jpeg") -> "image/jpeg"
                    name.endsWith(".webp") -> "image/webp"
                    name.endsWith(".mp4") -> "video/mp4"
                    else -> "application/octet-stream"
                }
            }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        var name = "manual_${System.currentTimeMillis()}"
        val c: Cursor? = context.contentResolver.query(uri, null, null, null, null)
        c?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(idx) ?: name
            }
        }
        return name
    }

    private fun bitmapToDataUrl(bitmap: Bitmap, maxSide: Int = 1280): String {
        val scale = min(1f, maxSide.toFloat() / max(bitmap.width, bitmap.height).coerceAtLeast(1))
        val target = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val out = ByteArrayOutputStream()
        target.compress(Bitmap.CompressFormat.JPEG, 85, out)
        if (target !== bitmap) target.recycle()
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$b64"
    }

    private fun readUriAsDataUrl(context: Context, uri: Uri, mime: String): String {
        val input: InputStream = context.contentResolver.openInputStream(uri) ?: return ""
        val bytes = input.use { it.readBytes() }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        if (bitmap != null) {
            val dataUrl = bitmapToDataUrl(bitmap, maxSide = 1280)
            bitmap.recycle()
            return dataUrl
        }
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "data:$mime;base64,$b64"
    }

    private fun extractPdfText(context: Context, uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri) ?: return ""
        return runCatching {
            PDFBoxResourceLoader.init(context.applicationContext)
            input.use { stream ->
                PDDocument.load(stream).use { doc ->
                    val stripper = PDFTextStripper()
                    stripper.sortByPosition = true
                    stripper.getText(doc).take(40_000)
                }
            }
        }.getOrElse { "" }
    }

    private fun renderPdfPagesAsDataUrls(context: Context, uri: Uri, maxPages: Int = 3): List<String> {
        val out = mutableListOf<String>()
        runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = min(renderer.pageCount, maxPages)
                    for (idx in 0 until count) {
                        renderer.openPage(idx).use { page ->
                            val targetW = 1080
                            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW)
                                .toInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            out += bitmapToDataUrl(bmp, maxSide = 1280)
                            bmp.recycle()
                        }
                    }
                }
            }
        }
        return out
    }

    private fun extractVideoKeyframesAsDataUrls(context: Context, uri: Uri, count: Int = 3): List<String> {
        val out = mutableListOf<String>()
        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(1000L) ?: 3000L
            val ratios = if (count >= 3) listOf(0.20, 0.50, 0.80) else listOf(0.50)
            ratios.forEach { ratio ->
                val timeUs = (durationMs * 1000.0 * ratio).toLong()
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    out += bitmapToDataUrl(frame, maxSide = 960)
                    frame.recycle()
                }
            }
        }
        runCatching { retriever.release() }
        return out
    }
}
