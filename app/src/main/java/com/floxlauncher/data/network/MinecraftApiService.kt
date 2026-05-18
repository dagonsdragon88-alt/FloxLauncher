package com.floxlauncher.data.network

import com.floxlauncher.data.model.AssetIndexFile
import com.floxlauncher.data.model.VersionDetail
import com.floxlauncher.data.model.VersionManifest
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Handles all Mojang/Minecraft API calls and file downloads.
 */
class MinecraftApiService {

    companion object {
        const val VERSION_MANIFEST_URL =
            "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
        const val RESOURCES_BASE = "https://resources.download.minecraft.net"
        const val LIBRARIES_BASE = "https://libraries.minecraft.net"
        const val JAVA_RUNTIME_MANIFEST =
            "https://piston-meta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    /**
     * Fetch the master version manifest listing all MC versions.
     */
    suspend fun fetchVersionManifest(): VersionManifest = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(VERSION_MANIFEST_URL).build()
        val response = client.newCall(request).execute()
        val body = response.body?.string()
            ?: throw IllegalStateException("Empty response from version manifest")
        gson.fromJson(body, VersionManifest::class.java)
    }

    /**
     * Fetch the detailed version JSON for a specific MC version.
     */
    suspend fun fetchVersionDetail(manifestUrl: String): VersionDetail = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(manifestUrl).build()
        val response = client.newCall(request).execute()
        val body = response.body?.string()
            ?: throw IllegalStateException("Empty response from version detail")
        gson.fromJson(body, VersionDetail::class.java)
    }

    /**
     * Fetch the asset index file for a version.
     */
    suspend fun fetchAssetIndex(assetIndexUrl: String): AssetIndexFile = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(assetIndexUrl).build()
        val response = client.newCall(request).execute()
        val body = response.body?.string()
            ?: throw IllegalStateException("Empty response from asset index")
        gson.fromJson(body, AssetIndexFile::class.java)
    }

    /**
     * Download a file from a URL to a local destination, skipping if already present and valid.
     */
    suspend fun downloadFile(
        url: String,
        destination: File,
        expectedSha1: String? = null,
        expectedSize: Long? = null,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        // Skip if file already exists with correct size
        if (destination.exists() && expectedSize != null && destination.length() == expectedSize) {
            return@withContext
        }

        destination.parentFile?.mkdirs()

        val request = Request.Builder().url(url).build()
        val response = client.newCall(request).execute()
        val responseBody = response.body
            ?: throw IllegalStateException("Empty response body for $url")

        val totalBytes = responseBody.contentLength()
        var bytesRead = 0L

        responseBody.byteStream().use { input ->
            destination.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                    bytesRead += read
                    onProgress?.invoke(bytesRead, totalBytes)
                }
            }
        }
    }

    /**
     * Download a string (JSON) from a URL.
     */
    suspend fun fetchString(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        val response = client.newCall(request).execute()
        response.body?.string() ?: ""
    }
}
