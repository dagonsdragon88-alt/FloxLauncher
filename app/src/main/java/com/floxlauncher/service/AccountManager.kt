package com.floxlauncher.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.floxlauncher.data.local.PrefsManager
import com.floxlauncher.data.model.*
import com.floxlauncher.data.network.MinecraftApiService
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID

/**
 * Handles Microsoft OAuth authentication flow and local/offline account management.
 */
class AccountManager(private val context: Context) {

    companion object {
        // These should be configured per-build; placeholders here
        const val MICROSOFT_CLIENT_ID = "YOUR_CLIENT_ID"
        const val MICROSOFT_REDIRECT_URI = "https://login.live.com/oauth20_desktop.srf"
        const val MICROSOFT_AUTH_URL = "https://login.live.com/oauth20_authorize.srf"
        const val XBL_AUTH_URL = "https://user.auth.xbox.com/user/authenticate"
        const val XSTS_AUTH_URL = "https://xsts.auth.xbox.com/xsts/authorize"
        const val MC_AUTH_URL = "https://api.minecraftservices.com/authentication/login_with_xbox"
        const val MC_PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile"
    }

    private val prefs = PrefsManager(context)
    private val api = MinecraftApiService()
    private val client = OkHttpClient()
    private val gson = Gson()

    /**
     * Build the Microsoft OAuth URL to open in a WebView or browser.
     */
    fun getMicrosoftAuthUrl(): String {
        return "$MICROSOFT_AUTH_URL" +
                "?client_id=$MICROSOFT_CLIENT_ID" +
                "&response_type=code" +
                "&redirect_uri=$MICROSOFT_REDIRECT_URI" +
                "&scope=XboxLive.signin%20offline_access"
    }

    /**
     * Complete Microsoft OAuth flow from the redirect code.
     */
    suspend fun completeMicrosoftAuth(authCode: String): Result<Account> = withContext(Dispatchers.IO) {
        try {
            // 1. Exchange code for Microsoft access token
            val msToken = exchangeCodeForToken(authCode)

            // 2. Authenticate with Xbox Live
            val xblToken = authenticateXboxLive(msToken.access_token)

            // 3. Get XSTS token
            val xstsToken = getXSTSToken(xblToken.Token)

            // 4. Authenticate with Minecraft
            val mcAuth = authenticateMinecraft(xstsToken.Token, xstsToken.DisplayClaims.xui[0].uhs)

            // 5. Fetch Minecraft profile
            val profile = fetchMinecraftProfile(mcAuth.access_token)

            val account = Account(
                uuid = profile.id,
                username = profile.name,
                type = AccountType.MICROSOFT,
                accessToken = mcAuth.access_token,
                refreshToken = msToken.refresh_token,
                profileSkinUrl = profile.skins?.firstOrNull()?.url,
                isActive = true,
                accessTokenExpiry = System.currentTimeMillis() + (mcAuth.expires_in * 1000L)
            )

            // Save account
            val accounts = prefs.getAccounts().toMutableList()
            accounts.removeAll { it.uuid == account.uuid }
            accounts.add(account)
            prefs.saveAccounts(accounts)
            prefs.setActiveAccount(account.uuid)

            Result.success(account)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Add a local/offline account.
     */
    fun addLocalAccount(username: String): Account {
        // Generate a deterministic UUID from username (like Minecraft does)
        val uuid = UUID.nameUUIDFromBytes("OfflinePlayer:$username".toByteArray()).toString()

        val account = Account(
            uuid = uuid,
            username = username,
            type = AccountType.LOCAL,
            isActive = true
        )

        val accounts = prefs.getAccounts().toMutableList()
        accounts.removeAll { it.uuid == account.uuid }
        accounts.add(account)
        prefs.saveAccounts(accounts)
        prefs.setActiveAccount(account.uuid)

        return account
    }

    /**
     * Switch the active account.
     */
    fun setActiveAccount(uuid: String) {
        prefs.setActiveAccount(uuid)
    }

    /**
     * Get the currently active account.
     */
    fun getActiveAccount(): Account? = prefs.getActiveAccount()

    /**
     * Get all saved accounts.
     */
    fun getAllAccounts(): List<Account> = prefs.getAccounts()

    /**
     * Remove an account.
     */
    fun removeAccount(uuid: String) {
        val accounts = prefs.getAccounts().toMutableList()
        accounts.removeAll { it.uuid == uuid }
        prefs.saveAccounts(accounts)
        if (prefs.getActiveAccountUuid() == uuid) {
            prefs.setActiveAccount(accounts.firstOrNull()?.uuid ?: "")
        }
    }

    /**
     * Refresh an expired Microsoft access token.
     */
    suspend fun refreshMicrosoftAccount(account: Account): Result<Account> = withContext(Dispatchers.IO) {
        try {
            val msToken = refreshToken(account.refreshToken)
            val xblToken = authenticateXboxLive(msToken.access_token)
            val xstsToken = getXSTSToken(xblToken.Token)
            val mcAuth = authenticateMinecraft(xstsToken.Token, xstsToken.DisplayClaims.xui[0].uhs)

            val updated = account.copy(
                accessToken = mcAuth.access_token,
                refreshToken = msToken.refresh_token,
                accessTokenExpiry = System.currentTimeMillis() + (mcAuth.expires_in * 1000L)
            )

            val accounts = prefs.getAccounts().toMutableList()
            val index = accounts.indexOfFirst { it.uuid == updated.uuid }
            if (index >= 0) accounts[index] = updated
            prefs.saveAccounts(accounts)

            Result.success(updated)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Get the auth token string for game launch.
     */
    suspend fun getAuthToken(account: Account): String {
        if (account.type == AccountType.LOCAL) return "0"
        if (account.accessTokenExpiry > System.currentTimeMillis()) return account.accessToken
        // Refresh if expired
        val refreshed = refreshMicrosoftAccount(account)
        return refreshed.getOrNull()?.accessToken ?: account.accessToken
    }

    // ── OAuth Flow Steps ──

    private fun exchangeCodeForToken(code: String): MicrosoftTokenResponse {
        val body = "client_id=$MICROSOFT_CLIENT_ID" +
                "&code=$code" +
                "&grant_type=authorization_code" +
                "&redirect_uri=$MICROSOFT_REDIRECT_URI"

        val request = Request.Builder()
            .url("https://login.live.com/oauth20_token.srf")
            .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string()
            ?: throw IllegalStateException("Empty token response")
        return gson.fromJson(responseBody, MicrosoftTokenResponse::class.java)
    }

    private fun refreshToken(refreshToken: String): MicrosoftTokenResponse {
        val body = "client_id=$MICROSOFT_CLIENT_ID" +
                "&refresh_token=$refreshToken" +
                "&grant_type=refresh_token" +
                "&redirect_uri=$MICROSOFT_REDIRECT_URI" +
                "&scope=XboxLive.signin%20offline_access"

        val request = Request.Builder()
            .url("https://login.live.com/oauth20_token.srf")
            .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string()
            ?: throw IllegalStateException("Empty refresh response")
        return gson.fromJson(responseBody, MicrosoftTokenResponse::class.java)
    }

    private fun authenticateXboxLive(msToken: String): XboxLiveAuthResponse {
        val jsonBody = gson.toJson(mapOf(
            "Properties" to mapOf(
                "AuthMethod" to "RPS",
                "SiteName" to "user.auth.xbox.com",
                "RpsTicket" to "d=$msToken"
            ),
            "RelyingParty" to "http://auth.xbox.com",
            "TokenType" to "JWT"
        ))

        val request = Request.Builder()
            .url(XBL_AUTH_URL)
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string()
            ?: throw IllegalStateException("Empty XBL response")
        return gson.fromJson(responseBody, XboxLiveAuthResponse::class.java)
    }

    private fun getXSTSToken(xblToken: String): XboxLiveAuthResponse {
        val jsonBody = gson.toJson(mapOf(
            "Properties" to mapOf(
                "SandboxId" to "RETAIL",
                "UserTokens" to listOf(xblToken)
            ),
            "RelyingParty" to "rp://api.minecraftservices.com/",
            "TokenType" to "JWT"
        ))

        val request = Request.Builder()
            .url(XSTS_AUTH_URL)
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string()
            ?: throw IllegalStateException("Empty XSTS response")
        return gson.fromJson(responseBody, XboxLiveAuthResponse::class.java)
    }

    private fun authenticateMinecraft(xstsToken: String, uhs: String): MinecraftAuthResponse {
        val jsonBody = gson.toJson(mapOf(
            "identityToken" to "XBL3.0 x=$uhs;$xstsToken"
        ))

        val request = Request.Builder()
            .url(MC_AUTH_URL)
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string()
            ?: throw IllegalStateException("Empty MC auth response")
        return gson.fromJson(responseBody, MinecraftAuthResponse::class.java)
    }

    private fun fetchMinecraftProfile(accessToken: String): MinecraftProfile {
        val request = Request.Builder()
            .url(MC_PROFILE_URL)
            .addHeader("Authorization", "Bearer $accessToken")
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string()
            ?: throw IllegalStateException("Empty MC profile response")
        return gson.fromJson(responseBody, MinecraftProfile::class.java)
    }
}

/**
 * Minecraft auth token response
 */
data class MinecraftAuthResponse(
    val username: String,
    val access_token: String,
    val token_type: String,
    val expires_in: Int
)
