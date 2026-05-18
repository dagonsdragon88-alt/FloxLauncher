package com.floxlauncher.service

import android.content.Context
import com.floxlauncher.data.local.PrefsManager
import com.floxlauncher.data.model.*
import com.floxlauncher.data.network.MinecraftApiService
import com.google.gson.Gson
import kotlinx.coroutines.*
import java.io.File
import java.security.MessageDigest

/**
 * Downloads and installs Minecraft: version JSON, client JAR, libraries, natives, assets.
 */
class GameInstaller(private val context: Context) {

    private val api = MinecraftApiService()
    private val prefs = PrefsManager(context)
    private val gson = Gson()

    // Base game directory: /sdcard/Android/data/com.floxlauncher/.minecraft/
    val gameDir: File = File(context.getExternalFilesDir(null), ".minecraft").also { it.mkdirs() }
    val versionsDir = File(gameDir, "versions")
    val librariesDir = File(gameDir, "libraries")
    val assetsDir = File(gameDir, "assets")
    val nativesDir = File(gameDir, "natives")
    val modsDir = File(gameDir, "mods")

    init {
        listOf(versionsDir, librariesDir, assetsDir, nativesDir, modsDir).forEach { it.mkdirs() }
    }

    /**
     * State emitted during installation.
     */
    sealed class InstallState {
        object Idle : InstallState()
        data class FetchingManifest(val message: String = "Fetching version manifest...") : InstallState()
        data class Downloading(val phase: String, val progress: Float) : InstallState()
        data class Extracting(val message: String) : InstallState()
        data class Complete(val versionId: String) : InstallState()
        data class Error(val message: String) : InstallState()
    }

    /**
     * Install a specific Minecraft version end-to-end.
     */
    suspend fun installVersion(
        versionId: String,
        onState: (InstallState) -> Unit
    ) = withContext(Dispatchers.IO) {
        try {
            onState(InstallState.FetchingManifest())

            // 1. Fetch version manifest and find the target version
            val manifest = api.fetchVersionManifest()
            val entry = manifest.versions.find { it.id == versionId }
                ?: throw IllegalArgumentException("Version $versionId not found in manifest")

            // 2. Download the version detail JSON
            onState(InstallState.Downloading("Version JSON", 0f))
            val versionDir = File(versionsDir, versionId)
            versionDir.mkdirs()
            val versionJsonFile = File(versionDir, "$versionId.json")

            if (!versionJsonFile.exists()) {
                api.downloadFile(entry.url, versionJsonFile)
            }
            val versionDetail = gson.fromJson(versionJsonFile.readText(), VersionDetail::class.java)

            // 3. Download client JAR
            onState(InstallState.Downloading("Client JAR", 0f))
            val clientJar = File(versionDir, "$versionId.jar")
            if (!clientJar.exists()) {
                api.downloadFile(
                    versionDetail.downloads.client.url,
                    clientJar,
                    versionDetail.downloads.client.sha1,
                    versionDetail.downloads.client.size
                ) { read, total ->
                    onState(InstallState.Downloading("Client JAR", read.toFloat() / total))
                }
            }

            // 4. Download libraries
            val libraries = versionDetail.libraries.filter { shouldIncludeLibrary(it) }
            libraries.forEachIndexed { index, library ->
                val progress = (index + 1).toFloat() / libraries.size
                onState(InstallState.Downloading("Libraries (${index + 1}/${libraries.size})", progress))

                // Main artifact
                library.downloads.artifact?.let { artifact ->
                    val dest = File(librariesDir, artifact.path)
                    if (!dest.exists()) {
                        api.downloadFile(artifact.url, dest, artifact.sha1, artifact.size)
                    }
                }

                // Native classifiers
                library.natives?.let { nativesMap ->
                    val osKey = getNativeOsKey()
                    nativesMap[osKey]?.let { classifier ->
                        val nativeArtifact = library.downloads.classifiers?.get(classifier)
                        nativeArtifact?.let { artifact ->
                            val dest = File(librariesDir, artifact.path)
                            if (!dest.exists()) {
                                api.downloadFile(artifact.url, dest, artifact.sha1, artifact.size)
                            }
                            // Extract native JAR
                            onState(InstallState.Extracting("Extracting natives: ${library.name}"))
                            extractNatives(dest, versionId)
                        }
                    }
                }
            }

            // 5. Download assets
            onState(InstallState.Downloading("Asset index", 0f))
            val assetIndexDir = File(assetsDir, "indexes")
            assetIndexDir.mkdirs()
            val assetIndexFile = File(assetIndexDir, "${versionDetail.assetIndex.id}.json")
            if (!assetIndexFile.exists()) {
                api.downloadFile(versionDetail.assetIndex.url, assetIndexFile)
            }
            val assetIndex = gson.fromJson(assetIndexFile.readText(), AssetIndexFile::class.java)

            val assetObjects = assetIndex.objects.entries.toList()
            val objectsDir = File(assetsDir, "objects")
            objectsDir.mkdirs()

            assetObjects.forEachIndexed { index, (key, obj) ->
                if (index % 50 == 0) {
                    onState(InstallState.Downloading("Assets (${index + 1}/${assetObjects.size})", (index + 1).toFloat() / assetObjects.size))
                }
                val hashPrefix = obj.hash.substring(0, 2)
                val dest = File(File(objectsDir, hashPrefix), obj.hash)
                if (!dest.exists()) {
                    val url = "$MinecraftApiService.RESOURCES_BASE/$hashPrefix/${obj.hash}"
                    api.downloadFile(url, dest, obj.hash, obj.size)
                }
            }

            // 6. Download logging config if present
            versionDetail.logging?.client?.let { loggingClient ->
                val logDir = File(gameDir, "assets/log_configs")
                logDir.mkdirs()
                val logFile = File(logDir, loggingClient.file.id)
                if (!logFile.exists()) {
                    api.downloadFile(loggingClient.file.url, logFile)
                }
            }

            // 7. Mark as downloaded
            prefs.addDownloadedVersion(versionId)
            onState(InstallState.Complete(versionId))

        } catch (e: Exception) {
            onState(InstallState.Error(e.message ?: "Unknown installation error"))
        }
    }

    /**
     * Get all available versions (filtered by settings).
     */
    suspend fun getAvailableVersions(): List<VersionEntry> {
        val manifest = api.fetchVersionManifest()
        val settings = prefs.getGameSettings()
        return if (settings.showSnapshots) {
            manifest.versions
        } else {
            manifest.versions.filter { it.type == "release" }
        }
    }

    /**
     * Check if a version is already installed.
     */
    fun isVersionInstalled(versionId: String): Boolean {
        val versionDir = File(versionsDir, versionId)
        return versionDir.exists() &&
                File(versionDir, "$versionId.json").exists() &&
                File(versionDir, "$versionId.jar").exists()
    }

    /**
     * Load the VersionDetail for an installed version.
     */
    fun loadVersionDetail(versionId: String): VersionDetail? {
        val jsonFile = File(versionsDir, "$versionId/$versionId.json")
        if (!jsonFile.exists()) return null
        return gson.fromJson(jsonFile.readText(), VersionDetail::class.java)
    }

    /**
     * Get the downloaded versions set.
     */
    fun getInstalledVersionIds(): Set<String> = prefs.getDownloadedVersions()

    // ── Helpers ──

    private fun shouldIncludeLibrary(library: Library): Boolean {
        library.rules?.let { rules ->
            var allowed = true
            for (rule in rules) {
                when (rule.action) {
                    "allow" -> {
                        allowed = rule.os == null || rule.os.name == getOsName()
                    }
                    "disallow" -> {
                        if (rule.os == null || rule.os.name == getOsName()) {
                            allowed = false
                        }
                    }
                }
            }
            return allowed
        }
        return true
    }

    private fun getOsName(): String = "linux" // Android is Linux-based

    private fun getNativeOsKey(): String = "natives-linux"

    private fun extractNatives(jarFile: File, versionId: String) {
        val destDir = File(nativesDir, versionId)
        destDir.mkdirs()

        java.util.jar.JarFile(jarFile).use { jar ->
            jar.entries().asSequence()
                .filter { !it.isDirectory && !it.name.startsWith("META-INF") }
                .forEach { entry ->
                    val dest = File(destDir, entry.name)
                    dest.parentFile?.mkdirs()
                    jar.getInputStream(entry).use { input ->
                        dest.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
        }
    }

    /**
     * Compute SHA-1 hex string for verification.
     */
    @Suppress("unused")
    private fun sha1Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
