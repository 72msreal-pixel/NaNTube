package com.nan.nantube.data.time

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.nan.nantube.data.Account
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.NanStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object TimePrefs {
    private const val FEATURE = "time_settings"
    const val OFF = -1
    const val DEFAULT_BEDTIME = 22 * 60
    val BREAK_STEPS = listOf(15, 30, 45, 60, 90, 120, 180)
    val SHORTS_STEPS = listOf(15, 30, 45, 60, 90, 120)

    var bedtime by mutableIntStateOf(OFF)
        private set
    var breakEvery by mutableIntStateOf(OFF)
        private set
    var shortsLimit by mutableIntStateOf(OFF)
        private set

    private var account: Account? = null
    private var ownerId: String? = null

    suspend fun bind(account: Account?) {
        val id = account?.id.orEmpty()
        if (ownerId == id) return
        val json = withContext(Dispatchers.IO) { NanStorage.readJson(FEATURE, account) as? JSONObject }
        this.account = account
        ownerId = id
        bedtime = json?.optInt("bedtime", OFF) ?: OFF
        breakEvery = json?.optInt("breakEvery", OFF) ?: OFF
        shortsLimit = json?.optInt("shortsLimit", OFF) ?: OFF
    }

    suspend fun ensureLoaded() = bind(AccountStore.selected)

    fun updateBedtime(minutes: Int) {
        bedtime = minutes
        save()
    }

    fun updateBreakEvery(minutes: Int) {
        breakEvery = minutes
        save()
    }

    fun updateShortsLimit(minutes: Int) {
        shortsLimit = minutes
        save()
    }

    private fun save() {
        val json = JSONObject().put("bedtime", bedtime).put("breakEvery", breakEvery).put("shortsLimit", shortsLimit)
        val owner = account
        Thread { NanStorage.writeJson(FEATURE, owner, json) }.start()
    }
}
