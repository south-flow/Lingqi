package com.zero.profile001

import android.content.Context
import com.google.gson.Gson
import com.zero.profile001.tech.ThreeDModelingResult
import com.zero.profile001.tech.StructuredManualKnowledge
import java.io.File
import java.util.UUID

internal object ModelArchives {
    data class Archive(val result: ThreeDModelingResult, val frames: List<String>, val captureMode: String? = "orbit", val knowledge: StructuredManualKnowledge? = null)
    fun save(context: Context, result: ThreeDModelingResult, frames: List<String>, captureMode: String = "orbit", knowledge: StructuredManualKnowledge? = null): String {
        val id = UUID.randomUUID().toString()
        val dir = File(context.filesDir, "model_archives").apply { mkdirs() }
        val temp = File(dir, "$id.tmp")
        temp.bufferedWriter().use { writer -> Gson().toJson(Archive(result, frames, captureMode, knowledge), writer) }
        check(temp.renameTo(File(dir, "$id.json"))) { "模型保存失败" }
        return id
    }
    fun load(context: Context, id: String): Archive? = runCatching {
        require(UUID.fromString(id).toString() == id)
        File(context.filesDir, "model_archives/$id.json").bufferedReader().use { reader ->
            Gson().fromJson(reader, Archive::class.java)
        }
    }.getOrNull()
}
