package com.zero.profile001

/** 交互式 3D 智能说明书渲染器：纯 Compose Canvas 3D 投影、手势旋转缩放、点云/网格切换与脉冲锚点标注。 */

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Shader
import android.graphics.Matrix
import android.util.Base64
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.zero.profile001.tech.InteractiveControlAnchor
import com.zero.profile001.tech.Mesh3DAsset
import com.zero.profile001.tech.MeshEdge3D
import com.zero.profile001.tech.MeshFace3D
import com.zero.profile001.tech.Point3DColor
import com.zero.profile001.tech.Vec3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

enum class RenderMode3D(val label: String) {
    Solid("实体网格"),
    PointCloud("彩色点云"),
    Wireframe("线框透视")
}

private data class Projected3D(
    val x: Float,
    val y: Float,
    val zDepth: Float,
    val scale: Float
)

@Composable
fun Interactive3DModelCanvas(
    meshAsset: Mesh3DAsset?,
    anchors: List<InteractiveControlAnchor>,
    selectedAnchorIndex: Int,
    renderMode: RenderMode3D,
    yawDeg: Float,
    pitchDeg: Float,
    zoom: Float,
    onOrbitDelta: (deltaYaw: Float, deltaPitch: Float) -> Unit,
    onZoomFactor: (zoomChange: Float) -> Unit,
    onSelectAnchor: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val asset = remember(meshAsset) { meshAsset ?: buildFallbackBoxMesh() }
    val textureBitmaps=remember(asset) { asset.textures.orEmpty().map { texture ->
        runCatching {
            val bytes=Base64.decode(texture.dataUrl.substringAfter(','),Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes,0,bytes.size)
        }.getOrNull()
    } }
    val textureShaders=remember(textureBitmaps) { textureBitmaps.map { bitmap ->
        bitmap?.let { BitmapShader(it,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP) }
    } }
    val texturePaint=remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    DisposableEffect(textureBitmaps) { onDispose { textureBitmaps.forEach { it?.recycle() } } }
    val infiniteTransition = rememberInfiniteTransition(label = "anchor3d_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_t"
    )

    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 34.dp.toPx() }
    val labelTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 30f
            isFakeBoldText = true
        }
    }
    val labelBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(220, 15, 23, 42)
            style = Paint.Style.FILL
        }
    }
    val labelBorderPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(235, 34, 197, 94)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
    }
    val badgePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 24f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
    }

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    if (pan != Offset.Zero) {
                        onOrbitDelta(-pan.x * 0.35f, pan.y * 0.28f)
                    }
                    if (gestureZoom != 1f) {
                        onZoomFactor(gestureZoom)
                    }
                }
            }
            .pointerInput(anchors, yawDeg, pitchDeg, zoom) {
                detectTapGestures { tapOffset ->
                    if (anchors.isEmpty()) return@detectTapGestures
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val baseScale = min(w, h) * 0.56f * zoom
                    var bestIdx = -1
                    var bestDist = hitRadiusPx
                    anchors.forEachIndexed { idx, anchor ->
                        val p = projectVec3(
                            Vec3(
                                anchor.position.x.toFloat(),
                                anchor.position.y.toFloat(),
                                anchor.position.z.toFloat()
                            ),
                            yawDeg,
                            pitchDeg,
                            w,
                            h,
                            baseScale
                        )
                        val dist = hypot(tapOffset.x - p.x, tapOffset.y - p.y)
                        if (dist < bestDist) {
                            bestDist = dist
                            bestIdx = idx
                        }
                    }
                    if (bestIdx >= 0) {
                        onSelectAnchor(bestIdx)
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val baseScale = min(w, h) * 0.56f * zoom

        // 1. 绘制地面空间参考网格（y = -0.38）
        val gridY = -0.38f
        val gridColor = Color(0xFF334155).copy(alpha = 0.55f)
        for (i in -3..3) {
            val t = i * 0.2f
            val a1 = projectVec3(Vec3(t, gridY, -0.6f), yawDeg, pitchDeg, w, h, baseScale)
            val b1 = projectVec3(Vec3(t, gridY, 0.6f), yawDeg, pitchDeg, w, h, baseScale)
            drawLine(gridColor, Offset(a1.x, a1.y), Offset(b1.x, b1.y), strokeWidth = 1.5f)
            val a2 = projectVec3(Vec3(-0.6f, gridY, t), yawDeg, pitchDeg, w, h, baseScale)
            val b2 = projectVec3(Vec3(0.6f, gridY, t), yawDeg, pitchDeg, w, h, baseScale)
            drawLine(gridColor, Offset(a2.x, a2.y), Offset(b2.x, b2.y), strokeWidth = 1.5f)
        }

        // 2. 按渲染模式绘制 3D 设备主体
        when (renderMode) {
            RenderMode3D.Solid -> {
                val sortedFaces = asset.faces.map { face ->
                    val projected = face.verts.map { projectVec3(it, yawDeg, pitchDeg, w, h, baseScale) }
                    val avgZ = projected.map { it.zDepth }.average().toFloat()
                    Triple(avgZ, projected, face)
                }.sortedBy { it.first }

                sortedFaces.forEach { (_, pts, face) ->
                    if (pts.size >= 3) {
                        val shader=face.textureIndex?.let { textureShaders.getOrNull(it) }
                        val anchors=face.textureAnchors
                        val uv=face.textureAnchorUv
                        var textured=false
                        if(shader!=null && anchors?.size==4 && uv?.size==4 && uv.all { it.size==2 }) {
                            val source=uv.flatten().toFloatArray()
                            val destination=anchors.flatMap { v ->
                                val p=projectVec3(v,yawDeg,pitchDeg,w,h,baseScale)
                                listOf(p.x,p.y)
                            }.toFloatArray()
                            val matrix=Matrix()
                            if(matrix.setPolyToPoly(source,0,destination,0,4)) {
                                shader.setLocalMatrix(matrix);texturePaint.shader=shader
                                val polygon=android.graphics.Path().apply {
                                    moveTo(pts[0].x,pts[0].y)
                                    pts.drop(1).forEach { lineTo(it.x,it.y) };close()
                                }
                                drawContext.canvas.nativeCanvas.drawPath(polygon,texturePaint)
                                textured=true
                            }
                        }
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                            close()
                        }
                        if(!textured) drawPath(
                            path = path,
                            color = Color(face.r, face.g, face.b, 255)
                        )
                        if (face.label !in setOf("observed_surface","photo_planar_surface")) drawPath(
                            path = path,
                            color = Color(0xFF0F172A).copy(alpha = 0.35f),
                            style = Stroke(width = 1.6f)
                        )
                    }
                }
                asset.edges.forEach { edge ->
                    val pa = projectVec3(edge.start, yawDeg, pitchDeg, w, h, baseScale)
                    val pb = projectVec3(edge.end, yawDeg, pitchDeg, w, h, baseScale)
                    drawLine(
                        color = Color(edge.r, edge.g, edge.b, 140),
                        start = Offset(pa.x, pa.y),
                        end = Offset(pb.x, pb.y),
                        strokeWidth = 1.8f
                    )
                }
            }
            RenderMode3D.PointCloud -> {
                val pts = if (asset.pointCloud.isNotEmpty()) {
                    asset.pointCloud
                } else {
                    synthesizePointsFromFaces(asset.faces)
                }
                val projectedPts = pts.map { pt ->
                    val proj = projectVec3(Vec3(pt.x, pt.y, pt.z), yawDeg, pitchDeg, w, h, baseScale)
                    proj to pt
                }.sortedBy { it.first.zDepth }

                projectedPts.forEach { (proj, pt) ->
                    val radius = (2.6f * proj.scale * zoom.coerceIn(0.7f, 1.8f)).coerceIn(1.8f, 6.5f)
                    drawCircle(
                        color = Color(pt.r, pt.g, pt.b, 230),
                        radius = radius,
                        center = Offset(proj.x, proj.y)
                    )
                }
            }
            RenderMode3D.Wireframe -> {
                val sortedFaces = asset.faces.map { face ->
                    val projected = face.verts.map { projectVec3(it, yawDeg, pitchDeg, w, h, baseScale) }
                    val avgZ = projected.map { it.zDepth }.average().toFloat()
                    Triple(avgZ, projected, face)
                }.sortedBy { it.first }
                sortedFaces.forEach { (_, pts, face) ->
                    if (pts.size >= 3) {
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                            close()
                        }
                        drawPath(path = path, color = Color(face.r, face.g, face.b, 48))
                    }
                }
                asset.edges.forEach { edge ->
                    val pa = projectVec3(edge.start, yawDeg, pitchDeg, w, h, baseScale)
                    val pb = projectVec3(edge.end, yawDeg, pitchDeg, w, h, baseScale)
                    drawLine(
                        color = Color(0xFF38BDF8).copy(alpha = 0.78f),
                        start = Offset(pa.x, pa.y),
                        end = Offset(pb.x, pb.y),
                        strokeWidth = 2.4f
                    )
                }
            }
        }

        // 3. 绘制 3D 控件脉冲锚点与高亮引导线
        val projectedAnchors = anchors.mapIndexed { idx, anchor ->
            val proj = projectVec3(
                Vec3(
                    anchor.position.x.toFloat(),
                    anchor.position.y.toFloat(),
                    anchor.position.z.toFloat()
                ),
                yawDeg,
                pitchDeg,
                w,
                h,
                baseScale
            )
            Triple(idx, anchor, proj)
        }.sortedBy { it.third.zDepth }

        projectedAnchors.forEach { (idx, anchor, proj) ->
            val isSelected = idx == selectedAnchorIndex
            val center = Offset(proj.x, proj.y)
            if (isSelected) {
                val pulseRadius = 18f + pulse * 24f
                drawCircle(
                    color = Color(0xFF22C55E).copy(alpha = (1f - pulse) * 0.75f),
                    radius = pulseRadius,
                    center = center,
                    style = Stroke(width = 4f)
                )
                drawCircle(
                    color = Color(0xFF22C55E),
                    radius = 15f,
                    center = center
                )
                drawCircle(
                    color = Color.White,
                    radius = 15f,
                    center = center,
                    style = Stroke(width = 3f)
                )

                // 引导线与高亮标签卡片
                val dirX = if (proj.x > w * 0.55f) -1f else 1f
                val elbow = Offset(proj.x + dirX * 56f, (proj.y - 44f).coerceIn(46f, h - 60f))
                drawLine(Color(0xFF4ADE80), center, elbow, strokeWidth = 3f)
                val label = "${idx + 1}. ${anchor.controlName}"
                val textWidth = labelTextPaint.measureText(label)
                val padX = 16f
                val boxW = textWidth + padX * 2f
                val boxH = 44f
                val left = if (dirX > 0f) {
                    elbow.x.coerceAtMost(w - boxW - 12f)
                } else {
                    (elbow.x - boxW).coerceAtLeast(12f)
                }
                val top = (elbow.y - boxH * 0.5f).coerceIn(12f, h - boxH - 12f)
                val rect = RectF(left, top, left + boxW, top + boxH)
                drawContext.canvas.nativeCanvas.drawRoundRect(rect, 12f, 12f, labelBgPaint)
                drawContext.canvas.nativeCanvas.drawRoundRect(rect, 12f, 12f, labelBorderPaint)
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    left + padX,
                    top + boxH * 0.68f,
                    labelTextPaint
                )
            } else {
                drawCircle(
                    color = Color(0xFF0EA5E9).copy(alpha = 0.88f),
                    radius = 12f,
                    center = center
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = 12f,
                    center = center,
                    style = Stroke(width = 2f)
                )
                drawContext.canvas.nativeCanvas.drawText(
                    "${idx + 1}",
                    center.x,
                    center.y + 8f,
                    badgePaint
                )
            }
        }
    }
}

private fun projectVec3(
    v: Vec3,
    yawDeg: Float,
    pitchDeg: Float,
    width: Float,
    height: Float,
    scale: Float
): Projected3D {
    val yawRad = (-yawDeg * PI / 180.0).toFloat()
    val pitchRad = (pitchDeg * PI / 180.0).toFloat()
    val cy = cos(yawRad)
    val sy = sin(yawRad)
    val x1 = cy * v.x + sy * v.z
    val z1 = -sy * v.x + cy * v.z

    val cp = cos(pitchRad)
    val sp = sin(pitchRad)
    val y2 = cp * v.y - sp * z1
    val z2 = sp * v.y + cp * z1

    val camZ = (2.4f - z2).coerceAtLeast(0.45f)
    val persp = 2.0f / camZ
    val sx = width * 0.5f + x1 * scale * persp
    val syScreen = height * 0.50f - y2 * scale * persp
    return Projected3D(sx, syScreen, z2, persp)
}

private fun synthesizePointsFromFaces(faces: List<MeshFace3D>): List<Point3DColor> {
    val out = mutableListOf<Point3DColor>()
    faces.forEach { face ->
        face.verts.forEach { v ->
            out += Point3DColor(v.x, v.y, v.z, face.r, face.g, face.b)
        }
    }
    return out
}

private fun buildFallbackBoxMesh(): Mesh3DAsset {
    val hx = 0.30f
    val hy = 0.22f
    val hz = 0.22f
    val v = listOf(
        Vec3(-hx, -hy, hz), Vec3(hx, -hy, hz), Vec3(hx, hy, hz), Vec3(-hx, hy, hz),
        Vec3(-hx, -hy, -hz), Vec3(hx, -hy, -hz), Vec3(hx, hy, -hz), Vec3(-hx, hy, -hz)
    )
    val faces = listOf(
        MeshFace3D(listOf(v[0], v[1], v[2], v[3]), 148, 163, 184, "front"),
        MeshFace3D(listOf(v[5], v[4], v[7], v[6]), 100, 116, 139, "back"),
        MeshFace3D(listOf(v[4], v[0], v[3], v[7]), 120, 134, 156, "left"),
        MeshFace3D(listOf(v[1], v[5], v[6], v[2]), 128, 142, 164, "right"),
        MeshFace3D(listOf(v[3], v[2], v[6], v[7]), 168, 182, 202, "top"),
        MeshFace3D(listOf(v[4], v[5], v[1], v[0]), 86, 98, 118, "bottom")
    )
    val pairs = listOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 0,
        4 to 5, 5 to 6, 6 to 7, 7 to 4,
        0 to 4, 1 to 5, 2 to 6, 3 to 7
    )
    val edges = pairs.map { (a, b) -> MeshEdge3D(v[a], v[b], 56, 189, 248) }
    return Mesh3DAsset("generic_appliance", faces, edges, synthesizePointsFromFaces(faces))
}
