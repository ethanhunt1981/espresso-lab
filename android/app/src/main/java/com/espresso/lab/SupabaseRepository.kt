package com.espresso.lab

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

internal class SupabaseRepository(
    private val baseUrl: String = AppConfig.SUPABASE_URL,
    private val apiKey: String = AppConfig.SUPABASE_ANON_KEY
) {
    fun loadProfiles(search: String = "", roastLevel: String = ""): List<CoffeeProfile> {
        val params = mutableListOf("select=*", "order=created_at.desc", "limit=60")
        if (roastLevel.isNotBlank()) params += "roast_level=eq.${encode(roastLevel)}"
        val safeSearch = search.trim().replace(Regex("[%_\\\\]"), "")
        if (safeSearch.length >= 2) {
            params += "search_text=ilike.${encode("*$safeSearch*")}"
        }

        val rows = JSONArray(request("GET", "coffees?${params.joinToString("&")}"))
        val profiles = (0 until rows.length()).map { CoffeeProfile.fromJson(rows.getJSONObject(it)) }
        if (profiles.isEmpty()) return profiles

        val ids = profiles.mapNotNull { it.id }
        if (ids.isEmpty()) return profiles
        val voteRows = JSONArray(
            request("GET", "coffee_votes?select=coffee_id&coffee_id=${encode("in.(${ids.joinToString(",")})")}")
        )
        val counts = mutableMapOf<String, Int>()
        for (index in 0 until voteRows.length()) {
            val id = voteRows.getJSONObject(index).optString("coffee_id")
            counts[id] = (counts[id] ?: 0) + 1
        }
        return profiles.map { it.copy(votes = counts[it.id] ?: 0) }
    }

    fun insertProfile(profile: CoffeeProfile) {
        val payload = profile.toJson(includeId = false).apply {
            remove("created_at")
            remove("_local")
        }
        request("POST", "coffees", payload.toString())
    }

    fun insertVote(coffeeId: String, voterToken: String) {
        request(
            "POST",
            "coffee_votes",
            JSONObject().put("coffee_id", coffeeId).put("voter_token", voterToken).toString()
        )
    }

    private fun request(method: String, path: String, body: String? = null): String {
        val connection = (URL("${baseUrl.trimEnd('/')}/rest/v1/$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("apikey", apiKey)
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Prefer", "return=minimal")
            }
        }

        try {
            if (body != null) connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(body) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = try {
                    JSONObject(response).optString("message").ifBlank { response }
                } catch (_: Exception) {
                    response
                }
                throw SupabaseException(code, detail.take(240))
            }
            return response
        } catch (error: SupabaseException) {
            throw error
        } catch (error: Exception) {
            throw IOException("Netzwerkfehler: ${error.message ?: "Keine Verbindung"}", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
}

internal class SupabaseException(val statusCode: Int, message: String) : IOException(message)
