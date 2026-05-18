package com.floxlauncher.viewmodel

import android.app.Application
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.floxlauncher.data.local.PrefsManager
import com.floxlauncher.data.model.JoystickConfig

class JoystickViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PrefsManager(application)

    private val _config = MutableLiveData<JoystickConfig>()
    val config: LiveData<JoystickConfig> = _config

    private val _savedEvent = MutableLiveData<Boolean>()
    val savedEvent: LiveData<Boolean> = _savedEvent

    // Which keybind row is currently awaiting a key press
    private val _awaitingKeyBind = MutableLiveData<String?>()
    val awaitingKeyBind: LiveData<String?> = _awaitingKeyBind

    fun load() {
        _config.value = prefs.getJoystickConfig()
    }

    fun updateOpacity(value: Float) {
        _config.value = _config.value?.copy(opacity = value)
    }

    fun updateScale(value: Float) {
        _config.value = _config.value?.copy(scale = value)
    }

    fun startKeyBind(direction: String) {
        _awaitingKeyBind.value = direction
    }

    fun onKeyPressed(keyCode: Int) {
        val direction = _awaitingKeyBind.value ?: return
        val current = _config.value ?: return

        _config.value = when (direction) {
            "forward" -> current.copy(forwardKey = keyCode)
            "backward" -> current.copy(backwardKey = keyCode)
            "left" -> current.copy(leftKey = keyCode)
            "right" -> current.copy(rightKey = keyCode)
            else -> current
        }
        _awaitingKeyBind.value = null
    }

    fun resetToDefaults() {
        _config.value = JoystickConfig.default()
    }

    fun save() {
        val config = _config.value ?: return
        prefs.saveJoystickConfig(config)
        _savedEvent.value = true
    }

    fun getKeyName(keyCode: Int): String = JoystickConfig.keyCodeToName(keyCode)
}
