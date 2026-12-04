package com.nan.nantube.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * WEB and TV responses carry no channel guidelines; the ANDROID client does, in the first comments
 * page. Two calls: `next` for the comments token, then the continuation.
 * Found rules are cached for the app run. "None found" is cached briefly, because the answer is
 * sometimes missing from an otherwise healthy response; errors are never cached.
 */
object GuidelinesProbe {
    private const val ATTEMPTS = 2
    private const val NONE_TTL_MS = 3 * 60_000L

    private val lock = Mutex()
    private val found = HashMap<String, ChannelRules>()
    private val none = HashMap<String, Long>()

    suspend fun fetch(videoId: String): ChannelRules? = lock.withLock {
        found[videoId]?.let { return@withLock it }
        val now = System.currentTimeMillis()
        if (now - (none[videoId] ?: 0L) < NONE_TTL_MS) return@withLock null
        var completed = false
        repeat(ATTEMPTS) { attempt ->
            if (attempt > 0) delay(600)
            var rules: ChannelRules? = null
            val done = try {
                rules = load(videoId)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            rules?.let {
                if (found.size > 200) found.clear()
                found[videoId] = it
                return@withLock it
            }
            if (done) completed = true
        }
        if (completed) {
            if (none.size > 200) none.clear()
            none[videoId] = now
        }
        null
    }

    private suspend fun load(videoId: String): ChannelRules? {
        val root = InnerTube.callAndroid("next", JSONObject().put("videoId", videoId))
        val token = CommentsRepository.commentsToken(root) ?: return null
        return ChannelRulesParser.find(InnerTube.callAndroid("next", JSONObject().put("continuation", token)))
    }
}
