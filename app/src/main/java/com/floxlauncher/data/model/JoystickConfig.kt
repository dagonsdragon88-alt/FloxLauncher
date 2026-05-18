package com.floxlauncher.data.model

data class JoystickConfig(
    val opacity: Float = 0.8f,
    val scale: Float = 1.0f,
    val forwardKey: Int = KEY_W,
    val backwardKey: Int = KEY_S,
    val leftKey: Int = KEY_A,
    val rightKey: Int = KEY_D
) {
    companion object {
        // Standard Android KeyEvent key codes for WASD
        const val KEY_W = 51  // KeyEvent.KEYCODE_W
        const val KEY_S = 47  // KeyEvent.KEYCODE_S
        const val KEY_A = 29  // KeyEvent.KEYCODE_A
        const val KEY_D = 32  // KeyEvent.KEYCODE_D

        fun default() = JoystickConfig()

        fun keyCodeToName(keyCode: Int): String = when (keyCode) {
            KEY_W -> "W"
            KEY_S -> "S"
            KEY_A -> "A"
            KEY_D -> "D"
            else -> "Key($keyCode)"
        }
    }
}

/**
 * Joystick position data emitted during touch events
 */
data class JoystickPosition(
    val x: Float, // -1.0 to 1.0
    val y: Float, // -1.0 to 1.0
    val angle: Float, // radians
    val magnitude: Float // 0.0 to 1.0
)
