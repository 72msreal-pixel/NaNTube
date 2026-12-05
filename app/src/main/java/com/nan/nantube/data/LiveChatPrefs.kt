package com.nan.nantube.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

object LiveChatPrefs {
    private const val FEATURE = "live_chat_settings"

    var showPinned by mutableStateOf(true)
        private set
    var showPoll by mutableStateOf(true)
        private set
    var showXp by mutableStateOf(true)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var account: Account? = null
    private var ownerId: String? = null
    private var hooked = false

    fun bind(account: Account?) {
        val id = account?.id.orEmpty()
        if (ownerId == id) return
        ownerId = id
        this.account = account
        if (!hooked) {
            hooked = true
            NanStorage.addReloadListener { scope.launch { reload() } }
        }
        reload()
    }

    private fun reload() {
        val owner = account
        val id = ownerId
        scope.launch {
            val json = withContext(Dispatchers.IO) { NanStorage.readJson(FEATURE, owner) as? JSONObject }
            if (ownerId != id) return@launch
            showPinned = json?.optBoolean("showPinned", true) ?: true
            showPoll = json?.optBoolean("showPoll", true) ?: true
            showXp = json?.optBoolean("showXp", true) ?: true
        }
    }

    fun updatePinned(on: Boolean) = update { showPinned = on }

    fun updatePoll(on: Boolean) = update { showPoll = on }

    fun updateXp(on: Boolean) = update { showXp = on }

    private fun update(change: () -> Unit) {
        change()
        val owner = account
        val json = JSONObject().put("showPinned", showPinned).put("showPoll", showPoll).put("showXp", showXp)
        scope.launch(Dispatchers.IO) { NanStorage.writeJson(FEATURE, owner, json) }
    }
}
