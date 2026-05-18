package com.floxlauncher.service

import android.content.Context
import com.floxlauncher.data.local.PrefsManager
import com.floxlauncher.data.model.*
import com.floxlauncher.data.network.ModApiService
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Manages mod searching, downloading, and installation for the local mods/ directory.
 */
class ModManager(private val context: Context) {

    private val api = ModApiService()
    private val prefs = PrefsManager(context)
    private val installer = GameInstaller(context)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()

    val modsDir: File = installer.modsDir

    /**
     * Search mods on CurseForge.
     */
    suspend fun searchCurseForge(
        query: String,
        gameVersion: String? = null,
        modLoader: ModLoader? = null,
        pageSize: Int = 20,
        page: Int = 0
    ): List<CurseForgeMod> {
        val loaderId = when (modLoader) {
            ModLoader.FABRIC -> "4"
            ModLoader.FORGE -> "1"
            ModLoader.QUILT -> "5"
            ModLoader.NEOFORGE -> "6"
            else -> null
        }
        val response = api.searchCurseForge(query, gameVersion, loaderId, pageSize, page * pageSize)
        return response.data
    }

    /**
     * Search mods on Modrinth.
     */
    suspend fun searchModrinth(
        query: String,
        gameVersion: String? = null,
        modLoader: ModLoader? = null,
        limit: Int = 20,
        offset: Int = 0
    ): List<ModrinthHit> {
        val loaderSlug = modLoader?.id
        val response = api.searchModrinth(query, gameVersion, loaderSlug, limit, offset)
        return response.hits
    }

    /**
     * Download and install a CurseForge mod.
     */
    suspend fun installCurseForgeMod(
        mod: CurseForgeMod,
        gameVersion: String,
        modLoader: ModLoader,
        onProgress: ((Float) -> Unit)? = null
    ): Result<InstalledMod> = withContext(Dispatchers.IO) {
        try {
            // Find the matching file
            val file = mod.latestFiles?.firstOrNull { file ->
                file.gameVersions.contains(gameVersion) &&
                        matchesLoader(file, modLoader)
            } ?: throw IllegalStateException("No compatible file found for ${mod.name}")

            val downloadUrl = file.downloadUrl
                ?: throw IllegalStateException("No download URL available for ${mod.name}")

            onProgress?.invoke(0f)
            val dest = File(modsDir, file.fileName)
            api.downloadFile(downloadUrl, dest, onProgress = { read, total ->
                onProgress?.invoke(read.toFloat() / total)
            })

            val installed = InstalledMod(
                fileName = file.fileName,
                displayName = mod.name,
                version = gameVersion,
                modLoader = modLoader.displayName,
                source = ModSource.CURSEFORGE,
                sourceId = mod.id.toString(),
                iconUrl = mod.logo?.thumbnailUrl
            )

            saveInstalledMod(installed)
            Result.success(installed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Download and install a Modrinth mod.
     */
    suspend fun installModrinthMod(
        projectId: String,
        modName: String,
        gameVersion: String,
        modLoader: ModLoader,
        iconUrl: String? = null,
        onProgress: ((Float) -> Unit)? = null
    ): Result<InstalledMod> = withContext(Dispatchers.IO) {
        try {
            val versions = api.getModrinthVersions(
                projectId,
                listOf(modLoader.id),
                listOf(gameVersion)
            )
            val version = versions.firstOrNull()
                ?: throw IllegalStateException("No compatible version found for $modName")

            val file = version.files.firstOrNull { it.primary }
                ?: version.files.firstOrNull()
                ?: throw IllegalStateException("No downloadable file for $modName")

            onProgress?.invoke(0f)
            val dest = File(modsDir, file.filename)
            api.downloadFile(file.url, dest, onProgress = { read, total ->
                onProgress?.invoke(read.toFloat() / total)
            })

            val installed = InstalledMod(
                fileName = file.filename,
                displayName = modName,
                version = gameVersion,
                modLoader = modLoader.displayName,
                source = ModSource.MODRINTH,
                sourceId = projectId,
                iconUrl = iconUrl
            )

            saveInstalledMod(installed)
            Result.success(installed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Get all installed mods.
     */
    fun getInstalledMods(): List<InstalledMod> {
        val saved = prefs.getInstalledMods().toMutableList()
        // Sync with actual files in mods directory
        val actualFiles = modsDir.listFiles()
            ?.filter { it.extension.equals("jar", ignoreCase = true) }
            ?.map { it.name }
            ?: emptyList()

        // Remove entries for files that no longer exist
        val synced = saved.filter { mod -> actualFiles.contains(mod.fileName) }
        if (synced.size != saved.size) {
            prefs.saveInstalledMods(synced)
        }
        return synced
    }

    /**
     * Delete an installed mod.
     */
    fun deleteMod(installedMod: InstalledMod): Boolean {
        val file = File(modsDir, installedMod.fileName)
        val deleted = file.delete()
        if (deleted) {
            val mods = prefs.getInstalledMods().toMutableList()
            mods.removeAll { it.fileName == installedMod.fileName }
            prefs.saveInstalledMods(mods)
        }
        return deleted
    }

    /**
     * Toggle mod enabled/disabled state (rename .jar to .jar.disabled and back).
     */
    fun toggleMod(installedMod: InstalledMod): Boolean {
        val file = File(modsDir, installedMod.fileName)
        val disabledFile = File(modsDir, "${installedMod.fileName}.disabled")

        return if (file.exists()) {
            file.renameTo(disabledFile)
            updateModEnabled(installedMod.fileName, false)
            true
        } else if (disabledFile.exists()) {
            disabledFile.renameTo(file)
            updateModEnabled(installedMod.fileName, true)
            true
        } else {
            false
        }
    }

    // ── Private helpers ──

    private fun downloadFile(url: String, dest: File, onProgress: ((Float) -> Unit)?) {
        val request = Request.Builder().url(url).build()
        val response = client.newCall(request).execute()
        val body = response.body ?: throw IllegalStateException("Empty response")

        dest.parentFile?.mkdirs()
        val totalBytes = body.contentLength()
        var bytesRead = 0L

        body.byteStream().use { input ->
            dest.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                    bytesRead += read
                    if (totalBytes > 0) {
                        onProgress?.invoke(bytesRead.toFloat() / totalBytes)
                    }
                }
            }
        }
    }

    private fun matchesLoader(file: CurseForgeFile, modLoader: ModLoader): Boolean {
        val versionStrings = file.gameVersions.map { it.lowercase() }
        return versionStrings.contains(modLoader.id) ||
                versionStrings.contains(modLoader.displayName.lowercase())
    }

    private fun saveInstalledMod(mod: InstalledMod) {
        val mods = prefs.getInstalledMods().toMutableList()
        mods.removeAll { it.fileName == mod.fileName }
        mods.add(mod)
        prefs.saveInstalledMods(mods)
    }

    private fun updateModEnabled(fileName: String, enabled: Boolean) {
        val mods = prefs.getInstalledMods().toMutableList()
        val index = mods.indexOfFirst { it.fileName == fileName }
        if (index >= 0) {
            mods[index] = mods[index].copy(isEnabled = enabled)
            prefs.saveInstalledMods(mods)
        }
    }
}
