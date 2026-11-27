package com.example.data.remote

import com.example.core.economy.EconomyConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed interface BackendActionResult<out T> {
    data class Success<T>(val data: T) : BackendActionResult<T>
    data object FunctionsNotDeployed : BackendActionResult<Nothing>
    data class Failure(val code: String, val message: String) : BackendActionResult<Nothing>
}

class CloudFunctionsClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun purchaseParcel(
        baseUrl: String,
        northLat: Double,
        southLat: Double,
        eastLng: Double,
        westLng: Double,
        locationName: String,
        geoMultiplier: Double = 1.0
    ): BackendActionResult<String> {
        val body = JSONObject().apply {
            put("northLat", northLat)
            put("southLat", southLat)
            put("eastLng", eastLng)
            put("westLng", westLng)
            put("locationName", locationName)
            put("geoMultiplier", geoMultiplier)
        }
        return postAuthenticated(baseUrl, "purchaseParcel", body) { json ->
            json.optString("parcelId", "")
        }
    }

    suspend fun upgradeParcel(baseUrl: String, parcelId: String): BackendActionResult<Int> {
        val body = JSONObject().apply { put("parcelId", parcelId) }
        return postAuthenticated(baseUrl, "upgradeParcel", body) { json ->
            json.optInt("nextLevel", 1)
        }
    }

    suspend fun claimPassiveIncome(baseUrl: String): BackendActionResult<Double> {
        return postAuthenticated(baseUrl, "claimPassiveIncome", JSONObject()) { json ->
            json.optDouble("claimedW", 0.0)
        }
    }

    suspend fun createListing(
        baseUrl: String,
        parcelId: String,
        askingPriceW: Double
    ): BackendActionResult<String> {
        val body = JSONObject().apply {
            put("parcelId", parcelId)
            put("askingPriceW", askingPriceW)
        }
        return postAuthenticated(baseUrl, "createListing", body) { json ->
            json.optString("listingId", "")
        }
    }

    suspend fun cancelListing(baseUrl: String, listingId: String): BackendActionResult<Unit> {
        val body = JSONObject().apply { put("listingId", listingId) }
        return postAuthenticated(baseUrl, "cancelListing", body) { }
    }

    suspend fun submitOffer(
        baseUrl: String,
        listingId: String,
        offeredPriceW: Double
    ): BackendActionResult<String> {
        val body = JSONObject().apply {
            put("listingId", listingId)
            put("offeredPriceW", offeredPriceW)
        }
        return postAuthenticated(baseUrl, "submitOffer", body) { json ->
            json.optString("offerId", "")
        }
    }

    suspend fun respondToOffer(
        baseUrl: String,
        offerId: String,
        action: String,
        counterPriceW: Double? = null
    ): BackendActionResult<Unit> {
        val body = JSONObject().apply {
            put("offerId", offerId)
            put("action", action)
            if (counterPriceW != null) put("counterPriceW", counterPriceW)
        }
        return postAuthenticated(baseUrl, "respondToOffer", body) { }
    }

    private suspend fun <T> postAuthenticated(
        rawBaseUrl: String,
        functionName: String,
        payload: JSONObject,
        parser: (JSONObject) -> T
    ): BackendActionResult<T> = withContext(Dispatchers.IO) {
        val user = Firebase.auth.currentUser
            ?: return@withContext BackendActionResult.Failure("UNAUTHENTICATED", "User not signed in")

        val token = try {
            user.getIdToken(false).await()?.token
        } catch (e: Exception) {
            return@withContext BackendActionResult.Failure("TOKEN_ERROR", e.localizedMessage ?: "Auth token error")
        } ?: return@withContext BackendActionResult.Failure("TOKEN_ERROR", "Missing ID token")

        val base = rawBaseUrl.trimEnd('/').ifBlank { EconomyConfig.DEFAULT_CLOUD_FUNCTIONS_BASE_URL }
        val url = "$base/$functionName"

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return@withContext try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (response.code == 404) {
                    return@use BackendActionResult.FunctionsNotDeployed
                }
                val json = try {
                    if (rawBody.isNotBlank()) JSONObject(rawBody) else JSONObject()
                } catch (_: Exception) {
                    JSONObject()
                }
                if (response.isSuccessful) {
                    BackendActionResult.Success(parser(json))
                } else {
                    val code = json.optString("error", "HTTP_${response.code}")
                    BackendActionResult.Failure(code, code)
                }
            }
        } catch (e: Exception) {
            BackendActionResult.Failure("NETWORK_ERROR", e.localizedMessage ?: "Network error")
        }
    }
}
