package com.nan.nantube.data

import org.json.JSONObject

object PollVotes {
    private const val KEY = "poll_votes"
    private const val MAX_ENTRIES = 40

    fun get(account: Account, pollId: String): Int? =
        load().optInt(key(account, pollId), -1).takeIf { it >= 0 }

    fun save(account: Account, pollId: String, choice: Int) {
        if (choice < 0) return
        val votes = load().put(key(account, pollId), choice)
        while (votes.length() > MAX_ENTRIES) votes.remove(votes.keys().next())
        AccountStore.libraryPrefs()?.edit()?.putString(KEY, votes.toString())?.apply()
    }

    private fun key(account: Account, pollId: String) = "${account.id}|$pollId"

    private fun load(): JSONObject =
        runCatching { JSONObject(AccountStore.libraryPrefs()?.getString(KEY, null) ?: "{}") }.getOrDefault(JSONObject())
}
