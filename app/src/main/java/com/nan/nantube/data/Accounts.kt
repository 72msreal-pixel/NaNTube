package com.nan.nantube.data

import android.accounts.AccountManager
import android.content.Context
import android.webkit.CookieManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

enum class LoginKind { CODE, WEB }

data class Account(
    val id: String,
    val kind: LoginKind,
    val name: String,
    val handle: String? = null,
    val email: String? = null,
    val photo: String? = null,
    val authUser: Int = 0,
    val googleName: String? = null,
    val subs: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val expiresAt: Long = 0L,
    val pageId: String? = null
) {
    val secondary: String? get() = email ?: handle

    val tag: String get() = if (kind == LoginKind.CODE) "code" else "web"
}

object AccountStore {
    private const val PREFS = "nantube_accounts"
    private var appContext: Context? = null

    val accounts = mutableStateListOf<Account>()

    val pending = mutableStateListOf<String>()

    private val hidden = mutableSetOf<String>()
    private var selectedId by mutableStateOf<String?>(null)

    var guest by mutableStateOf(false)
        private set

    val selected: Account?
        get() = if (guest) null else accounts.firstOrNull { it.id == selectedId } ?: accounts.firstOrNull()

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        val prefs = appContext!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        try {
            val arr = JSONArray(prefs.getString("accounts", "[]"))
            for (i in 0 until arr.length()) accounts.add(fromJson(arr.getJSONObject(i)))
        } catch (_: Exception) {
        }
        selectedId = prefs.getString("selected", null)
        guest = prefs.getBoolean("guest", false)
        readStrings(prefs.getString("pending", "[]")).forEach { pending.add(it) }
        hidden.addAll(readStrings(prefs.getString("hidden", "[]")))
    }

    private fun readStrings(json: String?): List<String> = try {
        val arr = JSONArray(json ?: "[]")
        (0 until arr.length()).map { arr.getString(it) }
    } catch (_: Exception) {
        emptyList()
    }

    private fun norm(email: String) = email.trim().lowercase()

    private fun isSignedIn(email: String) = accounts.any { it.email?.let { e -> norm(e) } == norm(email) }

    private fun activeChanged(before: String?) {
        val ctx = appContext ?: return
        if (selected?.id != before) com.nan.nantube.NewUploadsWorker.onAccountSwitched(ctx)
    }

    fun upsert(account: Account, select: Boolean = true) {
        val before = selected?.id
        val i = accounts.indexOfFirst { it.id == account.id }
        if (i >= 0) accounts[i] = account else accounts.add(account)
        if (select) {
            selectedId = account.id
            guest = false
            PrivacyPrefs.updateIncognito(false)
        }
        account.email?.let { e -> pending.removeAll { norm(it) == norm(e) } }
        persist()
        activeChanged(before)
    }

    fun remove(id: String) {
        val acc = accounts.firstOrNull { it.id == id } ?: return
        val before = selected?.id
        accounts.remove(acc)
        if (selectedId == id) selectedId = accounts.firstOrNull()?.id
        appContext?.let { ctx ->
            // Dọn dữ liệu xem của acc vừa xoá để không lọt sang acc khác dùng lại cùng id.
            runCatching { WatchPositions.clear(ctx, id) }
            runCatching { ShortsSeen.clear(id) }
        }
        if (accounts.none { it.kind == LoginKind.WEB }) {
            try {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
            } catch (_: Exception) {
            }
        }
        persist()
        activeChanged(before)
    }

    fun move(fromId: String, toId: String) {
        val from = accounts.indexOfFirst { it.id == fromId }
        val to = accounts.indexOfFirst { it.id == toId }
        if (from < 0 || to < 0 || from == to) return
        accounts.add(to, accounts.removeAt(from))
        persist()
    }

    fun addPending(email: String) {
        val e = email.trim()
        if (e.isEmpty()) return
        hidden.remove(norm(e))
        if (!isSignedIn(e) && pending.none { norm(it) == norm(e) }) pending.add(e)
        persist()
    }

    fun dropPending(email: String) {
        if (pending.removeAll { norm(it) == norm(email) }) persist()
    }

    fun replace(account: Account) {
        val i = accounts.indexOfFirst { it.id == account.id }
        if (i < 0) return
        accounts[i] = account
        account.email?.let { e -> pending.removeAll { norm(it) == norm(e) } }
        persist()
    }

    fun libraryPrefs(): android.content.SharedPreferences? =
        appContext?.getSharedPreferences("nantube_library", Context.MODE_PRIVATE)

    var permissionAsked: Boolean
        get() = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.getBoolean("permAsked", false) ?: false
        set(v) {
            appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean("permAsked", v)?.apply()
        }

    fun removePending(email: String) {
        pending.removeAll { norm(it) == norm(email) }
        hidden.add(norm(email))
        persist()
    }

    fun refreshDeviceAccounts(context: Context) {
        try {
            val found = AccountManager.get(context).getAccountsByType("com.google").map { it.name }
            var changed = false
            for (e in found) {
                if (norm(e) in hidden || isSignedIn(e) || pending.any { norm(it) == norm(e) }) continue
                pending.add(e)
                changed = true
            }
            if (changed) persist()
        } catch (_: Exception) {
        }
    }

    fun updateTokens(id: String, accessToken: String, expiresAt: Long) {
        val i = accounts.indexOfFirst { it.id == id }
        if (i < 0) return
        accounts[i] = accounts[i].copy(accessToken = accessToken, expiresAt = expiresAt)
        persist()
    }

    fun useGuest() {
        val before = selected?.id
        guest = true
        PrivacyPrefs.updateIncognito(false)
        persist()
        activeChanged(before)
    }

    fun select(id: String) {
        val before = selected?.id
        selectedId = id
        guest = false
        PrivacyPrefs.updateIncognito(false)
        persist()
        activeChanged(before)
    }

    private fun accountsJson() = JSONArray().also { arr -> accounts.forEach { arr.put(toJson(it)) } }

    private fun persist() {
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("accounts", accountsJson().toString())
            .putString("selected", selectedId)
            .putBoolean("guest", guest)
            .putString("pending", JSONArray(pending.toList()).toString())
            .putString("hidden", JSONArray(hidden.toList()).toString())
            .apply()
    }

    private fun JSONObject.optText(key: String): String? = optString(key).takeIf { it.isNotBlank() && it != "null" }

    private fun toJson(a: Account) = JSONObject()
        .put("id", a.id).put("kind", a.kind.name).put("name", a.name)
        .put("handle", a.handle ?: JSONObject.NULL).put("email", a.email ?: JSONObject.NULL)
        .put("photo", a.photo ?: JSONObject.NULL).put("authUser", a.authUser)
        .put("googleName", a.googleName ?: JSONObject.NULL).put("subs", a.subs ?: JSONObject.NULL)
        .put("accessToken", a.accessToken ?: JSONObject.NULL)
        .put("refreshToken", a.refreshToken ?: JSONObject.NULL)
        .put("expiresAt", a.expiresAt)
        .put("pageId", a.pageId ?: JSONObject.NULL)

    private fun fromJson(o: JSONObject) = Account(
        id = o.getString("id"),
        kind = LoginKind.valueOf(o.getString("kind")),
        name = o.getString("name"),
        handle = o.optText("handle"),
        email = o.optText("email"),
        photo = o.optText("photo"),
        authUser = o.optInt("authUser", 0),
        googleName = o.optText("googleName"),
        subs = o.optText("subs"),
        accessToken = o.optText("accessToken"),
        refreshToken = o.optText("refreshToken"),
        expiresAt = o.optLong("expiresAt", 0L),
        pageId = o.optText("pageId")
    )
}
