package com.example.data.remote

import com.example.core.geo.GeoMath
import com.example.core.geo.NamedLocation
import com.example.core.geo.OsmPlaceSignal
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class NominatimResultDto(
    @Json(name = "display_name") val displayName: String = "",
    @Json(name = "lat") val lat: String = "0.0",
    @Json(name = "lon") val lon: String = "0.0",
    @Json(name = "category") val category: String = "",
    @Json(name = "type") val type: String = "",
    @Json(name = "place_rank") val placeRank: Int = 0,
    @Json(name = "importance") val importance: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class NominatimAddressDto(
    @Json(name = "city") val city: String? = null,
    @Json(name = "town") val town: String? = null,
    @Json(name = "village") val village: String? = null,
    @Json(name = "municipality") val municipality: String? = null,
    @Json(name = "state") val state: String? = null,
    @Json(name = "country") val country: String? = null,
    @Json(name = "country_code") val countryCode: String? = null
)

@JsonClass(generateAdapter = true)
data class NominatimReverseDto(
    @Json(name = "display_name") val displayName: String = "",
    @Json(name = "category") val category: String = "",
    @Json(name = "type") val type: String = "",
    @Json(name = "place_rank") val placeRank: Int = 0,
    @Json(name = "importance") val importance: Double = 0.0,
    @Json(name = "address") val address: NominatimAddressDto? = null
)

interface NominatimService {
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("format") format: String = "jsonv2",
        @Query("limit") limit: Int = 8,
        @Header("User-Agent") userAgent: String = "WORLDLOT-Android/1.0 (https://worldlot.app)"
    ): List<NominatimResultDto>

    @GET("reverse")
    suspend fun reverse(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("format") format: String = "jsonv2",
        @Query("zoom") zoom: Int = 14,
        @Query("addressdetails") addressDetails: Int = 1,
        @Header("User-Agent") userAgent: String = "WORLDLOT-Android/1.0 (https://worldlot.app)"
    ): NominatimReverseDto
}

class GeocodingClient {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val service: NominatimService = Retrofit.Builder()
        .baseUrl("https://nominatim.openstreetmap.org/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(NominatimService::class.java)

    suspend fun searchLocation(query: String): List<NamedLocation> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()

        val localMatches = GeoMath.fallbackLocations.filter {
            it.displayName.contains(trimmed, ignoreCase = true) ||
                it.country.contains(trimmed, ignoreCase = true)
        }

        return@withContext try {
            val remote = service.search(trimmed).mapNotNull { dto ->
                val lat = dto.lat.toDoubleOrNull() ?: return@mapNotNull null
                val lng = dto.lon.toDoubleOrNull() ?: return@mapNotNull null
                NamedLocation(
                    displayName = dto.displayName,
                    country = dto.displayName.substringAfterLast(",").trim(),
                    lat = lat,
                    lng = lng,
                    suggestedZoom = when (dto.type) {
                        "country", "administrative" -> 6.0
                        "city", "town" -> 12.0
                        else -> 13.5
                    },
                    placeSignal = OsmPlaceSignal(
                        displayName = dto.displayName,
                        shortName = dto.displayName.substringBefore(",").trim(),
                        category = dto.category,
                        type = dto.type,
                        placeRank = dto.placeRank,
                        importance = dto.importance
                    )
                )
            }
            if (remote.isNotEmpty()) remote else localMatches
        } catch (_: Exception) {
            localMatches
        }
    }

    suspend fun reverseGeocode(lat: Double, lng: Double): OsmPlaceSignal? = withContext(Dispatchers.IO) {
        return@withContext try {
            val dto = service.reverse(lat = lat, lon = lng)
            val addr = dto.address
            val locality = addr?.city ?: addr?.town ?: addr?.village ?: addr?.municipality ?: addr?.state
            val country = addr?.country
            val shortName = listOfNotNull(locality, country).joinToString(", ")
                .ifBlank { dto.displayName.split(",").take(2).joinToString(",").trim() }
            val lowerDisplay = dto.displayName.lowercase()
            val isCoastal = lowerDisplay.contains("coast") ||
                lowerDisplay.contains("mare") ||
                lowerDisplay.contains("beach") ||
                lowerDisplay.contains("bay")
            OsmPlaceSignal(
                displayName = dto.displayName,
                shortName = shortName,
                countryCode = addr?.countryCode.orEmpty(),
                category = dto.category,
                type = dto.type,
                placeRank = dto.placeRank,
                importance = dto.importance,
                isCoastal = isCoastal
            )
        } catch (_: Exception) {
            null
        }
    }
}
