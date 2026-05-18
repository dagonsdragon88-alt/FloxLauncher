package com.floxlauncher.service

import android.content.Context
import com.floxlauncher.data.local.PrefsManager
import com.floxlauncher.data.model.*
import com.floxlauncher.data.network.MinecraftApiService
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Assembles JVM arguments, classpath, and launches the Minecraft process.
 * Designed for PojavLauncher-style native JVM execution on Android.
 */
class GameLauncher(private val context: Context) {

    private val prefs = PrefsManager(context)
    private val installer = GameInstaller(context)
    private val accountManager = AccountManager(context)
    private val api = MinecraftApiService()
    private val gson = Gson()

    /**
     * Launch state sealed class for UI observation.
     */
    sealed class LaunchState {
        object Preparing : LaunchState()
        data class BuildingArgs(val message: String) : LaunchState()
        data class Launching(val message: String = "Starting Minecraft...") : LaunchState()
        data class Running(val process: Process) : LaunchState()
        data class Error(val message: String) : LaunchState()
        data class Exited(val exitCode: Int) : LaunchState()
    }

    /**
     * Full launch pipeline: resolve account, build args, start process.
     */
    suspend fun launch(
        versionId: String,
        onState: (LaunchState) -> Unit
    ) = withContext(Dispatchers.IO) {
        try {
            onState(LaunchState.Preparing)

            // Resolve account
            val account = prefs.getActiveAccount()
                ?: throw IllegalStateException("No active account. Please add an account first.")

            val authToken = accountManager.getAuthToken(account)
            val settings = prefs.getGameSettings()
            val versionDetail = installer.loadVersionDetail(versionId)
                ?: throw IllegalStateException("Version $versionId is not installed")

            onState(LaunchState.BuildingArgs("Building classpath..."))

            // Build classpath
            val classpath = buildClasspath(versionDetail, versionId)

            // Build natives path
            val nativesPath = File(installer.nativesDir, versionId).absolutePath

            // Build JVM arguments
            val jvmArgs = buildJvmArgs(versionDetail, nativesPath, classpath, settings)

            // Build game arguments
            val gameArgs = buildGameArgs(
                versionDetail,
                account,
                authToken,
                versionId,
                settings
            )

            onState(LaunchState.BuildingArgs("Assembling command line..."))

            // Get Java executable path
            val javaPath = resolveJavaPath(settings)

            // Build full command
            val command = mutableListOf(javaPath)
            command.addAll(jvmArgs)
            command.add(versionDetail.mainClass)
            command.addAll(gameArgs)

            onState(LaunchState.Launching())

            // Set working directory
            val workDir = resolveGameDirectory(settings)

            // Launch process
            val processBuilder = ProcessBuilder(command)
            processBuilder.directory(workDir)
            processBuilder.environment().apply {
                put("HOME", workDir.absolutePath)
                put("JAVA_HOME", File(javaPath).parentFile?.parent ?: "")
            }
            processBuilder.redirectErrorStream(true)

            val process = processBuilder.start()
            onState(LaunchState.Running(process))

            // Read output in background
            val exitCode = process.waitFor()
            onState(LaunchState.Exited(exitCode))

        } catch (e: Exception) {
            onState(LaunchState.Error(e.message ?: "Unknown launch error"))
        }
    }

    /**
     * Build the classpath string from libraries + client JAR.
     */
    private fun buildClasspath(versionDetail: VersionDetail, versionId: String): String {
        val entries = mutableListOf<String>()

        // Add client JAR
        entries.add(File(installer.versionsDir, "$versionId/$versionId.jar").absolutePath)

        // Add library JARs
        for (library in versionDetail.libraries) {
            if (!shouldIncludeLibrary(library)) continue
            library.downloads.artifact?.let { artifact ->
                val file = File(installer.librariesDir, artifact.path)
                if (file.exists()) {
                    entries.add(file.absolutePath)
                }
            }
        }

        return entries.joinToString(":")
    }

    /**
     * Build JVM arguments.
     */
    private fun buildJvmArgs(
        versionDetail: VersionDetail,
        nativesPath: String,
        classpath: String,
        settings: GameSettings
    ): List<String> {
        val args = mutableListOf<String>()

        // Memory allocation
        args.add("-Xms${settings.ramAllocationMb}M")
        args.add("-Xmx${settings.ramAllocationMb}M")

        // Natives directory
        args.add("-Djava.library.path=$nativesPath")

        // Classpath
        args.add("-cp")
        args.add(classpath)

        // Renderer-specific GL args
        args.addAll(settings.renderer.glArgs)

        // Version-specific JVM args from manifest
        versionDetail.arguments?.jvm?.forEach { arg ->
            when (arg) {
                is String -> {
                    val resolved = arg
                        .replace("\${natives_directory}", nativesPath)
                        .replace("\${launcher_name}", "FloxLauncher")
                        .replace("\${launcher_version}", "1.0.0")
                        .replace("\${classpath}", classpath)
                        .replace("\${library_directory}", installer.librariesDir.absolutePath)
                        .replace("\${classpath_separator}", ":")
                    if (!resolved.contains("\${")) args.add(resolved)
                }
            }
        }

        // Logging config
        versionDetail.logging?.client?.let { logging ->
            val logFile = File(installer.gameDir, "assets/log_configs/${logging.file.id}")
            args.add(logging.argument.replace("\${path}", logFile.absolutePath))
        }

        return args
    }

    /**
     * Build game arguments (username, token, version, etc.).
     */
    private fun buildGameArgs(
        versionDetail: VersionDetail,
        account: Account,
        authToken: String,
        versionId: String,
        settings: GameSettings
    ): List<String> {
        val args = mutableListOf<String>()

        // Handle modern argument format (1.13+)
        versionDetail.arguments?.game?.forEach { arg ->
            when (arg) {
                is String -> {
                    val resolved = resolveGameArg(
                        arg, account, authToken, versionId, versionDetail, settings
                    )
                    args.add(resolved)
                }
                is Map<*, *> -> {
                    // Conditional argument rules — simplified handling
                    val rules = arg["rules"] as? List<*> ?: return@forEach
                    val value = arg["value"]
                    // For now, include all (proper rule evaluation can be added later)
                    when (value) {
                        is String -> args.add(resolveGameArg(value, account, authToken, versionId, versionDetail, settings))
                        is List<*> -> value.forEach { v ->
                            if (v is String) args.add(resolveGameArg(v, account, authToken, versionId, versionDetail, settings))
                        }
                    }
                }
            }
        }

        // Fallback for older versions (pre-1.13) using legacy arguments
        if (args.isEmpty()) {
            args.addAll(buildLegacyGameArgs(account, authToken, versionId, versionDetail, settings))
        }

        return args
    }

    private fun resolveGameArg(
        arg: String,
        account: Account,
        authToken: String,
        versionId: String,
        versionDetail: VersionDetail,
        settings: GameSettings
    ): String {
        return arg
            .replace("\${auth_player_name}", account.username)
            .replace("\${auth_session}", authToken)
            .replace("\${auth_access_token}", authToken)
            .replace("\${auth_uuid}", account.uuid)
            .replace("\${user_properties}", "{}")
            .replace("\${user_type}", if (account.type == AccountType.MICROSOFT) "msa" : "mojang")
            .replace("\${version_name}", versionId)
            .replace("\${game_directory}", resolveGameDirectory(settings).absolutePath)
            .replace("\${assets_root}", File(installer.gameDir, "assets").absolutePath)
            .replace("\${assets_index_name}", versionDetail.assetIndex.id)
            .replace("\${version_type}", versionDetail.type)
            .replace("\${resolution_width}", "854")
            .replace("\${resolution_height}", "480")
    }

    private fun buildLegacyGameArgs(
        account: Account,
        authToken: String,
        versionId: String,
        versionDetail: VersionDetail,
        settings: GameSettings
    ): List<String> {
        return listOf(
            "--username", account.username,
            "--version", versionId,
            "--gameDir", resolveGameDirectory(settings).absolutePath,
            "--assetsDir", File(installer.gameDir, "assets").absolutePath,
            "--assetIndex", versionDetail.assetIndex.id,
            "--accessToken", authToken,
            "--uuid", account.uuid,
            "--userProperties", "{}",
            "--userType", if (account.type == AccountType.MICROSOFT) "msa" else "mojang",
            "--versionType", versionDetail.type
        )
    }

    private fun resolveJavaPath(settings: GameSettings): String {
        if (settings.javaPath.isNotBlank() && File(settings.javaPath).exists()) {
            return settings.javaPath
        }
        // Try common Android Java paths
        val candidates = listOf(
            "/system/bin/java",
            "/data/data/net.kdt.pojavlaunch/jre/bin/java",
            context.getExternalFilesDir(null)?.let { File(it, "jre/bin/java").absolutePath } ?: ""
        )
        return candidates.firstOrNull { it.isNotBlank() && File(it).exists() }
            ?: "java" // fall back to PATH
    }

    private fun resolveGameDirectory(settings: GameSettings): File {
        return if (settings.gameDirectory.isNotBlank()) {
            File(settings.gameDirectory).also { it.mkdirs() }
        } else {
            installer.gameDir
        }
    }

    private fun shouldIncludeLibrary(library: Library): Boolean {
        library.rules?.let { rules ->
            var allowed = true
            for (rule in rules) {
                when (rule.action) {
                    "allow" -> allowed = rule.os == null || rule.os.name == "linux"
                    "disallow" -> if (rule.os == null || rule.os.name == "linux") allowed = false
                }
            }
            return allowed
        }
        return true
    }
}
