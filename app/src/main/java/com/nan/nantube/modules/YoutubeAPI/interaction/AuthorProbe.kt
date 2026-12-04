package com.nan.nantube.data

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

object AuthorProbe {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    private val done = ConcurrentHashMap.newKeySet<String>()

    fun log(videoId: String, commentId: String) {
        if (!done.add(videoId)) return
        scope.launch { run(videoId, commentId) }
    }

    private suspend fun run(videoId: String, commentId: String) {
        try {
            val root = InnerTube.callAndroid("next", JSONObject().put("videoId", videoId))
            val token = CommentsRepository.commentsToken(root) ?: return DebugLog.author("android probe $videoId", "no comments token")
            val page = InnerTube.callAndroid("next", JSONObject().put("continuation", token))
            val threads = findAllKeys(page, "commentThreadRenderer") + findAllKeys(page, "commentViewModel")
            val hit = threads.firstOrNull { it.toString().contains(commentId) } ?: threads.firstOrNull()
            DebugLog.author("android probe $videoId comment=$commentId", JSONObject().put("keys", keyNames(page)).put("thread", hit))
        } catch (e: kotlinx.coroutines.CancellationException) {
            done.remove(videoId)
            throw e
        } catch (e: Exception) {
            done.remove(videoId)
            DebugLog.author("android probe failed $videoId", e.toString())
        }
    }

    private fun keyNames(node: Any?, out: MutableSet<String> = sortedSetOf()): Set<String> {
        when (node) {
            is JSONObject -> node.keys().forEach { k -> out.add(k); keyNames(node.opt(k), out) }
            is JSONArray -> for (i in 0 until node.length()) keyNames(node.opt(i), out)
        }
        return out
    }
}
