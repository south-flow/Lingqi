package com.zero.profile001.tech

/** 技术数据模型：定义结构化知识、重建结果与定位追踪的数据结构。 */

import kotlin.math.hypot

data class StructuredControl(
    val module: String,
    val control: String,
    val steps: List<String>,
    val description: String,
    val spatialDescription: String,
    val anchorRef: String
)

data class StructuredManualKnowledge(
    val deviceName: String,
    val controls: List<StructuredControl>
)

data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float
)

data class MeshFace3D(
    val verts: List<Vec3>,
    val r: Int,
    val g: Int,
    val b: Int,
    val label: String = "",
    val textureIndex: Int? = null,
    val textureAnchors: List<Vec3>? = null,
    val textureAnchorUv: List<List<Float>>? = null
)

data class MeshEdge3D(
    val start: Vec3,
    val end: Vec3,
    val r: Int,
    val g: Int,
    val b: Int
)

data class Point3DColor(
    val x: Float,
    val y: Float,
    val z: Float,
    val r: Int,
    val g: Int,
    val b: Int
)

data class MeshTexture(val dataUrl: String)

data class Mesh3DAsset(
    val archetype: String,
    val faces: List<MeshFace3D>,
    val edges: List<MeshEdge3D>,
    val pointCloud: List<Point3DColor>,
    val textures: List<MeshTexture>? = null
)

data class InteractiveControlAnchor(
    val anchorRef: String,
    val controlName: String,
    val module: String,
    val description: String,
    val spatialDescription: String,
    val steps: List<String>,
    val position: Anchor3D,
    val nbv: BestViewScore,
    val supportViews: Int = 0,
    val reprojErrorPx: Double = 0.0,
    val source: String = "asset"
)

data class ThreeDModelingResult(
    val gaussianCountText: String,
    val anchorCount: Int,
    val modelUrl: String?,
    val previewImageUrl: String?,
    val pointSummaryText: String,
    val deviceName: String = "智能设备",
    val reconstructionId: String? = null,
    val meshAsset: Mesh3DAsset? = null,
    val interactiveAnchors: List<InteractiveControlAnchor> = emptyList(),
    val isTemplatePreview: Boolean = false
)

data class RealtimeGuideStartResult(
    val sessionId: String,
    val confidence: Double,
    val fpsText: String,
    val initialPointX: Double?,
    val initialPointY: Double?
)

data class TrackingFrameResult(
    val frameId: Long,
    val confidence: Double,
    val centerX: Double,
    val centerY: Double,
    val areaRatio: Double,
    val driftPixels: Double,
    val relocalized: Boolean,
    val centerNormX: Float = 0.5f,
    val centerNormY: Float = 0.5f,
    val bboxNorm: List<Float> = emptyList(),
    val polygonNorm: List<Pair<Float, Float>> = emptyList(),
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val groundingSource: String = "",
    val errorCode: String = ""
)

data class CameraObservation(
    val cameraId: String,
    val point2D: Pair<Double, Double>,
    val rayOrigin: Triple<Double, Double, Double>,
    val rayDirection: Triple<Double, Double, Double>
)

data class Anchor3D(
    val x: Double,
    val y: Double,
    val z: Double
)

data class BestViewScore(
    val yaw: Double,
    val pitch: Double,
    val distance: Double,
    val score: Double
)

data class ViewPoint2D(
    val x: Double,
    val y: Double,
    val confidence: Double
)

data class ControlAnchorLocalization(
    val control: String,
    val anchor: Anchor3D,
    val supportViews: Int,
    val meanReprojectionErrorPx: Double
)

data class UiAnchorState(
    val x: Float,
    val y: Float,
    val isRejected: Boolean
) {
    fun pixelDriftTo(other: UiAnchorState): Double = hypot((x - other.x).toDouble(), (y - other.y).toDouble())
}
