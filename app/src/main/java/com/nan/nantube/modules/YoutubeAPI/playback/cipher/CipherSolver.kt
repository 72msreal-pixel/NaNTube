package com.nan.nantube.data

import android.content.Context
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

internal object CipherSolver {
    class Solved(val values: Map<String, Map<String, String>>, val error: String?)

    private val lock = Mutex()
    private var library: String? = null
    private var preparedFor: String? = null
    private var prepared: String? = null

    suspend fun solve(context: Context, player: PlayerJs.Player, challenges: Map<String, List<String>>): Solved = lock.withLock {
        val tasks = challenges.filterValues { it.isNotEmpty() }.toList()
        val requests = JSONArray()
        tasks.forEach { (type, inputs) -> requests.put(JSONObject().put("type", type).put("challenges", JSONArray(inputs))) }
        val cached = prepared?.takeIf { preparedFor == player.path }
        val libs = library ?: context.assets.open("player-solver.js").bufferedReader().use { it.readText() }
            .also { library = it }

        val output = JSONObject(JsSandbox.evaluate(context) { out ->
            out.write(libs)
            out.write("\n;JSON.stringify(jsc({requests:$requests,")
            if (cached != null) {
                out.write("type:'preprocessed',preprocessed_player:${literal(cached)}}));")
            } else {
                out.write("type:'player',output_preprocessed:true,player:${literal(player.code)}}));")
            }
        })
        if (output.optString("type") == "error") throw IOException(output.optString("error").take(160))
        output.optString("preprocessed_player").ifBlank { null }?.let {
            prepared = it
            preparedFor = player.path
        }

        val responses = output.optJSONArray("responses")
        var error: String? = null
        val values = tasks.mapIndexed { index, (type, inputs) ->
            val response = responses?.optJSONObject(index)
            val data = response?.optJSONObject("data")
            if (data == null) error = response?.optString("error")?.lineSequence()?.first()?.take(160)
            type to inputs.mapNotNull { input ->
                (data?.opt(input) as? String)
                    ?.takeIf { it.isNotBlank() && (type != "n" || (it != input && !it.startsWith("enhanced_except_"))) }
                    ?.let { input to it }
            }.toMap()
        }.toMap()
        Solved(values, error)
    }

    private fun literal(text: String): String =
        JSONObject.quote(text).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
}
