package com.floxlauncher.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.floxlauncher.data.local.PrefsManager
import com.floxlauncher.data.model.GameSettings
import com.floxlauncher.data.model.VersionEntry
import com.floxlauncher.service.GameInstaller
import com.floxlauncher.service.GameLauncher
import com.floxlauncher.service.AccountManager
import kotlinx.coroutines.launch

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PrefsManager(application)
    private val installer = GameInstaller(application)
    private val launcher = GameLauncher(application)
    private val accountManager = AccountManager(application)

    private val _username = MutableLiveData<String>()
    val username: LiveData<String> = _username

    private val _selectedVersion = MutableLiveData<String>()
    val selectedVersion: LiveData<String> = _selectedVersion

    private val _selectedModLoader = MutableLiveData<String>()
    val selectedModLoader: LiveData<String> = _selectedModLoader

    private val _launchState = MutableLiveData<GameLauncher.LaunchState>()
    val launchState: LiveData<GameLauncher.LaunchState> = _launchState

    private val _isInstalling = MutableLiveData(false)
    val isInstalling: LiveData<Boolean> = _isInstalling

    private val _installState = MutableLiveData<GameInstaller.InstallState>()
    val installState: LiveData<GameInstaller.InstallState> = _installState

    private val _availableVersions = MutableLiveData<List<VersionEntry>>()
    val availableVersions: LiveData<List<VersionEntry>> = _availableVersions

    fun load() {
        val account = accountManager.getActiveAccount()
        _username.value = account?.username ?: "Player"

        val settings = prefs.getGameSettings()
        _selectedVersion.value = settings.selectedVersion.ifBlank {
            prefs.getLastSelectedVersion().ifBlank { "1.21.1" }
        }
        _selectedModLoader.value = settings.selectedModLoader.displayName
    }

    fun loadAvailableVersions() {
        viewModelScope.launch {
            try {
                _availableVersions.value = installer.getAvailableVersions()
            } catch (_: Exception) {}
        }
    }

    /**
     * Install a version if not already present, then launch.
     */
    fun playOrInstall(versionId: String) {
        viewModelScope.launch {
            if (installer.isVersionInstalled(versionId)) {
                launchGame(versionId)
            } else {
                _isInstalling.value = true
                installer.installVersion(versionId) { state ->
                    _installState.postValue(state)
                    if (state is GameInstaller.InstallState.Complete) {
                        _isInstalling.postValue(false)
                        launchGame(versionId)
                    } else if (state is GameInstaller.InstallState.Error) {
                        _isInstalling.postValue(false)
                    }
                }
            }
        }
    }

    private suspend fun launchGame(versionId: String) {
        prefs.setLastSelectedVersion(versionId)
        launcher.launch(versionId) { state ->
            _launchState.postValue(state)
        }
    }

    fun isVersionInstalled(versionId: String): Boolean = installer.isVersionInstalled(versionId)
}
