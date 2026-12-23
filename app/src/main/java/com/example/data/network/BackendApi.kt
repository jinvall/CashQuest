package com.example.data.network

import com.example.core.security.UrlValidator
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class RemotePlatformDto(
    val id: String,
    val brand_name: String,
    val official_website: String,
    val canonical_domain: String,
    val ownership_info: String? = null,
    val operating_company: String? = null,
    val country_of_operation: String? = null,
    val game_categories: List<String> = emptyList(),
    val eligibility_class: String = "CLASS_E",
    val eligibility_reason: String = "",
    val verification_status: String = "UNVERIFIED",
    val min_cashout_usd: Double? = null,
    val published_processing_estimate: String? = null,
    val free_entry_methods_summary: String? = null,
    val mail_in_entry_available: String = "UNKNOWN",
    val kyc_required: String = "UNKNOWN",
    val terms_url: String? = null,
    val updated_at: Long = 0L
)

@JsonClass(generateAdapter = true)
data class RemoteEvidenceDto(
    val id: String,
    val platform_id: String,
    val title: String,
    val summary: String,
    val source_url: String,
    val evidence_classification: String,
    val evidence_category: String,
    val is_positive: Boolean? = null,
    val amount_usd: Double? = null,
    val collected_at: Long = 0L
)

@JsonClass(generateAdapter = true)
data class RemoteSyncResponse(
    val server_time: Long,
    val platforms: List<RemotePlatformDto> = emptyList(),
    val evidence: List<RemoteEvidenceDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RemoteDiscoveryTriggerRequest(
    val seed_urls: List<String> = emptyList(),
    val queries: List<String> = emptyList(),
    val max_pages: Int = 20
)

@JsonClass(generateAdapter = true)
data class RemoteHealthResponse(
    val status: String,
    val version: String,
    val database_connected: Boolean
)

interface CashQuestBackendApi {
    @GET("api/v1/health")
    suspend fun health(): RemoteHealthResponse

    @GET("api/v1/sync")
    suspend fun sync(@Query("since") sinceTimestamp: Long): RemoteSyncResponse

    @POST("api/v1/discovery/run")
    suspend fun triggerDiscovery(@Body request: RemoteDiscoveryTriggerRequest): Map<String, Any>
}

object BackendClientFactory {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun createOkHttp(connectTimeoutSec: Long = 15, readTimeoutSec: Long = 20): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "CashQuestRadar/1.0 (+https://example.invalid/research-bot; respects robots.txt)")
                    .build()
                chain.proceed(req)
            }
            .addInterceptor(logging)
            .build()
    }

    fun createApi(baseUrl: String): CashQuestBackendApi? {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isEmpty() || !UrlValidator.isSafeBackendUrl(clean)) return null
        val retrofitUrl = "$clean/"
        return runCatching {
            Retrofit.Builder()
                .baseUrl(retrofitUrl)
                .client(createOkHttp())
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(CashQuestBackendApi::class.java)
        }.getOrNull()
    }
}
