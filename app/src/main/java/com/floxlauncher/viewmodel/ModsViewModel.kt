package com.floxlauncher.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.floxlauncher.data.local.PrefsManager
import com.floxlauncher.data.model.*
import com.floxlauncher.data.network.ModApiService
import com.floxlauncher.service.ModManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ModsViewModel(application: Application) : AndroidViewModel(application) {

    private val modManager = ModManager(application)
    private val prefs = PrefsManager(application)
    private val modApi = ModApiService()

    private val _searchResults = MutableLiveData<List<ModSearchResult>>()
    val searchResults: LiveData<List<ModSearchResult>> = _searchResults

    private val _installedMods = MutableLiveData<List<InstalledMod>>()
    val installedMods: LiveData<List<InstalledMod>> = _installedMods

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _installProgress = MutableLiveData<Pair<String, Float>?>()
    val installProgress: LiveData<Pair<String, Float>?> = _installProgress

    private val _selectedSource = MutableLiveData(ModSource.CURSEFORGE)
    val selectedSource: LiveData<ModSource> = _selectedSource

    private var currentGameVersion = "1.21.1"
    private var currentModLoader = ModLoader.FABRIC
    private var searchJob: Job? = null

    /**
     * Unified search result for display.
     */
    data class ModSearchResult(
        val name: String,
        val description: String,
        val downloads: Long,
        val iconUrl: String?,
        val author: String?,
        val sourceId: String, // CurseForge ID or Modrinth project ID
        val source: ModSource
    )

    fun load() {
        _installedMods.value = modManager.getInstalledMods()
    }

    fun setSource(source: ModSource) {
        _selectedSource.value = source
    }

    fun setFilters(gameVersion: String, modLoader: ModLoader) {
        currentGameVersion = gameVersion
        currentModLoader = modLoader
    }

    fun search(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            return
        }

        searchJob = viewModelScope.launch {
            _isLoading.value = true
            delay(300) // debounce

            try {
                when (_selectedSource.value) {
                    ModSource.CURSEFORGE -> {
                        val results = modManager.searchCurseForge(
                            query, currentGameVersion, currentModLoader
                        )
                        _searchResults.value = results.map { mod ->
                            ModSearchResult(
                                name = mod.name,
                                description = mod.summary,
                                downloads = mod.downloads,
                                iconUrl = mod.logo?.thumbnailUrl,
                                author = mod.authors?.firstOrNull()?.name,
                                sourceId = mod.id.toString(),
                                source = ModSource.CURSEFORGE
                            )
                        }
                    }
                    ModSource.MODRINTH -> {
                        val results = modManager.searchModrinth(
                            query, currentGameVersion, currentModLoader
                        )
                        _searchResults.value = results.map { hit ->
                            ModSearchResult(
                                name = hit.title,
                                description = hit.description,
                                downloads = hit.downloads,
                                iconUrl = hit.icon_url,
                                author = hit.author,
                                sourceId = hit.project_id,
                                source = ModSource.MODRINTH
                            )
                        }
                    }
                    else -> {}
                }
            } catch (e: Exception) {
                _searchResults.value = emptyList()
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun installMod(result: ModSearchResult) {
        viewModelScope.launch {
            _installProgress.value = Pair(result.name, 0f)

            val installResult = when (result.source) {
                ModSource.CURSEFORGE -> {
                    val curseForgeMod = com.floxlauncher.data.model.CurseForgeMod(
                        id = result.sourceId.toIntOrNull() ?: 0,
                        name = result.name,
                        slug = result.name.lowercase().replace(" ", "-"),
                        summary = result.description,
                        downloads = result.downloads,
                        logo = result.iconUrl?.let { CurseForgeAsset(it) }
                    )
                    modManager.installCurseForgeMod(
                        curseForgeMod, currentGameVersion, currentModLoader
                    ) { progress ->
                        _installProgress.postValue(Pair(result.name, progress))
                    }
                }
                ModSource.MODRINTH -> {
                    modManager.installModrinthMod(
                        result.sourceId, result.name, currentGameVersion, currentModLoader, result.iconUrl
                    ) { progress ->
                        _installProgress.postValue(Pair(result.name, progress))
                    }
                }
                else -> Result.failure(IllegalStateException("Unknown source"))
            }

            installResult.onSuccess {
                _installedMods.value = modManager.getInstalledMods()
            }

            _installProgress.value = null
        }
    }

    fun deleteMod(mod: InstalledMod) {
        modManager.deleteMod(mod)
        _installedMods.value = modManager.getInstalledMods()
    }

    fun toggleMod(mod: InstalledMod) {
        modManager.toggleMod(mod)
        _installedMods.value = modManager.getInstalledMods()
    }
}
