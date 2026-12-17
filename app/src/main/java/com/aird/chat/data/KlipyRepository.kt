package com.aird.chat.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class KlipyGif(
    val id: String,
    val title: String,
    val url: String,
    val previewUrl: String,
)

object KlipyRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchGifs(query: String): List<KlipyGif> = withContext(Dispatchers.IO) {
        val q = query.trim()
        val klipyList = if (q.isEmpty()) fetchKlipy("https://api.klipy.co/api/v1/gifs/trending")
        else fetchKlipy("https://api.klipy.co/api/v1/gifs/search?q=${URLEncoder.encode(q, "UTF-8")}")

        if (klipyList.isNotEmpty()) return@withContext klipyList

        val fallbackUrl = if (q.isEmpty()) "https://api.klipy.co/v1/search?q=trending"
        else "https://api.klipy.co/v1/search?q=${URLEncoder.encode(q, "UTF-8")}"
        fetchKlipy(fallbackUrl)
    }

    private fun fetchKlipy(endpoint: String): List<KlipyGif> {
        val request = Request.Builder()
            .url(endpoint)
            .header("User-Agent", "Aird/0.1.0 Android App")
            .header("Accept", "application/json")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful || body.isBlank()) return emptyList()
                parseGifs(JSONObject(body))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseGifs(json: JSONObject): List<KlipyGif> {
        val list = mutableListOf<KlipyGif>()
        val dataArray = json.optJSONArray("data")
            ?: json.optJSONArray("result")
            ?: json.optJSONArray("gifs")
            ?: json.optJSONArray("results")
            ?: JSONArray()

        for (i in 0 until dataArray.length()) {
            val item = dataArray.optJSONObject(i) ?: continue
            val id = item.optString("id").ifEmpty { "gif_$i" }
            val title = item.optString("title").ifEmpty { "GIF" }

            var url = item.optString("url")
                .ifEmpty { item.optString("gif_url") }
                .ifEmpty { item.optString("webp") }
                .ifEmpty { item.optString("mp4") }

            var preview = item.optString("preview")
                .ifEmpty { item.optString("preview_url") }
                .ifEmpty { url }

            val images = item.optJSONObject("images") ?: item.optJSONObject("media")
            if (images != null) {
                val original = images.optJSONObject("original") ?: images.optJSONObject("gif")
                val downsized = images.optJSONObject("fixed_height") ?: images.optJSONObject("preview") ?: original
                if (original != null) url = original.optString("url").ifEmpty { url }
                if (downsized != null) preview = downsized.optString("url").ifEmpty { preview }
            }

            if (url.isNotBlank()) {
                list.add(KlipyGif(id = id, title = title, url = url, previewUrl = preview.ifBlank { url }))
            }
        }
        return list
    }
}
