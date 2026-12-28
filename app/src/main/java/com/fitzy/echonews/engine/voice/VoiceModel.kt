package com.fitzy.echonews.engine.voice

import org.json.JSONArray

/** The Piper voice "amy" (en_US, low), pinned to one revision of its Hugging Face repository. */
object VoiceModel {
    private const val REPO = "csukuangfj/vits-piper-en_US-amy-low"
    private const val REVISION = "76da6ca287517a49f58b943c4c4fdb0c1e94d61f"
    const val MODEL = "en_US-amy-low.onnx"
    const val TREE_URL = "https://huggingface.co/api/models/$REPO/tree/$REVISION?recursive=true"
    fun fileUrl(path: String) = "https://huggingface.co/$REPO/resolve/$REVISION/$path"
}

data class VoiceFile(val path: String, val size: Long, val sha256: String?)

/** The model, its token table and the English speech data from a repository listing. */
fun voiceFiles(treeJson: String): List<VoiceFile> {
    val tree = JSONArray(treeJson)
    return (0 until tree.length()).map { tree.getJSONObject(it) }.filter { o ->
        val path = o.getString("path")
        o.getString("type") == "file" && (path == VoiceModel.MODEL || path == "tokens.txt" ||
            path.startsWith("espeak-ng-data/") && (!path.endsWith("_dict") || path.endsWith("/en_dict")))
    }.map { o ->
        val path = o.getString("path")
        require(path.split('/').none { it == ".." || it.isEmpty() }) { "Unsafe path $path" }
        VoiceFile(path, o.getLong("size"), o.optJSONObject("lfs")?.optString("oid")?.takeIf { it.isNotEmpty() })
    }
}
