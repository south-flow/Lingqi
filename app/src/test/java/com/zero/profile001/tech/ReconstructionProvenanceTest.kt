package com.zero.profile001.tech

import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconstructionProvenanceTest {
    private val service = TechRouteService(OkHttpClient())
    private val knowledge = StructuredManualKnowledge(
        "device", listOf(StructuredControl("panel", "POWER", listOf("press"), "", "", "power"))
    )
    private val measured = ControlAnchorLocalization("POWER", Anchor3D(0.1, 0.2, 0.3), 4, 1.25)

    @Test
    fun photoTexturesSurviveParsingAndArchiveSerializationWithHonestProvenance() {
        val mesh = JSONObject("""{"faces":[{"verts":[[0,0,0],[1,0,0],[1,1,0],[0,1,0]],
            "texture_index":0,"texture_anchors":[[0,0,0],[1,0,0],[1,1,0],[0,1,0]],
            "texture_anchor_uv":[[0,0],[31,0],[31,31],[0,31]]}],
            "textures":[{"data_url":"data:image/png;base64,test"}],
            "quality":{"planar_interpolation":true}}""")
        val result = service.buildModelingResult(knowledge,
            JSONObject().put("geometry_source", "colmap_dense_mesh"), emptyList(), mesh)
        assertTrue(result.pointSummaryText.contains("平面内部插值"))
        assertFalse(result.pointSummaryText.contains("实测表面"))
        val gson = com.google.gson.Gson()
        val restored = gson.fromJson(gson.toJson(result.meshAsset), Mesh3DAsset::class.java)
        assertEquals("data:image/png;base64,test", restored.textures!!.single().dataUrl)
        assertEquals(0, restored.faces.single().textureIndex)
        assertEquals(4, restored.faces.single().textureAnchors!!.size)
        assertEquals(listOf(31f, 31f), restored.faces.single().textureAnchorUv!![2])
    }

    @Test
    fun templateNeverClaimsMeasuredSupportEvenWithStaleLocalization() {
        val result = service.buildModelingResult(
            knowledge,
            JSONObject().put("geometry_source", "template").put("anchor_count", 20),
            listOf(measured),
            JSONObject().put("archetype", "keyboard")
        )
        assertTrue(result.isTemplatePreview)
        assertEquals(1, result.anchorCount)
        assertEquals("template_preview", result.interactiveAnchors.single().source)
        assertEquals(0, result.interactiveAnchors.single().supportViews)
        assertTrue(result.pointSummaryText.contains("未测量实物位置"))
    }

    @Test
    fun realGeometryDoesNotInventAnchorsWhenControlLocalizationFailed() {
        val result = service.buildModelingResult(
            knowledge,
            JSONObject().put("geometry_source", "colmap_sparse").put("anchor_count", 8),
            emptyList(), null
        )
        assertFalse(result.isTemplatePreview)
        assertEquals(0, result.anchorCount)
        assertTrue(result.interactiveAnchors.isEmpty())
    }

    @Test
    fun realGeometryPreservesMeasuredAnchorEvidence() {
        val result = service.buildModelingResult(
            knowledge, JSONObject().put("geometry_source", "colmap_sparse"), listOf(measured), null
        )
        val anchor = result.interactiveAnchors.single()
        assertEquals("triangulated", anchor.source)
        assertEquals(4, anchor.supportViews)
        assertEquals(1.25, anchor.reprojErrorPx, 0.0001)
        assertEquals(measured.anchor, anchor.position)
    }

    @Test
    fun uncalibratedGeometryWithoutMeshMetadataRemainsAnIllustration() {
        val result = service.buildModelingResult(knowledge, JSONObject(), emptyList(), null)
        assertTrue(result.isTemplatePreview)
        assertEquals("template_preview", result.interactiveAnchors.single().source)
    }

    @Test
    fun realGeometryWithoutKnowledgeDoesNotAdoptUnverifiedServerAnchors() {
        val result = service.buildModelingResult(
            StructuredManualKnowledge("device", emptyList()),
            JSONObject().put("geometry_source", "colmap_sparse")
                .put("anchors", JSONArray().put(JSONObject().put("x", 0).put("y", 0).put("z", 1))),
            emptyList(), null
        )
        assertEquals(0, result.anchorCount)
        assertTrue(result.interactiveAnchors.isEmpty())
    }
}
