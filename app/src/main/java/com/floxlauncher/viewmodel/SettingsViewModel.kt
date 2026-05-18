package com.floxlauncher.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.floxlauncher.data.local.PrefsManager
import com.floxlauncher.data.model.GameSettings
import com.floxlauncher.data.model.ModLoader
import com.floxlauncher.data.model.Renderer

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PrefsManager(application)

    private val _settings = MutableLiveData<GameSettings>()
    val settings: LiveData<GameSettings> = _settings

    private val _savedEvent = MutableLiveData<Boolean>()
    val savedEvent: LiveData<Boolean> = _savedEvent

    fun load() {
        _settings.value = prefs.getGameSettings()
    }

    fun updateRam(mb: Int) {
        _settings.value = _settings.value?.copy(ramAllocationMb = mb)
        autoSave()
    }

    fun updateJavaPath(path: String) {
        _settings.value = _settings.value?.copy(javaPath = path)
        autoSave()
    }

    fun updateGameDirectory(dir: String) {
        _settings.value = _settings.value?.copy(gameDirectory = dir)
        autoSave()
    }

    fun updateKeepLauncherOpen(keep: Boolean) {
        _settings.value = _settings.value?.copy(keepLauncherOpen = keep)
        autoSave()
    }

    fun updateCloseOnLaunch(close: Boolean) {
        _settings.value = _settings.value?.copy(closeOnLaunch = close)
        autoSave()
    }

    fun updateShowSnapshots(show: Boolean) {
        _settings.value = _settings.value?.copy(showSnapshots = show)
        autoSave()
    }

    fun updateRenderer(renderer: Renderer) {
        _settings.value = _settings.value?.copy(renderer = renderer)
        autoSave()
    }

    fun updatePerformanceMode(enabled: Boolean) {
        _settings.value = _settings.value?.copy(performanceMode = enabled)
        autoSave()
    }

    fun updateSelectedVersion(version: String) {
        _settings.value = _settings.value?.copy(selectedVersion = version)
        autoSave()
    }

    fun updateModLoader(loader: ModLoader) {
        _settings.value = _settings.value?.copy(selectedModLoader = loader)
        autoSave()
    }

    private fun autoSave() {
        _settings.value?.let { prefs.saveGameSettings(it) }
    }
}
