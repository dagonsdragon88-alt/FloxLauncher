package com.floxlauncher.data.local

import android.content.Context
import android.content.SharedPreferences
import com.floxlauncher.data.model.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Manages all persistent local storage via SharedPreferences.
 */
class PrefsManager(context: Context) {

    companion object {
        private const val PREFS_NAME = "flox_launcher_prefs"
        private const val KEY_ACCOUNTS = "accounts"
        private const val KEY_ACTIVE_ACCOUNT = "active_account_uuid"
        private const val KEY_JOYSTICK_CONFIG = "joystick_config"
        private const val KEY_GAME_SETTINGS = "game_settings"
        private const val KEY_INSTALLED_MODS = "installed_mods"
        private const val KEY_DOWNLOADED_VERSIONS = "downloaded_versions"
        private const val KEY_LAST_SELECTED_VERSION = "last_selected_version"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    // ── Accounts ──

    fun saveAccounts(accounts: List<Account>) {
        prefs.edit().putString(KEY_ACCOUNTS, gson.toJson(accounts)).apply()
    }

    fun getAccounts(): List<Account> {
        val json = prefs.getString(KEY_ACCOUNTS, null) ?: return emptyList()
        val type = object : TypeToken<List<Account>>() {}.type
        return gson.fromJson(json, type)
    }

    fun setActiveAccount(uuid: String) {
        prefs.edit().putString(KEY_ACTIVE_ACCOUNT, uuid).apply()
    }

    fun getActiveAccountUuid(): String? {
        return prefs.getString(KEY_ACTIVE_ACCOUNT, null)
    }

    fun getActiveAccount(): Account? {
        val uuid = getActiveAccountUuid() ?: return null
        return getAccounts().find { it.uuid == uuid }
    }

    // ── Joystick Config ──

    fun saveJoystickConfig(config: JoystickConfig) {
        prefs.edit().putString(KEY_JOYSTICK_CONFIG, gson.toJson(config)).apply()
    }

    fun getJoystickConfig(): JoystickConfig {
        val json = prefs.getString(KEY_JOYSTICK_CONFIG, null)
            ?: return JoystickConfig.default()
        return gson.fromJson(json, JoystickConfig::class.java)
    }

    // ── Game Settings ──

    fun saveGameSettings(settings: GameSettings) {
        prefs.edit().putString(KEY_GAME_SETTINGS, gson.toJson(settings)).apply()
    }

    fun getGameSettings(): GameSettings {
        val json = prefs.getString(KEY_GAME_SETTINGS, null)
            ?: return GameSettings()
        return gson.fromJson(json, GameSettings::class.java)
    }

    // ── Installed Mods ──

    fun saveInstalledMods(mods: List<InstalledMod>) {
        prefs.edit().putString(KEY_INSTALLED_MODS, gson.toJson(mods)).apply()
    }

    fun getInstalledMods(): List<InstalledMod> {
        val json = prefs.getString(KEY_INSTALLED_MODS, null) ?: return emptyList()
        val type = object : TypeToken<List<InstalledMod>>() {}.type
        return gson.fromJson(json, type)
    }

    // ── Downloaded Versions ──

    fun saveDownloadedVersions(versions: Set<String>) {
        prefs.edit().putStringSet(KEY_DOWNLOADED_VERSIONS, versions).apply()
    }

    fun getDownloadedVersions(): Set<String> {
        return prefs.getStringSet(KEY_DOWNLOADED_VERSIONS, emptySet()) ?: emptySet()
    }

    fun addDownloadedVersion(versionId: String) {
        val current = getDownloadedVersions().toMutableSet()
        current.add(versionId)
        saveDownloadedVersions(current)
    }

    // ── Last Selected Version ──

    fun setLastSelectedVersion(versionId: String) {
        prefs.edit().putString(KEY_LAST_SELECTED_VERSION, versionId).apply()
    }

    fun getLastSelectedVersion(): String {
        return prefs.getString(KEY_LAST_SELECTED_VERSION, "") ?: ""
    }
}
