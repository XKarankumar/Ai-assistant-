package com.example.data.remote

import com.example.BuildConfig
import com.example.domain.model.BackendHealthStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class HealthResponseDto(
    val status: String = "",
    val postgresConnected: Boolean = false,
    val videoProviderName: String = "",
    val videoProviderConfigured: Boolean = false,
    val supports4k: Boolean = false,
    val instagramApiConfigured: Boolean = false
)

@JsonClass(generateAdapter = true)
data class VideoRenderRequestDto(
    val jobId: String,
    val prompt: String,
    val hindiScript: String,
    val scenesSummary: String,
    val audioCue: String,
    val aspectRatio: String = "9:16",
    val durationSec: Long = 15L,
    val resolution: String = "1080p"
)

@JsonClass(generateAdapter = true)
data class VideoRenderResponseDto(
    val jobId: String = "",
    val status: String = "",
    val videoUrl: String = "",
    val errorMessage: String = ""
)

@JsonClass(generateAdapter = true)
data class InstagramStatusDto(
    val connected: Boolean = false,
    val handle: String = "",
    val followersCount: Long? = null,
    val reach30d: Long? = null,
    val engagementRate: Double? = null,
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class InstagramPublishRequestDto(
    val title: String,
    val caption: String,
    val hashtags: String,
    val videoUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class InstagramPublishResponseDto(
    val published: Boolean = false,
    val mediaId: String = "",
    val message: String = ""
)

interface AITrendPilotBackendApi {
    @GET("health")
    suspend fun getHealth(): HealthResponseDto

    @POST("api/v1/video/render")
    suspend fun dispatchVideoRender(
        @Header("Authorization") bearerToken: String,
        @Body body: VideoRenderRequestDto
    ): VideoRenderResponseDto

    @GET("api/v1/video/jobs/{jobId}")
    suspend fun getVideoJobStatus(
        @Header("Authorization") bearerToken: String,
        @Path("jobId") jobId: String
    ): VideoRenderResponseDto

    @GET("api/v1/instagram/status")
    suspend fun getInstagramStatus(
        @Header("Authorization") bearerToken: String
    ): InstagramStatusDto

    @POST("api/v1/instagram/publish")
    suspend fun publishInstagram(
        @Header("Authorization") bearerToken: String,
        @Body body: InstagramPublishRequestDto
    ): InstagramPublishResponseDto
}

sealed interface BackendResult<out T> {
    data class Available<T>(val data: T) : BackendResult<T>
    data class Unavailable(val reason: String) : BackendResult<Nothing>
}

class RemoteBackendManager {

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
            else HttpLoggingInterceptor.Level.NONE
            redactHeader("Authorization")
        }
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    private fun normalizeHttpsUrl(rawUrl: String): String? {
        val candidate = rawUrl.trim()
        if (candidate.isEmpty()) return null
        if (!candidate.startsWith("https://")) return null
        return if (candidate.endsWith("/")) candidate else "$candidate/"
    }

    private fun buildApi(baseUrl: String): AITrendPilotBackendApi {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(AITrendPilotBackendApi::class.java)
    }

    private suspend fun getFirebaseBearerToken(): String {
        val tokenResult = Firebase.auth.currentUser?.getIdToken(false)?.await()
            ?: throw IllegalStateException("Authenticated Firebase session required.")
        return "Bearer ${tokenResult.token}"
    }

    suspend fun checkHealth(configuredUrl: String): BackendHealthStatus = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpsUrl(configuredUrl)
            ?: return@withContext BackendHealthStatus(
                configured = false,
                reachable = false,
                message = if (configuredUrl.isNotBlank() && !configuredUrl.trim().startsWith("https://")) {
                    "Rejected non-HTTPS URL. Secure HTTPS (https://) is mandatory."
                } else {
                    "External HTTPS render & Meta Graph API backend not configured. Firebase AI Logic & Cloud Firestore remain active."
                }
            )
        try {
            val health = buildApi(normalized).getHealth()
            BackendHealthStatus(
                configured = true,
                reachable = true,
                postgresConnected = health.postgresConnected,
                videoProviderName = health.videoProviderName,
                videoProviderConfigured = health.videoProviderConfigured,
                supports4k = health.supports4k,
                instagramApiConfigured = health.instagramApiConfigured,
                message = "Connected to HTTPS backend (${health.status})"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BackendHealthStatus(
                configured = true,
                reachable = false,
                message = "Backend unreachable: ${e.localizedMessage ?: "Network error"}"
            )
        }
    }

    suspend fun dispatchVideoRender(
        configuredUrl: String,
        request: VideoRenderRequestDto
    ): BackendResult<VideoRenderResponseDto> = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpsUrl(configuredUrl)
            ?: return@withContext BackendResult.Unavailable(
                "External Video Render HTTPS Backend not configured. Set your HTTPS backend URL in Security Settings (see README/backend) to render MP4 reels with Hindi TTS & audio mix."
            )
        try {
            val token = getFirebaseBearerToken()
            val resp = buildApi(normalized).dispatchVideoRender(token, request)
            BackendResult.Available(resp)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BackendResult.Unavailable("Video render dispatch failed: ${e.localizedMessage ?: "Server error"}")
        }
    }

    suspend fun refreshVideoJobStatus(
        configuredUrl: String,
        jobId: String
    ): BackendResult<VideoRenderResponseDto> = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpsUrl(configuredUrl)
            ?: return@withContext BackendResult.Unavailable("HTTPS Backend URL not configured.")
        try {
            val token = getFirebaseBearerToken()
            BackendResult.Available(buildApi(normalized).getVideoJobStatus(token, jobId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BackendResult.Unavailable("Failed to fetch render status: ${e.localizedMessage ?: "Error"}")
        }
    }

    suspend fun fetchInstagramStatus(configuredUrl: String): BackendResult<InstagramStatusDto> =
        withContext(Dispatchers.IO) {
            val normalized = normalizeHttpsUrl(configuredUrl)
                ?: return@withContext BackendResult.Unavailable(
                    "Official Instagram Graph API requires your HTTPS OAuth Backend. Configure your backend URL in Security Settings."
                )
            try {
                val token = getFirebaseBearerToken()
                BackendResult.Available(buildApi(normalized).getInstagramStatus(token))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                BackendResult.Unavailable("Instagram Graph API unavailable: ${e.localizedMessage ?: "Error"}")
            }
        }

    suspend fun publishInstagramPost(
        configuredUrl: String,
        request: InstagramPublishRequestDto
    ): BackendResult<InstagramPublishResponseDto> = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpsUrl(configuredUrl)
            ?: return@withContext BackendResult.Unavailable(
                "Official Instagram Graph API publishing requires an HTTPS backend with Meta OAuth."
            )
        try {
            val token = getFirebaseBearerToken()
            BackendResult.Available(buildApi(normalized).publishInstagram(token, request))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BackendResult.Unavailable("Publishing failed: ${e.localizedMessage ?: "Error"}")
        }
    }
}
