package com.floxlauncher.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.floxlauncher.data.local.PrefsManager
import com.floxlauncher.data.model.MinecraftCape
import com.floxlauncher.data.model.MinecraftProfile
import com.floxlauncher.service.SkinManager
import com.floxlauncher.service.AccountManager
import kotlinx.coroutines.launch
import java.io.File

class SkinsViewModel(application: Application) : AndroidViewModel(application) {

    private val skinManager = SkinManager(application)
    private val accountManager = AccountManager(application)
    private val prefs = PrefsManager(application)

    private val _profile = MutableLiveData<MinecraftProfile?>()
    val profile: LiveData<MinecraftProfile?> = _profile

    private val _skinBitmap = MutableLiveData<Bitmap?>()
    val skinBitmap: LiveData<Bitmap?> = _skinBitmap

    private val _savedSkins = MutableLiveData<List<File>>()
    val savedSkins: LiveData<List<File>> = _savedSkins

    private val _capes = MutableLiveData<List<MinecraftCape>>()
    val capes: LiveData<List<MinecraftCape>> = _capes

    private val _capeEnabled = MutableLiveData(false)
    val capeEnabled: LiveData<Boolean> = _capeEnabled

    private val _uploadState = MutableLiveData<UploadState>()
    val uploadState: LiveData<UploadState> = _uploadState

    sealed class UploadState {
        object Idle : UploadState()
        object Uploading : UploadState()
        data class Success(val profile: MinecraftProfile) : UploadState()
        data class Error(val message: String) : UploadState()
    }

    fun load() {
        _savedSkins.value = skinManager.getSavedSkins()

        val account = accountManager.getActiveAccount() ?: return
        if (account.type != com.floxlauncher.data.model.AccountType.MICROSOFT) return

        viewModelScope.launch {
            try {
                val profile = skinManager.fetchProfile(account.accessToken)
                _profile.value = profile
                profile.skins?.firstOrNull()?.let { skin ->
                    _skinBitmap.value = skinManager.downloadSkinTexture(skin.url)
                }
                _capes.value = profile.capes ?: emptyList()
                _capeEnabled.value = profile.capes?.any { it.state == "ACTIVE" } == true
            } catch (e: Exception) {
                // Offline or token expired — show local data
            }
        }
    }

    fun uploadSkinFromFile(file: File) {
        val account = accountManager.getActiveAccount() ?: return
        if (account.type != com.floxlauncher.data.model.AccountType.MICROSOFT) {
            _uploadState.value = UploadState.Error("Skin upload requires a Microsoft account")
            return
        }

        viewModelScope.launch {
            _uploadState.value = UploadState.Uploading
            try {
                val profile = skinManager.uploadSkin(account.accessToken, file)
                _profile.value = profile
                _skinBitmap.value = skinManager.downloadSkinTexture(profile.skins?.first()?.url ?: "")
                _uploadState.value = UploadState.Success(profile)
            } catch (e: Exception) {
                _uploadState.value = UploadState.Error(e.message ?: "Upload failed")
            }
        }
    }

    fun uploadSkinFromUrl(url: String) {
        val account = accountManager.getActiveAccount() ?: return
        if (account.type != com.floxlauncher.data.model.AccountType.MICROSOFT) {
            _uploadState.value = UploadState.Error("Skin upload requires a Microsoft account")
            return
        }

        viewModelScope.launch {
            _uploadState.value = UploadState.Uploading
            try {
                val profile = skinManager.uploadSkinFromUrl(account.accessToken, url)
                _profile.value = profile
                _skinBitmap.value = skinManager.downloadSkinTexture(profile.skins?.first()?.url ?: "")
                _uploadState.value = UploadState.Success(profile)
            } catch (e: Exception) {
                _uploadState.value = UploadState.Error(e.message ?: "Upload failed")
            }
        }
    }

    fun toggleCape(enabled: Boolean) {
        val account = accountManager.getActiveAccount() ?: return
        if (account.type != com.floxlauncher.data.model.AccountType.MICROSOFT) return

        viewModelScope.launch {
            try {
                if (enabled) {
                    val capes = _capes.value ?: return@launch
                    val firstCape = capes.firstOrNull() ?: return@launch
                    skinManager.equipCape(account.accessToken, firstCape.id)
                } else {
                    skinManager.removeCape(account.accessToken)
                }
                load()
            } catch (_: Exception) {}
        }
    }

    fun equipCape(capeId: String) {
        val account = accountManager.getActiveAccount() ?: return
        if (account.type != com.floxlauncher.data.model.AccountType.MICROSOFT) return

        viewModelScope.launch {
            try {
                skinManager.equipCape(account.accessToken, capeId)
                load()
            } catch (_: Exception) {}
        }
    }

    fun refreshSavedSkins() {
        _savedSkins.value = skinManager.getSavedSkins()
    }

    fun deleteSavedSkin(file: File) {
        skinManager.deleteSkin(file)
        refreshSavedSkins()
    }
}
