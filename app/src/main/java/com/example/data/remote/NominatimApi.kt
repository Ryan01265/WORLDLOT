package com.example.data.remote

import com.example.BuildConfig
import com.example.core.geo.GeoMath
import com.example.core.geo.NamedLocation
import com.example.core.geo.OsmPlaceSignal
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    @Json(name = "address") val address: NominatimAddressDto? = null,
    @Json(name = "extratags") val extratags: Map<String, String>? = null
)

@JsonClass(generateAdapter = true)
data class GoogleLatLngDto(
    @Json(name = "lat") val lat: Double = 0.0,
    @Json(name = "lng") val lng: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class GoogleGeometryDto(
    @Json(name = "location") val location: GoogleLatLngDto? = null,
    @Json(name = "location_type") val locationType: String = ""
)

@JsonClass(generateAdapter = true)
data class GoogleAddressComponentDto(
    @Json(name = "long_name") val longName: String = "",
    @Json(name = "short_name") val shortName: String = "",
    @Json(name = "types") val types: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GoogleGeocodeResultDto(
    @Json(name = "formatted_address") val formattedAddress: String = "",
    @Json(name = "types") val types: List<String> = emptyList(),
    @Json(name = "geometry") val geometry: GoogleGeometryDto? = null,
    @Json(name = "address_components") val addressComponents: List<GoogleAddressComponentDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GoogleGeocodeResponseDto(
    @Json(name = "status") val status: String = "",
    @Json(name = "results") val results: List<GoogleGeocodeResultDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GooglePlaceNearbyDto(
    @Json(name = "name") val name: String = "",
    @Json(name = "types") val types: List<String> = emptyList(),
    @Json(name = "rating") val rating: Double? = null,
    @Json(name = "user_ratings_total") val userRatingsTotal: Int? = null
)

@JsonClass(generateAdapter = true)
data class GooglePlacesNearbyResponseDto(
    @Json(name = "status") val status: String = "",
    @Json(name = "results") val results: List<GooglePlaceNearbyDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GoogleElevationPointDto(
    @Json(name = "elevation") val elevation: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class GoogleElevationResponseDto(
    @Json(name = "status") val status: String = "",
    @Json(name = "results") val results: List<GoogleElevationPointDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OpenMeteoElevationResponseDto(
    @Json(name = "elevation") val elevation: List<Double> = emptyList()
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
        @Query("extratags") extratags: Int = 1,
        @Header("User-Agent") userAgent: String = "WORLDLOT-Android/1.0 (https://worldlot.app)"
    ): NominatimReverseDto
}

interface GoogleMapsService {
    @GET("geocode/json")
    suspend fun geocodeAddress(
        @Query("address") address: String,
        @Query("key") key: String
    ): GoogleGeocodeResponseDto

    @GET("geocode/json")
    suspend fun reverseGeocode(
        @Query("latlng") latLng: String,
        @Query("key") key: String
    ): GoogleGeocodeResponseDto

    @GET("place/nearbysearch/json")
    suspend fun nearbyPlaces(
        @Query("location") location: String,
        @Query("radius") radiusMeters: Int = 1200,
        @Query("key") key: String
    ): GooglePlacesNearbyResponseDto

    @GET("elevation/json")
    suspend fun elevation(
        @Query("locations") locations: String,
        @Query("key") key: String
    ): GoogleElevationResponseDto
}

interface OpenMeteoElevationService {
    @GET("elevation")
    suspend fun elevation(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double
    ): OpenMeteoElevationResponseDto
}

class GeocodingClient {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val nominatimService: NominatimService = Retrofit.Builder()
        .baseUrl("https://nominatim.openstreetmap.org/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(NominatimService::class.java)

    private val googleMapsService: GoogleMapsService = Retrofit.Builder()
        .baseUrl("https://maps.googleapis.com/maps/api/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GoogleMapsService::class.java)

    private val openMeteoService: OpenMeteoElevationService = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/v1/")
        .client(okHttp)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoElevationService::class.java)

    private val googleMapsApiKey: String
        get() = BuildConfig.GOOGLE_MAPS_API_KEY.trim().takeIf {
            it.isNotBlank() &&
                !it.startsWith("MY_") &&
                !it.contains("PLACEHOLDER", ignoreCase = true)
        }.orEmpty()

    suspend fun searchLocation(query: String): List<NamedLocation> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext emptyList()

        val localMatches = GeoMath.fallbackLocations.filter {
            it.displayName.contains(trimmed, ignoreCase = true) ||
                it.country.contains(trimmed, ignoreCase = true)
        }

        val apiKey = googleMapsApiKey
        if (apiKey.isNotEmpty()) {
            val googleResults = runCatching {
                val resp = googleMapsService.geocodeAddress(trimmed, apiKey)
                if (resp.status == "OK") {
                    resp.results.mapNotNull { item ->
                        val loc = item.geometry?.location ?: return@mapNotNull null
                        val parsed = parseGoogleGeocodeResult(item)
                        NamedLocation(
                            displayName = item.formattedAddress,
                            country = parsed.countryCode.uppercase().ifBlank {
                                item.formattedAddress.substringAfterLast(",").trim()
                            },
                            lat = loc.lat,
                            lng = loc.lng,
                            suggestedZoom = when {
                                "country" in item.types -> 6.0
                                "locality" in item.types || "administrative_area_level_1" in item.types -> 12.0
                                else -> 13.5
                            },
                            placeSignal = null // trigger full Places + Elevation lookup when tapped/selected
                        )
                    }
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())
            if (googleResults.isNotEmpty()) return@withContext googleResults
        }

        return@withContext try {
            val remote = nominatimService.search(trimmed).mapNotNull { dto ->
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
                        importance = dto.importance,
                        dataSource = "Geo Live"
                    )
                )
            }
            if (remote.isNotEmpty()) remote else localMatches
        } catch (_: Exception) {
            localMatches
        }
    }

    suspend fun reverseGeocode(lat: Double, lng: Double): OsmPlaceSignal? = withContext(Dispatchers.IO) {
        val apiKey = googleMapsApiKey
        if (apiKey.isNotEmpty()) {
            val googleSignal = fetchGoogleMapsSignal(lat, lng, apiKey)
            if (googleSignal != null) return@withContext googleSignal
        }
        return@withContext fetchFallbackGeoSignal(lat, lng)
    }

    private suspend fun fetchGoogleMapsSignal(
        lat: Double,
        lng: Double,
        apiKey: String
    ): OsmPlaceSignal? = coroutineScope {
        val latLngStr = "$lat,$lng"
        val geocodeDef = async { runCatching { googleMapsService.reverseGeocode(latLngStr, apiKey) }.getOrNull() }
        val placesDef = async { runCatching { googleMapsService.nearbyPlaces(latLngStr, 1200, apiKey) }.getOrNull() }
        val elevationDef = async { runCatching { googleMapsService.elevation(latLngStr, apiKey) }.getOrNull() }

        val geocodeResp = geocodeDef.await()
        val placesResp = placesDef.await()
        val elevResp = elevationDef.await()

        val firstGeo = geocodeResp?.takeIf { it.status == "OK" }?.results?.firstOrNull()
            ?: return@coroutineScope null
        val parsedBase = parseGoogleGeocodeResult(firstGeo)

        val places = placesResp?.takeIf { it.status == "OK" }?.results.orEmpty()
        val transitTypes = setOf("subway_station", "train_station", "transit_station", "light_rail_station", "bus_station", "airport", "ferry_terminal")
        val commercialTypes = setOf("shopping_mall", "department_store", "store", "supermarket", "bank", "finance", "restaurant", "cafe", "lodging", "real_estate_agency")
        val tourismTypes = setOf("tourist_attraction", "museum", "art_gallery", "park", "amusement_park", "aquarium", "zoo", "stadium", "landmark")

        val transitCount = places.count { p -> p.types.any { it in transitTypes } }
        val commercialCount = places.count { p -> p.types.any { it in commercialTypes } }
        val tourismCount = places.count { p -> p.types.any { it in tourismTypes } }
        val ratings = places.mapNotNull { it.rating }
        val avgRating = if (ratings.isNotEmpty()) ratings.average() else 0.0
        val totalRatings = places.sumOf { it.userRatingsTotal ?: 0 }

        val elevation = elevResp?.takeIf { it.status == "OK" }?.results?.firstOrNull()?.elevation
            ?: runCatching { openMeteoService.elevation(lat, lng).elevation.firstOrNull() }.getOrNull()

        parsedBase.copy(
            dataSource = "Google Maps",
            nearbyPoiCount = places.size,
            nearbyTotalRatings = totalRatings,
            nearbyAvgRating = avgRating,
            transitHubCount = transitCount,
            commercialPoiCount = commercialCount,
            tourismPoiCount = tourismCount,
            elevationMeters = elevation
        )
    }

    private fun parseGoogleGeocodeResult(res: GoogleGeocodeResultDto): OsmPlaceSignal {
        var locality = ""
        var adminArea = ""
        var country = ""
        var countryCode = ""
        for (comp in res.addressComponents) {
            when {
                "locality" in comp.types || "postal_town" in comp.types -> locality = comp.longName
                "sublocality" in comp.types && locality.isBlank() -> locality = comp.longName
                "administrative_area_level_2" in comp.types && adminArea.isBlank() -> adminArea = comp.longName
                "administrative_area_level_1" in comp.types && adminArea.isBlank() -> adminArea = comp.longName
                "country" in comp.types -> {
                    country = comp.longName
                    countryCode = comp.shortName.lowercase()
                }
            }
        }
        val shortName = listOf(locality.ifBlank { adminArea }, country)
            .filter { it.isNotBlank() }
            .joinToString(", ")
            .ifBlank { res.formattedAddress.split(",").take(2).joinToString(",").trim() }

        val lowerDisplay = res.formattedAddress.lowercase()
        val isCoastal = lowerDisplay.contains("coast") ||
            lowerDisplay.contains("mare") ||
            lowerDisplay.contains("beach") ||
            lowerDisplay.contains("bay") ||
            lowerDisplay.contains("lungomare")

        val settlementType = when {
            "locality" in res.types || "sublocality" in res.types -> "city"
            "administrative_area_level_3" in res.types -> "town"
            else -> ""
        }
        val importance = when {
            "locality" in res.types || "point_of_interest" in res.types -> 0.78
            "route" in res.types || "neighborhood" in res.types -> 0.55
            "natural_feature" in res.types -> 0.25
            else -> 0.45
        }

        return OsmPlaceSignal(
            displayName = res.formattedAddress,
            shortName = shortName,
            countryCode = countryCode,
            category = res.types.firstOrNull().orEmpty(),
            type = res.types.firstOrNull().orEmpty(),
            placeRank = if (settlementType == "city") 16 else 20,
            importance = importance,
            isCoastal = isCoastal,
            settlementType = settlementType,
            dataSource = "Google Maps",
            googlePlaceTypes = res.types,
            googleLocationType = res.geometry?.locationType.orEmpty()
        )
    }

    private suspend fun fetchFallbackGeoSignal(lat: Double, lng: Double): OsmPlaceSignal? = coroutineScope {
        val revDef = async { runCatching { nominatimService.reverse(lat = lat, lon = lng) }.getOrNull() }
        val elevDef = async { runCatching { openMeteoService.elevation(lat, lng).elevation.firstOrNull() }.getOrNull() }

        val dto = revDef.await()
        val elevation = elevDef.await()
        if (dto == null) {
            return@coroutineScope if (elevation != null) {
                OsmPlaceSignal(dataSource = "Geo Elevation", elevationMeters = elevation)
            } else {
                null
            }
        }

        val addr = dto.address
        val locality = addr?.city ?: addr?.town ?: addr?.village ?: addr?.municipality ?: addr?.state
        val country = addr?.country
        val settlementType = when {
            !addr?.city.isNullOrBlank() -> "city"
            !addr?.town.isNullOrBlank() || !addr?.municipality.isNullOrBlank() -> "town"
            !addr?.village.isNullOrBlank() -> "village"
            else -> ""
        }
        val shortName = listOfNotNull(locality, country).joinToString(", ")
            .ifBlank { dto.displayName.split(",").take(2).joinToString(",").trim() }
        val lowerDisplay = dto.displayName.lowercase()
        val isCoastal = lowerDisplay.contains("coast") ||
            lowerDisplay.contains("mare") ||
            lowerDisplay.contains("beach") ||
            lowerDisplay.contains("bay") ||
            lowerDisplay.contains("lungomare")

        val extraPop = dto.extratags?.get("population")?.toIntOrNull() ?: 0
        val estimatedCommercial = when {
            extraPop >= 500_000 -> 8
            extraPop >= 100_000 || settlementType == "city" -> 4
            settlementType == "town" -> 2
            else -> 0
        }
        val hasTourismTag = dto.extratags?.containsKey("tourism") == true ||
            dto.category in listOf("tourism", "historic")

        OsmPlaceSignal(
            displayName = dto.displayName,
            shortName = shortName,
            countryCode = addr?.countryCode.orEmpty(),
            category = dto.category,
            type = dto.type,
            placeRank = dto.placeRank,
            importance = dto.importance,
            isCoastal = isCoastal,
            settlementType = settlementType,
            dataSource = if (elevation != null) "Geo + Elevation" else "Geo Live",
            commercialPoiCount = estimatedCommercial,
            tourismPoiCount = if (hasTourismTag) 2 else 0,
            elevationMeters = elevation
        )
    }
}

