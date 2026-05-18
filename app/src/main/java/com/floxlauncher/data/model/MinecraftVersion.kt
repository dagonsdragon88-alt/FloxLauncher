package com.floxlauncher.data.model

import com.google.gson.annotations.SerializedName

/**
 * Top-level version manifest from Mojang's /mc/game/version_manifest_v2.json
 */
data class VersionManifest(
    val latest: LatestVersions,
    val versions: List<VersionEntry>
)

data class LatestVersions(
    val release: String,
    val snapshot: String
)

data class VersionEntry(
    val id: String,
    val type: String, // "release" or "snapshot"
    val url: String,
    val time: String,
    @SerializedName("releaseTime") val releaseTime: String
)

/**
 * Detailed version JSON (the per-version manifest downloaded from Mojang)
 */
data class VersionDetail(
    val id: String,
    val type: String,
    val time: String,
    @SerializedName("releaseTime") val releaseTime: String,
    val mainClass: String,
    val arguments: VersionArguments?,
    val libraries: List<Library>,
    val downloads: VersionDownloads,
    val assetIndex: AssetIndex,
    val assets: String,
    @SerializedName("complianceLevel") val complianceLevel: Int = 0,
    val logging: LoggingConfig? = null,
    val javaVersion: JavaVersion? = null
)

data class VersionArguments(
    val game: List<Any>,
    val jvm: List<Any>
)

data class Library(
    val name: String,
    val downloads: LibraryDownloads,
    val rules: List<LibraryRule>? = null,
    val natives: Map<String, String>? = null,
    val extract: ExtractConfig? = null
)

data class LibraryDownloads(
    val artifact: LibraryArtifact? = null,
    val classifiers: Map<String, LibraryArtifact>? = null
)

data class LibraryArtifact(
    val path: String,
    val sha1: String,
    val size: Long,
    val url: String
)

data class LibraryRule(
    val action: String, // "allow" or "disallow"
    val os: OsRule? = null
)

data class OsRule(
    val name: String? = null,
    val arch: String? = null
)

data class ExtractConfig(
    val exclude: List<String>? = null
)

data class VersionDownloads(
    val client: DownloadEntry,
    val client_mappings: DownloadEntry? = null,
    val server: DownloadEntry? = null,
    val server_mappings: DownloadEntry? = null
)

data class DownloadEntry(
    val sha1: String,
    val size: Long,
    val url: String
)

data class AssetIndex(
    val id: String,
    val sha1: String,
    val size: Long,
    val url: String,
    @SerializedName("totalSize") val totalSize: Long = 0
)

data class LoggingConfig(
    val client: LoggingClient? = null
)

data class LoggingClient(
    val argument: String,
    val file: LoggingFile,
    val type: String
)

data class LoggingFile(
    val id: String,
    val sha1: String,
    val size: Long,
    val url: String
)

data class JavaVersion(
    val component: String,
    val majorVersion: Int
)

/**
 * Asset index file downloaded from assetIndex.url
 */
data class AssetIndexFile(
    val objects: Map<String, AssetObject>
)

data class AssetObject(
    val hash: String,
    val size: Long
)
