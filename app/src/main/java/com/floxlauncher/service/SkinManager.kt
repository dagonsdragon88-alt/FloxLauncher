package com.floxlauncher.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.floxlauncher.data.local.PrefsManager
import com.floxlauncher.data.model.AccountType
import com.floxlauncher.data.model.MinecraftCape
import com.floxlauncher.data.model.MinecraftProfile
import com.floxlauncher.data.model.MinecraftSkin
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Manages skin uploads, cape management, and local skin storage.
 */
class SkinManager(private val context: Context) {

    companion object {
        private const val MC_PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile"
        private const val MC_SKIN_URL = "$MC_PROFILE_URL/skins"
        private const val MC_CAPE_URL = "$MC_PROFILE_URL/capes"
    }

    private val prefs = PrefsManager(context)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()

    private val skinsDir = File(context.getExternalFilesDir(null), "skins").also { it.mkdirs() }

    /**
     * Get current profile with skins and capes from Mojang API.
     */
    suspend fun fetchProfile(accessToken: String): MinecraftProfile = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(MC_PROFILE_URL)
            .addHeader("Authorization", "Bearer $accessToken")
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string()
            ?: throw IllegalStateException("Empty profile response")
        gson.fromJson(body, MinecraftProfile::class.java)
    }

    /**
     * Upload a custom skin from a local PNG file.
     */
    suspend fun uploadSkin(
        accessToken: String,
        skinFile: File,
        variant: String = "CLASSIC" // "CLASSIC" or "SLIM"
    ): MinecraftProfile = withContext(Dispatchers.IO) {
        // Copy skin to local storage
        val localCopy = File(skinsDir, skinFile.name)
        skinFile.copyTo(localCopy, overwrite = true)

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                skinFile.name,
                skinFile.asRequestBody("image/png".toMediaType())
            )
            .addFormDataPart("variant", variant)
            .build()

        val request = Request.Builder()
            .url(MC_SKIN_URL)
            .header("Authorization", "Bearer $accessToken")
            .post(requestBody)
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string()
            ?: throw IllegalStateException("Empty skin upload response")
        gson.fromJson(body, MinecraftProfile::class.java)
    }

    /**
     * Upload a skin from a URL.
     */
    suspend fun uploadSkinFromUrl(
        accessToken: String,
        skinUrl: String,
        variant: String = "CLASSIC"
    ): MinecraftProfile = withContext(Dispatchers.IO) {
        // Download the skin file first
        val tempFile = File(skinsDir, "temp_skin_${System.currentTimeMillis()}.png")
        try {
            URL(skinUrl).openStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
            uploadSkin(accessToken, tempFile, variant)
        } finally {
            tempFile.delete()
        }
    }

    /**
     * Get all locally saved skins.
     */
    fun getSavedSkins(): List<File> {
        return skinsDir.listFiles()
            ?.filter { it.extension.equals("png", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /**
     * Save a skin PNG to local storage.
     */
    fun saveSkin(bitmap: Bitmap, name: String): File {
        val file = File(skinsDir, "$name.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    /**
     * Load a skin bitmap from local storage.
     */
    fun loadSkinBitmap(file: File): Bitmap? {
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    /**
     * Delete a saved skin.
     */
    fun deleteSkin(file: File): Boolean {
        return file.delete()
    }

    /**
     * Get available capes for the current account.
     */
    suspend fun getAvailableCapes(accessToken: String): List<MinecraftCape> {
        val profile = fetchProfile(accessToken)
        return profile.capes ?: emptyList()
    }

    /**
     * Equip a cape (change active cape).
     */
    suspend fun equipCape(accessToken: String, capeId: String): MinecraftProfile = withContext(Dispatchers.IO) {
        val jsonBody = gson.toJson(mapOf("capeId" to capeId))
        val request = Request.Builder()
            .url(MC_CAPE_URL)
            .header("Authorization", "Bearer $accessToken")
            .put(okhttp3.RequestBody.create("application/json".toMediaType(), jsonBody))
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string()
            ?: throw IllegalStateException("Empty cape response")
        gson.fromJson(body, MinecraftProfile::class.java)
    }

    /**
     * Remove active cape.
     */
    suspend fun removeCape(accessToken: String): MinecraftProfile = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(MC_CAPE_URL)
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string()
            ?: throw IllegalStateException("Empty cape response")
        gson.fromJson(body, MinecraftProfile::class.java)
    }

    /**
     * Download a skin image from Mojang's texture servers for preview.
     */
    suspend fun downloadSkinTexture(skinUrl: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val url = URL(skinUrl)
            val connection = url.openConnection()
            connection.connectTimeout = 10000
            BitmapFactory.decodeStream(connection.getInputStream())
        } catch (e: Exception) {
            null
        }
    }
}
