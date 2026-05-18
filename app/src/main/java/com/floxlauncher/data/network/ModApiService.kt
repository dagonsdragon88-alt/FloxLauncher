package com.floxlauncher.data.network

import com.floxlauncher.data.model.*
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Unified mod search service for CurseForge and Modrinth APIs.
 */
class ModApiService {

    companion object {
        private const val CURSEFORGE_BASE = "https://api.curseforge.com/v1"
        private const val MODRINTH_BASE = "https://api.modrinth.com/v2"
        // CurseForge requires an API key — this is a placeholder; launcher ships with its own
        var curseForgeApiKey: String = ""
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    // ── CurseForge ──

    suspend fun searchCurseForge(
        query: String,
        gameVersion: String? = null,
        modLoader: String? = null,
        pageSize: Int = 20,
        index: Int = 0
    ): CurseForgeSearchResponse = withContext(Dispatchers.IO) {
        val urlBuilder = StringBuilder("$CURSEFORGE_BASE/mods/search?gameId=432&pageSize=$pageSize&index=$index&sortField=2&sortOrder=desc")
        if (!query.isBlank()) urlBuilder.append("&searchFilter=$query")
        if (!gameVersion.isNullOrBlank()) urlBuilder.append("&gameVersion=$gameVersion")
        if (!modLoader.isNullOrBlank()) urlBuilder.append("&modLoaderType=$modLoader")

        val request = Request.Builder()
            .url(urlBuilder.toString())
            .addHeader("x-api-key", curseForgeApiKey)
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string() ?: "{\"data\":[],\"pagination\":{\"index\":0,\"pageSize\":0,\"totalCount\":0}}"
        gson.fromJson(body, CurseForgeSearchResponse::class.java)
    }

    // ── Modrinth ──

    suspend fun searchModrinth(
        query: String,
        gameVersion: String? = null,
        loader: String? = null,
        limit: Int = 20,
        offset: Int = 0,
        sortBy: String = "downloads"
    ): ModrinthSearchResponse = withContext(Dispatchers.IO) {
        val facets = mutableListOf<String>()
        facets.add("[\"project_type:mod\"]")
        if (!gameVersion.isNullOrBlank()) facets.add("[\"versions:$gameVersion\"]")
        if (!loader.isNullOrBlank()) facets.add("[\"categories:$loader\"]")

        val urlBuilder = StringBuilder("$MODRINTH_BASE/search?query=$query&limit=$limit&offset=$offset&index=$sortBy")
        if (facets.isNotEmpty()) urlBuilder.append("&facets=[${facets.joinToString(",")}]")

        val request = Request.Builder()
            .url(urlBuilder.toString())
            .addHeader("User-Agent", "FloxLauncher/1.0.0")
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string() ?: "{\"hits\":[],\"offset\":0,\"limit\":0,\"total_hits\":0}"
        gson.fromJson(body, ModrinthSearchResponse::class.java)
    }

    suspend fun getModrinthVersions(
        projectId: String,
        loaders: List<String>? = null,
        gameVersions: List<String>? = null
    ): List<ModrinthVersion> = withContext(Dispatchers.IO) {
        val urlBuilder = StringBuilder("$MODRINTH_BASE/project/$projectId/version")
        val filters = mutableListOf<String>()
        if (!loaders.isNullOrEmpty()) filters.add("loaders=[${loaders.joinToString(",") { "\"$it\"" }}]")
        if (!gameVersions.isNullOrEmpty()) filters.add("game_versions=[${gameVersions.joinToString(",") { "\"$it\"" }}]")
        if (filters.isNotEmpty()) urlBuilder.append("?${filters.joinToString("&")}")

        val request = Request.Builder()
            .url(urlBuilder.toString())
            .addHeader("User-Agent", "FloxLauncher/1.0.0")
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string() ?: "[]"
        gson.fromJson(body, Array<ModrinthVersion>::class.java).toList()
    }
}
