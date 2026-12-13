package com.example.data.social

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.browser.customtabs.CustomTabsIntent
import com.example.BuildConfig
import com.example.data.model.SocialAccount
import com.example.data.model.SocialPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

private const val TAG = "SocialPlatformClient"

data class PlatformPublishOutcome(
    val platform: String,
    val success: Boolean,
    val message: String,
    val publishedId: String = ""
)

class SocialPlatformClient(private val context: Context) {

    private val tokenStore = SocialTokenStore(context)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun redirectUriFor(platform: SocialPlatform): String =
        "${context.packageName}://oauth2redirect/${platform.wire}"

    fun clientIdFor(platform: SocialPlatform): String = when (platform) {
        SocialPlatform.YOUTUBE -> BuildConfig.YOUTUBE_OAUTH_CLIENT_ID
        SocialPlatform.INSTAGRAM -> BuildConfig.INSTAGRAM_APP_ID
        SocialPlatform.TIKTOK -> BuildConfig.TIKTOK_CLIENT_KEY
    }

    fun isPlatformConfigured(platform: SocialPlatform): Boolean {
        val cid = clientIdFor(platform)
        return cid.isNotBlank() && !cid.startsWith("YOUR_")
    }

    fun launchOAuthConnect(platform: SocialPlatform): Result<Unit> {
        val clientId = clientIdFor(platform)
        if (!isPlatformConfigured(platform)) {
            val envKey = when (platform) {
                SocialPlatform.YOUTUBE -> "YOUTUBE_OAUTH_CLIENT_ID"
                SocialPlatform.INSTAGRAM -> "INSTAGRAM_APP_ID"
                SocialPlatform.TIKTOK -> "TIKTOK_CLIENT_KEY"
            }
            return Result.failure(
                IllegalStateException(
                    "Set $envKey in the AI Studio Secrets panel and register redirect URI ${redirectUriFor(platform)} in your ${platform.displayName} Developer App."
                )
            )
        }

        val state = generateRandomUrlSafe(24)
        val codeVerifier = generateRandomUrlSafe(48)
        val codeChallenge = sha256Base64Url(codeVerifier)
        tokenStore.savePendingPkce(state, platform.wire, codeVerifier)

        val redirectUri = redirectUriFor(platform)
        val authUri = when (platform) {
            SocialPlatform.YOUTUBE -> Uri.parse("https://accounts.google.com/o/oauth2/v2/auth")
                .buildUpon()
                .appendQueryParameter("client_id", clientId)
                .appendQueryParameter("redirect_uri", redirectUri)
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("scope", "https://www.googleapis.com/auth/youtube.upload https://www.googleapis.com/auth/youtube.readonly")
                .appendQueryParameter("access_type", "offline")
                .appendQueryParameter("prompt", "consent")
                .appendQueryParameter("code_challenge", codeChallenge)
                .appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("state", state)
                .build()

            SocialPlatform.INSTAGRAM -> Uri.parse("https://www.instagram.com/oauth/authorize")
                .buildUpon()
                .appendQueryParameter("enable_fb_login", "0")
                .appendQueryParameter("force_authentication", "1")
                .appendQueryParameter("client_id", clientId)
                .appendQueryParameter("redirect_uri", redirectUri)
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("scope", "instagram_business_basic,instagram_business_content_publish")
                .appendQueryParameter("state", state)
                .build()

            SocialPlatform.TIKTOK -> Uri.parse("https://www.tiktok.com/v2/auth/authorize/")
                .buildUpon()
                .appendQueryParameter("client_key", clientId)
                .appendQueryParameter("redirect_uri", redirectUri)
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("scope", "user.info.basic,video.publish")
                .appendQueryParameter("code_challenge", codeChallenge)
                .appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("state", state)
                .build()
        }

        return try {
            val customTabsIntent = CustomTabsIntent.Builder().setShowTitle(true).build()
            customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            customTabsIntent.launchUrl(context, authUri)
            Result.success(Unit)
        } catch (e: Exception) {
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, authUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(browserIntent)
                Result.success(Unit)
            } catch (ex: Exception) {
                Result.failure(ex)
            }
        }
    }

    suspend fun handleOAuthRedirect(userId: String, redirectUri: Uri): Result<SocialAccount> =
        withContext(Dispatchers.IO) {
            try {
                val error = redirectUri.getQueryParameter("error")
                if (!error.isNullOrBlank()) {
                    val desc = redirectUri.getQueryParameter("error_description") ?: error
                    return@withContext Result.failure(IllegalStateException("Authorization declined: $desc"))
                }
                val code = redirectUri.getQueryParameter("code")
                    ?: return@withContext Result.failure(IllegalStateException("Missing authorization code in OAuth callback."))
                val state = redirectUri.getQueryParameter("state")
                    ?: return@withContext Result.failure(IllegalStateException("Missing OAuth state parameter."))

                val (platformWire, codeVerifier) = tokenStore.consumePendingPkce(state)
                    ?: return@withContext Result.failure(IllegalStateException("OAuth session expired or invalid state."))
                val platform = SocialPlatform.fromWire(platformWire)
                val clientId = clientIdFor(platform)
                val callbackUri = redirectUriFor(platform)

                val tokens = when (platform) {
                    SocialPlatform.YOUTUBE -> exchangeYouTubeToken(clientId, code, codeVerifier, callbackUri)
                    SocialPlatform.INSTAGRAM -> exchangeInstagramToken(clientId, code, callbackUri)
                    SocialPlatform.TIKTOK -> exchangeTikTokToken(clientId, code, codeVerifier, callbackUri)
                }

                tokenStore.saveTokens(userId, platform.wire, tokens)

                val account = SocialAccount(
                    id = platform.wire,
                    userId = userId,
                    platform = platform.wire,
                    handle = tokens.handle.ifBlank { "@${platform.wire}_creator" },
                    displayName = tokens.displayName.ifBlank { platform.displayName },
                    externalAccountId = tokens.externalAccountId,
                    connected = true,
                    scopes = when (platform) {
                        SocialPlatform.YOUTUBE -> "youtube.upload youtube.readonly"
                        SocialPlatform.INSTAGRAM -> "instagram_business_basic instagram_business_content_publish"
                        SocialPlatform.TIKTOK -> "user.info.basic video.publish"
                    }
                )
                Result.success(account)
            } catch (e: Exception) {
                Log.e(TAG, "OAuth redirect handling failed", e)
                Result.failure(e)
            }
        }

    fun disconnectPlatform(userId: String, platform: SocialPlatform) {
        tokenStore.removeTokens(userId, platform.wire)
    }

    suspend fun publishVideoToPlatform(
        userId: String,
        platform: SocialPlatform,
        videoFile: File,
        title: String,
        caption: String,
        hashtags: String,
        visibility: String
    ): PlatformPublishOutcome = withContext(Dispatchers.IO) {
        if (!videoFile.exists() || videoFile.length() == 0L) {
            return@withContext PlatformPublishOutcome(
                platform = platform.wire,
                success = false,
                message = "Local video file missing: ${videoFile.name}"
            )
        }

        val tokens = tokenStore.getTokens(userId, platform.wire)
            ?: return@withContext PlatformPublishOutcome(
                platform = platform.wire,
                success = false,
                message = "${platform.displayName} account is not connected on this device."
            )

        val fullCaption = buildString {
            append(caption.trim())
            if (hashtags.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append(hashtags.trim())
            }
        }

        return@withContext try {
            when (platform) {
                SocialPlatform.YOUTUBE -> uploadToYouTube(tokens.accessToken, videoFile, title, fullCaption, visibility)
                SocialPlatform.TIKTOK -> uploadToTikTok(tokens.accessToken, videoFile, fullCaption, visibility)
                SocialPlatform.INSTAGRAM -> uploadToInstagramReels(tokens.accessToken, tokens.externalAccountId, videoFile, fullCaption)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Publish failed for ${platform.wire}", e)
            PlatformPublishOutcome(
                platform = platform.wire,
                success = false,
                message = e.localizedMessage ?: "Upload failed on ${platform.displayName}"
            )
        }
    }

    // --- OAUTH TOKEN EXCHANGES & PROFILE FETCH ---

    private fun exchangeYouTubeToken(clientId: String, code: String, verifier: String, redirectUri: String): OAuthTokens {
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("code", code)
            .add("code_verifier", verifier)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", redirectUri)
            .build()
        val req = Request.Builder().url("https://oauth2.googleapis.com/token").post(body).build()
        val resJson = executeJson(req)
        val accessToken = resJson.getString("access_token")
        val refreshToken = resJson.optString("refresh_token", "")
        val expiresIn = resJson.optLong("expires_in", 3600L)

        // Fetch channel handle & title
        val chReq = Request.Builder()
            .url("https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true")
            .addHeader("Authorization", "Bearer $accessToken")
            .build()
        val chJson = executeJson(chReq)
        val item = chJson.optJSONArray("items")?.optJSONObject(0)
        val snippet = item?.optJSONObject("snippet")
        val channelId = item?.optString("id", "").orEmpty()
        val channelTitle = snippet?.optString("title", "YouTube Channel").orEmpty()
        val customUrl = snippet?.optString("customUrl", "").orEmpty()

        return OAuthTokens(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochMs = System.currentTimeMillis() + expiresIn * 1000L,
            externalAccountId = channelId,
            handle = customUrl.ifBlank { "@${channelTitle.replace(" ", "")}" },
            displayName = channelTitle
        )
    }

    private fun exchangeInstagramToken(clientId: String, code: String, redirectUri: String): OAuthTokens {
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", redirectUri)
            .add("code", code)
            .build()
        val req = Request.Builder().url("https://api.instagram.com/oauth/access_token").post(body).build()
        val resJson = executeJson(req)
        val accessToken = resJson.getString("access_token")
        val igUserId = resJson.optString("user_id", "")

        val meReq = Request.Builder()
            .url("https://graph.instagram.com/me?fields=id,username,name&access_token=$accessToken")
            .build()
        val meJson = executeJson(meReq)
        val username = meJson.optString("username", "creator")
        return OAuthTokens(
            accessToken = accessToken,
            expiresAtEpochMs = System.currentTimeMillis() + 3600_000L,
            externalAccountId = meJson.optString("id", igUserId),
            handle = "@$username",
            displayName = meJson.optString("name", username)
        )
    }

    private fun exchangeTikTokToken(clientKey: String, code: String, verifier: String, redirectUri: String): OAuthTokens {
        val body = FormBody.Builder()
            .add("client_key", clientKey)
            .add("code", code)
            .add("code_verifier", verifier)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", redirectUri)
            .build()
        val req = Request.Builder().url("https://open.tiktokapis.com/v2/oauth/token/").post(body).build()
        val resJson = executeJson(req)
        val accessToken = resJson.getString("access_token")
        val refreshToken = resJson.optString("refresh_token", "")
        val openId = resJson.optString("open_id", "")
        val expiresIn = resJson.optLong("expires_in", 86400L)

        val userReq = Request.Builder()
            .url("https://open.tiktokapis.com/v2/user/info/?fields=open_id,display_name,username")
            .addHeader("Authorization", "Bearer $accessToken")
            .build()
        val userJson = executeJson(userReq).optJSONObject("data")?.optJSONObject("user")
        val username = userJson?.optString("username", "").orEmpty()
        val displayName = userJson?.optString("display_name", "TikTok Creator").orEmpty()

        return OAuthTokens(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochMs = System.currentTimeMillis() + expiresIn * 1000L,
            externalAccountId = openId,
            handle = if (username.isNotBlank()) "@$username" else displayName,
            displayName = displayName
        )
    }

    // --- DIRECT VIDEO UPLOAD IMPLEMENTATIONS ---

    private fun uploadToYouTube(
        accessToken: String,
        videoFile: File,
        title: String,
        description: String,
        visibility: String
    ): PlatformPublishOutcome {
        val metadata = JSONObject().apply {
            put("snippet", JSONObject().apply {
                put("title", title.ifBlank { "AI Studio Video" }.take(100))
                put("description", description.take(4500))
                put("categoryId", "22")
                put("tags", JSONArray(listOf("AIStudio", "Shorts")))
            })
            put("status", JSONObject().apply {
                put("privacyStatus", visibility.lowercase())
                put("selfDeclaredMadeForKids", false)
            })
        }

        val initReq = Request.Builder()
            .url("https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status")
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("X-Upload-Content-Length", videoFile.length().toString())
            .addHeader("X-Upload-Content-Type", "video/mp4")
            .post(metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val uploadUrl = httpClient.newCall(initReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("YouTube upload init HTTP ${resp.code}: ${resp.body?.string().orEmpty()}")
            }
            resp.header("Location")
                ?: throw IllegalStateException("YouTube did not return resumable upload Location header.")
        }

        val uploadReq = Request.Builder()
            .url(uploadUrl)
            .addHeader("Authorization", "Bearer $accessToken")
            .put(videoFile.asRequestBody("video/mp4".toMediaType()))
            .build()

        val uploadedJson = executeJson(uploadReq)
        val videoId = uploadedJson.optString("id", "")
        return PlatformPublishOutcome(
            platform = SocialPlatform.YOUTUBE.wire,
            success = true,
            message = "Published to YouTube (ID: $videoId)",
            publishedId = videoId
        )
    }

    private fun uploadToTikTok(
        accessToken: String,
        videoFile: File,
        caption: String,
        visibility: String
    ): PlatformPublishOutcome {
        val fileSize = videoFile.length()
        val privacyLevel = when (visibility.lowercase()) {
            "private" -> "SELF_ONLY"
            "unlisted" -> "MUTUAL_FOLLOW_FRIENDS"
            else -> "PUBLIC_TO_EVERYONE"
        }
        val initPayload = JSONObject().apply {
            put("post_info", JSONObject().apply {
                put("title", caption.take(2200))
                put("privacy_level", privacyLevel)
                put("disable_duet", false)
                put("disable_comment", false)
                put("disable_stitch", false)
            })
            put("source_info", JSONObject().apply {
                put("source", "FILE_UPLOAD")
                put("video_size", fileSize)
                put("chunk_size", fileSize)
                put("total_chunk_count", 1)
            })
        }

        val initReq = Request.Builder()
            .url("https://open.tiktokapis.com/v2/post/publish/video/init/")
            .addHeader("Authorization", "Bearer $accessToken")
            .post(initPayload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val initJson = executeJson(initReq)
        val dataObj = initJson.getJSONObject("data")
        val publishId = dataObj.optString("publish_id", "")
        val uploadUrl = dataObj.getString("upload_url")

        val putReq = Request.Builder()
            .url(uploadUrl)
            .addHeader("Content-Range", "bytes 0-${fileSize - 1}/$fileSize")
            .addHeader("Content-Type", "video/mp4")
            .put(videoFile.asRequestBody("video/mp4".toMediaType()))
            .build()

        httpClient.newCall(putReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("TikTok upload HTTP ${resp.code}: ${resp.body?.string().orEmpty()}")
            }
        }

        return PlatformPublishOutcome(
            platform = SocialPlatform.TIKTOK.wire,
            success = true,
            message = "Submitted to TikTok (ID: $publishId)",
            publishedId = publishId
        )
    }

    private fun uploadToInstagramReels(
        accessToken: String,
        igUserId: String,
        videoFile: File,
        caption: String
    ): PlatformPublishOutcome {
        val targetId = igUserId.ifBlank { "me" }
        // Step 1: Create Reels Resumable upload container
        val createBody = FormBody.Builder()
            .add("media_type", "REELS")
            .add("upload_type", "resumable")
            .add("caption", caption.take(2200))
            .add("access_token", accessToken)
            .build()
        val createReq = Request.Builder()
            .url("https://graph.instagram.com/v21.0/$targetId/media")
            .post(createBody)
            .build()
        val createJson = executeJson(createReq)
        val containerId = createJson.getString("id")
        val ruploadUri = createJson.optString("uri", "https://rupload.facebook.com/ig-api-upload/v21.0/$containerId")

        // Step 2: Upload MP4 bytes via Meta Resumable Upload API
        val uploadReq = Request.Builder()
            .url(ruploadUri)
            .addHeader("Authorization", "OAuth $accessToken")
            .addHeader("offset", "0")
            .addHeader("file_size", videoFile.length().toString())
            .post(videoFile.asRequestBody("application/octet-stream".toMediaType()))
            .build()
        httpClient.newCall(uploadReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Instagram Reels upload HTTP ${resp.code}: ${resp.body?.string().orEmpty()}")
            }
        }

        // Step 3: Publish container
        val publishBody = FormBody.Builder()
            .add("creation_id", containerId)
            .add("access_token", accessToken)
            .build()
        val publishReq = Request.Builder()
            .url("https://graph.instagram.com/v21.0/$targetId/media_publish")
            .post(publishBody)
            .build()
        val pubJson = executeJson(publishReq)
        val mediaId = pubJson.optString("id", containerId)

        return PlatformPublishOutcome(
            platform = SocialPlatform.INSTAGRAM.wire,
            success = true,
            message = "Published to Instagram Reels (ID: $mediaId)",
            publishedId = mediaId
        )
    }

    private fun executeJson(request: Request): JSONObject {
        httpClient.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("API HTTP ${resp.code}: ${raw.take(240)}")
            }
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    private fun generateRandomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
