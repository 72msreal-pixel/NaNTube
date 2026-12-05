package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.ExistingWorkPolicy
import com.nan.nantube.NewUploadsWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

object NotifyPrefs {
    private const val FEATURE = "notify_settings"
    val INTERVALS = listOf(5, 10, 30, 60, 180, 360, 720)
    const val MODE_ALL = 0
    const val MODE_ONE = 1

    data class Config(val enabled: Boolean = true, val intervalMin: Int = 60, val mode: Int = MODE_ALL)

    var enabled by mutableStateOf(true)
        private set
    var intervalMin by mutableIntStateOf(60)
        private set
    var mode by mutableIntStateOf(MODE_ALL)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var account: Account? = null
    private var ownerId: String? = null

    fun read(account: Account?): Config {
        val json = NanStorage.readJson(FEATURE, account) as? JSONObject ?: return Config()
        return Config(json.optBoolean("enabled", true), json.optInt("intervalMin", 60), json.optInt("mode", MODE_ALL))
    }

    suspend fun bind(account: Account?) {
        val id = account?.id.orEmpty()
        if (ownerId == id) return
        val config = withContext(Dispatchers.IO) { read(account) }
        this.account = account
        ownerId = id
        enabled = config.enabled
        intervalMin = config.intervalMin
        mode = config.mode
    }

    fun updateEnabled(context: Context, on: Boolean) = update(context, true) { enabled = on }

    fun updateInterval(context: Context, minutes: Int) = update(context, true) { intervalMin = minutes }

    fun updateMode(context: Context, value: Int) = update(context, false) { mode = value }

    private fun update(context: Context, reschedule: Boolean, change: () -> Unit) {
        change()
        val owner = account
        val json = JSONObject().put("enabled", enabled).put("intervalMin", intervalMin).put("mode", mode)
        scope.launch(Dispatchers.IO) {
            NanStorage.writeJson(FEATURE, owner, json)
            if (reschedule) NewUploadsWorker.schedule(context, ExistingWorkPolicy.REPLACE)
        }
    }

    fun intervalLabel(minutes: Int) = if (minutes < 60) tr(TextKey.Text0Minutes, minutes) else tr(TextKey.Text0Hours, minutes / 60)
}
