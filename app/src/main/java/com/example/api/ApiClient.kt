package com.example.api

import com.example.BuildConfig
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Configured HTTP & Retrofit client with base URL, default headers, timeouts, and error handling.
 */
class ApiClient(
    baseUrl: String = BuildConfig.API_BASE_URL.ifBlank { DEFAULT_BASE_URL }
) {
    private val normalizedBaseUrl = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

    private val headersInterceptor = Interceptor { chain ->
        val original = chain.request()
        val request = original.newBuilder()
            .header("Accept", "application/json")
            .header("Content-Type", "application/json; charset=UTF-8")
            .header("X-Client-App", "PulseCloud-Android")
            .method(original.method, original.body)
            .build()
        chain.proceed(request)
    }

    private val statusLoggingInterceptor = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)
        if (!response.isSuccessful && response.code !in listOf(200, 201, 204)) {
            android.util.Log.w(TAG, "HTTP ${response.code} for ${request.method} ${request.url}")
        }
        response
    }

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) {
            HttpLoggingInterceptor.Level.BASIC
        } else {
            HttpLoggingInterceptor.Level.NONE
        }
    }

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .addInterceptor(headersInterceptor)
        .addInterceptor(statusLoggingInterceptor)
        .addInterceptor(loggingInterceptor)
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(normalizedBaseUrl)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    val service: JsonPlaceholderService = retrofit.create(JsonPlaceholderService::class.java)

    val activeBaseUrl: String get() = normalizedBaseUrl

    /**
     * Executes a Retrofit call safely, mapping HTTP 200/201/204, 400/401/404/500, timeouts,
     * and network errors into a Kotlin Result<T>.
     */
    suspend fun <T> safeCall(call: suspend () -> Response<T>): Result<T> = try {
        val response = call()
        when (val code = response.code()) {
            200, 201, 204 -> {
                val body = response.body()
                if (body != null) {
                    Result.success(body)
                } else {
                    @Suppress("UNCHECKED_CAST")
                    if (code == 204 || response.raw().body?.contentLength() == 0L) {
                        Result.success(Unit as T)
                    } else {
                        Result.failure(ApiException.ParseError())
                    }
                }
            }
            400 -> Result.failure(ApiException.BadRequest())
            401 -> Result.failure(ApiException.Unauthorized())
            404 -> Result.failure(ApiException.NotFound())
            in 500..599 -> Result.failure(ApiException.ServerError(code))
            else -> Result.failure(ApiException.HttpUnexpected(code))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: SocketTimeoutException) {
        Result.failure(ApiException.Timeout(e))
    } catch (e: UnknownHostException) {
        Result.failure(ApiException.NetworkUnavailable(e))
    } catch (e: JsonDataException) {
        Result.failure(ApiException.ParseError(e))
    } catch (e: IOException) {
        Result.failure(ApiException.NetworkUnavailable(e))
    } catch (e: Exception) {
        Result.failure(ApiException.HttpUnexpected(-1, e.localizedMessage ?: "Unexpected error"))
    }

    companion object {
        private const val TAG = "ApiClient"
        const val DEFAULT_BASE_URL = "https://jsonplaceholder.typicode.com/"
        const val TIMEOUT_SECONDS = 15L
    }
}
