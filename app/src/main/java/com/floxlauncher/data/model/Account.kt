package com.floxlauncher.data.model

data class Account(
    val uuid: String,
    val username: String,
    val type: AccountType,
    val accessToken: String = "",
    val refreshToken: String = "",
    val profileSkinUrl: String? = null,
    val isActive: Boolean = false,
    val accessTokenExpiry: Long = 0L
)

enum class AccountType(val displayName: String) {
    MICROSOFT("Microsoft"),
    LOCAL("Local"),
    OFFLINE("Offline")
}

/**
 * Microsoft OAuth token response
 */
data class MicrosoftTokenResponse(
    val access_token: String,
    val refresh_token: String,
    val expires_in: Int,
    val token_type: String
)

/**
 * Xbox Live auth response
 */
data class XboxLiveAuthResponse(
    val IssueInstant: String,
    val NotAfter: String,
    val Token: String,
    val DisplayClaims: XboxDisplayClaims
)

data class XboxDisplayClaims(
    val xui: List<XboxUserInfo>
)

data class XboxUserInfo(
    val uhs: String
)

/**
 * Minecraft profile from the Minecraft Services API
 */
data class MinecraftProfile(
    val id: String,
    val name: String,
    val skins: List<MinecraftSkin>? = null,
    val capes: List<MinecraftCape>? = null
)

data class MinecraftSkin(
    val id: String,
    val state: String,
    val url: String,
    val variant: String, // "CLASSIC" or "SLIM"
    val alias: String? = null
)

data class MinecraftCape(
    val id: String,
    val state: String,
    val url: String,
    val alias: String? = null
)
