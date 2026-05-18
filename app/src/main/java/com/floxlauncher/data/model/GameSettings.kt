package com.floxlauncher.data.model

data class GameSettings(
    val ramAllocationMb: Int = 2048,
    val javaPath: String = "",
    val gameDirectory: String = "",
    val keepLauncherOpen: Boolean = true,
    val closeOnLaunch: Boolean = false,
    val showSnapshots: Boolean = false,
    val renderer: Renderer = Renderer.HOLY_RENDER,
    val performanceMode: Boolean = false,
    val selectedVersion: String = "",
    val selectedModLoader: ModLoader = ModLoader.FABRIC
)

enum class Renderer(val displayName: String, val glArgs: List<String>) {
    HOLY_RENDER("Holy Render", listOf("-Dorg.lwjgl.opengl.libname=libholyrender.so")),
    OPENGL("OpenGL", emptyList()),
    ZINK("Zink", listOf("-Dorg.lwjgl.opengl.libname=libGL.so", "-Mjava.awt.headless=true"))
}
