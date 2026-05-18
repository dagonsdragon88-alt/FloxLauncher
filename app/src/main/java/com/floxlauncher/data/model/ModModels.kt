package com.floxlauncher.data.model

import com.google.gson.annotations.SerializedName

// ── CurseForge API Models ──

data class CurseForgeSearchResponse(
    val data: List<CurseForgeMod>,
    val pagination: CurseForgePagination
)

data class CurseForgeMod(
    val id: Int,
    val name: String,
    val slug: String,
    val summary: String,
    @SerializedName("downloadCount") val downloads: Long,
    val logo: CurseForgeAsset? = null,
    val authors: List<CurseForgeAuthor>? = null,
    val latestFiles: List<CurseForgeFile>? = null
)

data class CurseForgeAsset(
    val thumbnailUrl: String,
    val url: String? = null
)

data class CurseForgeAuthor(
    val name: String,
    val url: String? = null
)

data class CurseForgeFile(
    val id: Int,
    val displayName: String,
    @SerializedName("fileName") val fileName: String,
    @SerializedName("downloadUrl") val downloadUrl: String? = null,
    val gameVersions: List<String>,
    val modId: Int
)

data class CurseForgePagination(
    val index: Int,
    val pageSize: Int,
    val totalCount: Int
)

// ── Modrinth API Models ──

data class ModrinthSearchResponse(
    val hits: List<ModrinthHit>,
    val offset: Int,
    val limit: Int,
    @SerializedName("total_hits") val totalHits: Int
)

data class ModrinthHit(
    val slug: String,
    val title: String,
    val description: String,
    val downloads: Long,
    val icon_url: String? = null,
    val author: String? = null,
    val project_id: String,
    val versions: List<String>
)

data class ModrinthProject(
    val id: String,
    val slug: String,
    val title: String,
    val description: String,
    val body: String? = null,
    val downloads: Long,
    val icon_url: String? = null,
    val team: String,
    val versions: List<String>
)

data class ModrinthVersion(
    val id: String,
    @SerializedName("project_id") val projectId: String,
    @SerializedName("version_number") val versionNumber: String,
    val name: String,
    val files: List<ModrinthFile>,
    val loaders: List<String>,
    @SerializedName("game_versions") val gameVersions: List<String>
)

data class ModrinthFile(
    val url: String,
    val filename: String,
    val primary: Boolean,
    val size: Long
)

// ── Local Installed Mod ──

data class InstalledMod(
    val fileName: String,
    val displayName: String,
    val version: String,
    val modLoader: String,
    val source: ModSource,
    val sourceId: String? = null,
    val iconUrl: String? = null,
    val isEnabled: Boolean = true
)

enum class ModSource(val displayName: String) {
    CURSEFORGE("CurseForge"),
    MODRINTH("Modrinth"),
    LOCAL("Local")
}

enum class ModLoader(val displayName: String, val id: String) {
    FABRIC("Fabric", "fabric"),
    QUILT("Quilt", "quilt"),
    FORGE("Forge", "forge"),
    NEOFORGE("NeoForge", "neoforge")
}

data class GameVersionFilter(
    val version: String,
    val isSelected: Boolean = false
)
