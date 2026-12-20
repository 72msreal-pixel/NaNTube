package com.nan.nantube.data

import android.util.Base64
import androidx.compose.runtime.mutableStateMapOf
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class SubChannel(val id: String, val name: String?, val avatar: String?)

object ChannelSubscriptions {
    private val changed = mutableStateMapOf<String, Boolean>()

    private val fromList = mutableStateMapOf<String, Boolean>()
    private val loading = ConcurrentHashMap.newKeySet<String>()
    private val loaded = ConcurrentHashMap.newKeySet<String>()
    private val saved = mutableStateMapOf<String, Boolean>()
    private val checked = ConcurrentHashMap.newKeySet<String>()
    private const val SAVED = "sub:"
    private const val CHANNELS_ONLY = "EgIQAg%3D%3D"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val CHANNEL_ID = Regex("UC[\\w-]{22}")

    private fun key(account: Account?, channelId: String) = "${account?.id}|$channelId"

    fun isSubscribed(account: Account?, channel: SearchResult.Channel): Boolean {
        if (account?.kind == LoginKind.CODE) preload(account)
        val key = key(account, channel.id)
        return changed[key] ?: (fromList[key] == true || (channel.subscribed ?: stored(key)) == true)
    }

    fun state(account: Account?, channelId: String?): Boolean? {
        if (account == null || channelId == null) return null
        val key = key(account, channelId)
        return changed[key] ?: fromList[key] ?: stored(key)
    }

    fun placeholder(account: Account?, channelId: String?, title: String?): SearchResult.Channel? =
        if (channelId == null || state(account, channelId) == null) null
        else SearchResult.Channel(channelId, title.orEmpty(), null, null, null)

    fun observe(account: Account?, channel: SearchResult.Channel) {
        val subscribed = channel.subscribed ?: return
        if (account == null) return
        val key = key(account, channel.id)
        if (key !in changed) save(key, subscribed || fromList[key] == true)
    }

    suspend fun refresh(account: Account, channel: SearchResult.Channel) {
        preload(account)
        val key = key(account, channel.id)
        if (key in checked) return
        try {
            VideoRepository.searchPage(channel.title, CHANNELS_ONLY, account).items
                .filterIsInstance<SearchResult.Channel>().firstOrNull { it.id == channel.id }
                ?.let {
                    observe(account, it)
                    checked.add(key)
                }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun stored(key: String): Boolean? = saved[key]
        ?: AccountStore.libraryPrefs()?.takeIf { it.contains(SAVED + key) }?.getBoolean(SAVED + key, false)

    private fun save(key: String, subscribed: Boolean) {
        if (stored(key) == subscribed) return
        saved[key] = subscribed
        AccountStore.libraryPrefs()?.edit()?.putBoolean(SAVED + key, subscribed)?.apply()
    }

    fun justSubscribed(account: Account?, channelId: String?): Boolean =
        account != null && channelId != null && changed[key(account, channelId)] == true

    fun preload(account: Account?) {
        if (account == null || account.kind != LoginKind.CODE) return
        if (account.id in loaded || !loading.add(account.id)) return
        scope.launch {
            try {
                val ids = list(account).map { it.id }
                if (ids.isNotEmpty()) {
                    ids.forEach {
                        fromList[key(account, it)] = true
                        save(key(account, it), true)
                    }
                    loaded.add(account.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                loading.remove(account.id)
            }
        }
    }

    suspend fun list(account: Account): List<SubChannel> {
        val tv = try {
            tvTabs(InnerTube.call("browse", JSONObject().put("browseId", "FEsubscriptions"), account))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (tv.isNotEmpty()) return tv
        return try {
            guideEntries(InnerTube.call("guide", JSONObject(), account, asWeb = true))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun avatarOf(node: JSONObject): String? {
        val arr = node.dig("thumbnail", "thumbnails") as? JSONArray ?: return null
        val url = arr.optJSONObject(arr.length() - 1)?.optString("url").orEmpty()
        return when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http") -> url
            else -> null
        }
    }

    private fun tvTabs(json: JSONObject): List<SubChannel> {
        val tabs = findKey(json, "tvSecondaryNavSectionRenderer")?.optJSONArray("tabs") ?: return emptyList()
        val out = ArrayList<SubChannel>()
        for (i in 0 until tabs.length()) {
            val wrapper = tabs.optJSONObject(i) ?: continue
            val tab = wrapper.optJSONObject("tabRenderer") ?: wrapper.optJSONObject("expandableTabRenderer") ?: continue
            if (i == 0 && !tab.has("thumbnail")) continue
            val endpoint = tab.dig("endpoint", "browseEndpoint") as? JSONObject
            val browseId = endpoint?.optString("browseId").orEmpty()
            val id = browseId.takeIf { CHANNEL_ID.matches(it) } ?: channelIdFromParams(endpoint?.optString("params").orEmpty())
            if (id != null) out.add(SubChannel(id, ytText(tab.opt("title")), avatarOf(tab)))
        }
        return out.distinctBy { it.id }
    }

    private fun channelIdFromParams(params: String): String? {
        if (params.isBlank()) return null
        val decoded = try {
            URLDecoder.decode(params, "UTF-8")
        } catch (_: Exception) {
            params
        }
        for (flags in intArrayOf(Base64.DEFAULT, Base64.URL_SAFE)) {
            try {
                val text = String(Base64.decode(decoded, flags), Charsets.ISO_8859_1)
                CHANNEL_ID.find(text)?.value?.let { return it }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun guideEntries(json: JSONObject): List<SubChannel> {
        val root = findKey(json, "guideSubscriptionsSectionRenderer") ?: return emptyList()
        val items = root.optJSONArray("items") ?: return emptyList()
        val entries = mutableListOf<JSONObject>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            item.optJSONObject("guideEntryRenderer")?.let(entries::add)
            item.optJSONObject("guideCollapsibleEntryRenderer")?.optJSONArray("expandableItems")?.let { arr ->
                for (j in 0 until arr.length()) arr.optJSONObject(j)?.optJSONObject("guideEntryRenderer")?.let(entries::add)
            }
        }
        val out = ArrayList<SubChannel>()
        for (e in entries) {
            if (!e.has("thumbnail")) continue
            val id = e.dig("navigationEndpoint", "browseEndpoint", "browseId") as? String
            if (id != null && CHANNEL_ID.matches(id)) out.add(SubChannel(id, ytText(e.opt("formattedTitle")), avatarOf(e)))
        }
        return out.distinctBy { it.id }
    }

    suspend fun set(account: Account, channel: SearchResult.Channel, subscribe: Boolean) = withContext(NonCancellable) {
        val params = if (subscribe) channel.subscribeParams.orEmpty() else ""
        val body = JSONObject().put("channelIds", JSONArray().put(channel.id)).put("params", params)
        InnerTube.callAny(if (subscribe) "subscription/subscribe" else "subscription/unsubscribe", body, account)
        changed[key(account, channel.id)] = subscribe
        fromList[key(account, channel.id)] = subscribe
        save(key(account, channel.id), subscribe)
    }
}
