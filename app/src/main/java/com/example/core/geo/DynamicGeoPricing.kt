package com.example.core.geo

import com.example.core.economy.EconomyConfig
import com.example.core.i18n.AppLanguage
import com.example.data.model.GeoZoneConfig
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

data class OsmPlaceSignal(
    val displayName: String = "",
    val shortName: String = "",
    val countryCode: String = "",
    val category: String = "",
    val type: String = "",
    val placeRank: Int = 0,
    val importance: Double = 0.0,
    val isCoastal: Boolean = false,
    val settlementType: String = "",
    // Google Maps Geocoding / Places / Elevation enrichment fields
    val dataSource: String = "Geo",
    val googlePlaceTypes: List<String> = emptyList(),
    val googleLocationType: String = "",
    val nearbyPoiCount: Int = 0,
    val nearbyTotalRatings: Int = 0,
    val nearbyAvgRating: Double = 0.0,
    val transitHubCount: Int = 0,
    val commercialPoiCount: Int = 0,
    val tourismPoiCount: Int = 0,
    val elevationMeters: Double? = null
)

enum class TerritoryTier {
    METROPOLIS,
    URBAN_CENTER,
    TOWN,
    RURAL,
    NATURAL
}

data class DynamicGeoValuation(
    val multiplier: Double,
    val tier: TerritoryTier,
    val zoneName: String,
    val resolvedPlaceName: String,
    val priceW: Double,
    val estimatedValueW: Double,
    val hourlyIncomeW: Double,
    val mapsDemandScore: Double = 1.0,
    val dataSourceLabel: String = "Geo",
    val marketTrend: EconomyConfig.MarketEconomicTrend = EconomyConfig.computeMarketEconomicTrend()
) {
    fun tierLabel(language: AppLanguage): String = when (tier) {
        TerritoryTier.METROPOLIS -> if (language == AppLanguage.ITALIAN) "Polo Metropolitano" else "Metropolitan Hub"
        TerritoryTier.URBAN_CENTER -> if (language == AppLanguage.ITALIAN) "Centro Urbano" else "Urban Center"
        TerritoryTier.TOWN -> if (language == AppLanguage.ITALIAN) "Area Residenziale" else "Residential Town"
        TerritoryTier.RURAL -> if (language == AppLanguage.ITALIAN) "Area Rurale" else "Rural Area"
        TerritoryTier.NATURAL -> if (language == AppLanguage.ITALIAN) "Territorio Naturale" else "Natural Terrain"
    }

    fun marketTrendLabel(language: AppLanguage): String = marketTrend.label(language)
}

private data class GlobalHubAnchor(
    val name: String,
    val lat: Double,
    val lng: Double,
    val radiusKm: Double,
    val peakMultiplier: Double,
    val tier: TerritoryTier
)

object DynamicGeoPricing {
    private val majorHubs = listOf(
        GlobalHubAnchor("Roma", 41.9028, 12.4964, 45.0, 2.35, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Milano", 45.4642, 9.1900, 45.0, 2.45, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Napoli", 40.8518, 14.2681, 30.0, 1.95, TerritoryTier.URBAN_CENTER),
        GlobalHubAnchor("Torino", 45.0703, 7.6869, 30.0, 1.90, TerritoryTier.URBAN_CENTER),
        GlobalHubAnchor("Venezia", 45.4408, 12.3155, 25.0, 2.25, TerritoryTier.URBAN_CENTER),
        GlobalHubAnchor("Firenze", 43.7696, 11.2558, 25.0, 2.15, TerritoryTier.URBAN_CENTER),
        GlobalHubAnchor("Bologna", 44.4949, 11.3426, 25.0, 1.85, TerritoryTier.URBAN_CENTER),
        GlobalHubAnchor("Verona", 45.4384, 10.9916, 18.0, 1.75, TerritoryTier.URBAN_CENTER),
        GlobalHubAnchor("Genova", 44.4056, 8.9463, 20.0, 1.75, TerritoryTier.URBAN_CENTER),
        GlobalHubAnchor("Palermo", 38.1157, 13.3615, 20.0, 1.65, TerritoryTier.URBAN_CENTER),
        GlobalHubAnchor("Bari", 41.1171, 16.8719, 18.0, 1.65, TerritoryTier.URBAN_CENTER),
        GlobalHubAnchor("London", 51.5072, -0.1276, 55.0, 2.85, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Paris", 48.8566, 2.3522, 50.0, 2.80, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Berlin", 52.5200, 13.4050, 45.0, 2.25, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Madrid", 40.4168, -3.7038, 40.0, 2.15, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Barcelona", 41.3874, 2.1686, 35.0, 2.20, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Amsterdam", 52.3676, 4.9041, 30.0, 2.25, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Wien", 48.2082, 16.3738, 30.0, 2.10, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Zürich", 47.3769, 8.5417, 30.0, 2.60, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("New York", 40.7128, -74.0060, 60.0, 3.10, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("San Francisco", 37.7749, -122.4194, 45.0, 2.75, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Tokyo", 35.6762, 139.6503, 60.0, 2.95, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Seoul", 37.5665, 126.9780, 45.0, 2.45, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Singapore", 1.3521, 103.8198, 35.0, 2.85, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Dubai", 25.2048, 55.2708, 45.0, 2.65, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Sydney", -33.8688, 151.2093, 45.0, 2.30, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("São Paulo", -23.5505, -46.6333, 50.0, 2.15, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Cairo", 30.0444, 31.2357, 40.0, 1.90, TerritoryTier.URBAN_CENTER)
    )

    fun evaluate(
        geometry: ParcelGeometry,
        basePricePerKm2W: Double = EconomyConfig.BASE_REFERENCE_PRICE_W,
        standardAreaSqM: Double = EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM,
        placeSignal: OsmPlaceSignal? = null,
        geoZones: List<GeoZoneConfig> = EconomyConfig.defaultGeoZones,
        fallbackLocationName: String = "",
        baseHourlyIncomeW: Double = 1.0,
        marketTrend: EconomyConfig.MarketEconomicTrend = EconomyConfig.computeMarketEconomicTrend()
    ): DynamicGeoValuation {
        val areaSqM = GeoMath.computeGeodesicAreaSqMeters(geometry)
        val center = geometry.center()
        val absLat = abs(center.lat)

        // 1. Latitude / climate terrain baseline
        val latitudeFactor = when {
            absLat > 70.0 -> 0.65
            absLat > 60.0 -> 0.80
            absLat in 25.0..55.0 -> 1.08
            else -> 0.95
        }

        // 2. Regional zone weight average from Firestore geoZones
        val selectedZone = selectRegionalZone(center.lat, center.lng, geoZones)
        val zoneFactor = if (selectedZone != null) {
            (
                selectedZone.populationWeight +
                    selectedZone.economicWeight +
                    selectedZone.accessibilityWeight +
                    selectedZone.tourismWeight +
                    selectedZone.infrastructureWeight +
                    selectedZone.terrainWeight
                ).coerceIn(0.65, 2.2)
        } else {
            1.0
        }

        // 3. Proximity to global urban/economic hubs
        var hubBonus = 0.0
        var nearestHubTier: TerritoryTier? = null
        var nearestHubName = ""
        for (hub in majorHubs) {
            val distKm = haversineKm(center.lat, center.lng, hub.lat, hub.lng)
            if (distKm <= hub.radiusKm) {
                val decay = 1.0 - (distKm / hub.radiusKm)
                val bonus = (hub.peakMultiplier - 1.0) * decay
                if (bonus > hubBonus) {
                    hubBonus = bonus
                    nearestHubTier = hub.tier
                    nearestHubName = hub.name
                }
            }
        }

        // 4. Google Maps + OSM real-time feature signal
        var osmBonus = 0.0
        var osmTier: TerritoryTier? = null
        var googlePoiBonus = 0.0
        var elevationDelta = 0.0
        var mapsDemandScore = 1.0

        if (placeSignal != null) {
            val cat = placeSignal.category.lowercase()
            val typ = placeSignal.type.lowercase()
            val gTypes = placeSignal.googlePlaceTypes.map { it.lowercase() }.toSet()
            val importanceBoost = (placeSignal.importance.coerceIn(0.0, 1.0) * 0.85)

            when {
                typ in listOf("city", "capital", "commercial", "retail", "financial", "aerodrome") ||
                    cat in listOf("aeroway", "railway") ||
                    "airport" in gTypes || "finance" in gTypes || "shopping_mall" in gTypes ||
                    "colloquial_area" in gTypes && placeSignal.nearbyPoiCount >= 12 ||
                    (placeSignal.placeRank in 1..16 && placeSignal.importance > 0.55) -> {
                    osmBonus = 0.75 + importanceBoost
                    osmTier = TerritoryTier.METROPOLIS
                }
                typ in listOf("town", "suburb", "quarter", "neighbourhood", "residential", "university", "industrial") ||
                    cat in listOf("amenity", "shop", "building", "tourism", "historic") ||
                    "sublocality" in gTypes || "neighborhood" in gTypes || "locality" in gTypes ||
                    "transit_station" in gTypes || "point_of_interest" in gTypes ||
                    placeSignal.placeRank in 17..22 -> {
                    osmBonus = 0.35 + importanceBoost * 0.7
                    osmTier = TerritoryTier.URBAN_CENTER
                }
                typ in listOf("village", "hamlet", "isolated_dwelling") ||
                    "administrative_area_level_3" in gTypes -> {
                    osmBonus = 0.15 + importanceBoost * 0.4
                    osmTier = TerritoryTier.TOWN
                }
                typ in listOf("farmland", "meadow", "orchard", "vineyard") -> {
                    osmBonus = -0.05
                    osmTier = TerritoryTier.RURAL
                }
                typ in listOf("forest", "wood", "desert", "glacier", "peak", "wetland", "scrub", "heath") ||
                    "natural_feature" in gTypes -> {
                    osmBonus = -0.22
                    osmTier = TerritoryTier.NATURAL
                }
                placeSignal.settlementType == "city" -> {
                    osmBonus = 0.70 + importanceBoost * 0.6
                    osmTier = TerritoryTier.METROPOLIS
                }
                placeSignal.settlementType == "town" -> {
                    osmBonus = 0.40 + importanceBoost * 0.5
                    osmTier = TerritoryTier.URBAN_CENTER
                }
                placeSignal.settlementType == "village" -> {
                    osmBonus = 0.18 + importanceBoost * 0.35
                    osmTier = TerritoryTier.TOWN
                }
            }
            if (placeSignal.isCoastal) {
                osmBonus += 0.20
            }

            // Google Places POI density, commercial vibrancy, transit hubs, tourism & crowd ratings
            val poiDensity = (placeSignal.nearbyPoiCount.coerceIn(0, 20) / 20.0)
            val commercialSignal = (placeSignal.commercialPoiCount.coerceIn(0, 12) / 12.0)
            val transitSignal = (placeSignal.transitHubCount.coerceIn(0, 6) / 6.0)
            val tourismSignal = (placeSignal.tourismPoiCount.coerceIn(0, 8) / 8.0)
            val ratingFootTraffic = if (placeSignal.nearbyTotalRatings > 0) {
                (ln(1.0 + placeSignal.nearbyTotalRatings.toDouble()) / 12.0).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            val locationPrecisionBonus = when (placeSignal.googleLocationType) {
                "ROOFTOP" -> 0.08
                "RANGE_INTERPOLATED" -> 0.05
                "GEOMETRIC_CENTER" -> 0.03
                else -> 0.0
            }

            googlePoiBonus = (
                poiDensity * 0.32 +
                    commercialSignal * 0.28 +
                    transitSignal * 0.24 +
                    tourismSignal * 0.20 +
                    ratingFootTraffic * 0.22 +
                    locationPrecisionBonus
                ).coerceIn(0.0, 1.15)

            // Real elevation adjustment (peaks > 1500m cost less & yield less unless tourist hub; lowland accessible)
            val elev = placeSignal.elevationMeters
            if (elev != null) {
                elevationDelta = when {
                    elev > 2600.0 && placeSignal.tourismPoiCount < 2 -> -0.24
                    elev > 1600.0 && placeSignal.tourismPoiCount < 2 -> -0.14
                    elev > 900.0 -> -0.05
                    elev in -5.0..280.0 -> 0.04
                    else -> 0.0
                }
            }

            // Upgrade tier when Google Places detects intense commercial/transit activity
            if (placeSignal.nearbyPoiCount >= 14 && (placeSignal.commercialPoiCount >= 5 || placeSignal.transitHubCount >= 2)) {
                osmTier = TerritoryTier.METROPOLIS
            } else if (placeSignal.nearbyPoiCount >= 5 && osmTier == null) {
                osmTier = TerritoryTier.URBAN_CENTER
            }

            mapsDemandScore = (
                1.0 +
                    poiDensity * 0.14 +
                    commercialSignal * 0.12 +
                    transitSignal * 0.10 +
                    tourismSignal * 0.08 +
                    ratingFootTraffic * 0.10 +
                    elevationDelta * 0.45
                ).coerceIn(0.80, 1.45)
        }

        val placeFeatureBonus = osmBonus + googlePoiBonus * 0.68 + elevationDelta
        val combinedRaw = (latitudeFactor * 0.55 + zoneFactor * 0.45) +
            maxOf(hubBonus, placeFeatureBonus) +
            minOf(hubBonus, placeFeatureBonus) * 0.35

        val multiplier = (round(combinedRaw.coerceIn(0.60, 4.00) * 100.0) / 100.0)

        val finalTier = osmTier ?: nearestHubTier ?: when {
            multiplier >= 2.0 -> TerritoryTier.METROPOLIS
            multiplier >= 1.35 -> TerritoryTier.URBAN_CENTER
            multiplier >= 1.05 -> TerritoryTier.TOWN
            multiplier >= 0.85 -> TerritoryTier.RURAL
            else -> TerritoryTier.NATURAL
        }

        val resolvedName = placeSignal?.shortName?.takeIf { it.isNotBlank() }
            ?: fallbackLocationName.takeIf { it.isNotBlank() }
            ?: nearestHubName.takeIf { it.isNotBlank() }
            ?: GeoMath.formatCoordinates(center)

        val dynamicMultiplier = (round((multiplier * marketTrend.combinedFactor).coerceIn(0.60, 4.20) * 100.0) / 100.0)

        val priceW = EconomyConfig.estimateParcelPriceW(
            areaSqMeters = areaSqM,
            basePriceW = basePricePerKm2W,
            standardAreaSqMeters = standardAreaSqM,
            geoMultiplier = dynamicMultiplier
        )

        // Realistic market value vs raw land price driven by Google Maps demand, terrain & live market trend
        val valueRatio = when {
            placeSignal != null && (placeSignal.nearbyPoiCount > 0 || placeSignal.elevationMeters != null) -> {
                (0.96 + (mapsDemandScore - 1.0) * 0.48 + if (placeSignal.isCoastal) 0.04 else 0.0)
                    .coerceIn(0.90, 1.24)
            }
            finalTier == TerritoryTier.METROPOLIS -> 1.12
            finalTier == TerritoryTier.URBAN_CENTER -> 1.06
            finalTier == TerritoryTier.TOWN -> 1.02
            finalTier == TerritoryTier.RURAL -> 0.97
            else -> 0.94
        }
        val estimatedValueW = (round((priceW * valueRatio * (1.0 + (marketTrend.demandMultiplier - 1.0) * 0.45)) * 100.0) / 100.0)
            .coerceAtLeast(EconomyConfig.MIN_PARCEL_PRICE_W)

        // Realistic hourly earnings reflect geographic tier, live POI traffic, AND market economic cycle
        val incomeEffectiveMultiplier = (dynamicMultiplier * (0.85 + mapsDemandScore * 0.18)).coerceIn(0.60, 4.20)
        val rawHourlyIncomeW = EconomyConfig.estimateParcelHourlyIncomeW(
            areaSqMeters = areaSqM,
            levelBaseIncomeW = baseHourlyIncomeW,
            standardAreaSqMeters = standardAreaSqM,
            geoMultiplier = incomeEffectiveMultiplier
        )
        // Ensure Level 1 initial purchase strictly respects firestore.rules Lv.1 ceiling (<= 25 W/h)
        val hourlyIncomeW = if (baseHourlyIncomeW <= 1.2) {
            rawHourlyIncomeW.coerceAtMost(24.5)
        } else {
            rawHourlyIncomeW
        }

        val sourceParts = mutableListOf<String>()
        sourceParts += (placeSignal?.dataSource?.takeIf { it.isNotBlank() } ?: "Geo Model")
        if (placeSignal != null && placeSignal.nearbyPoiCount > 0) {
            sourceParts += "${placeSignal.nearbyPoiCount} POI"
        }
        if (placeSignal?.elevationMeters != null) {
            sourceParts += "${placeSignal.elevationMeters.toInt()}m"
        }

        return DynamicGeoValuation(
            multiplier = dynamicMultiplier,
            tier = finalTier,
            zoneName = selectedZone?.name ?: "Global",
            resolvedPlaceName = resolvedName,
            priceW = priceW,
            estimatedValueW = estimatedValueW,
            hourlyIncomeW = hourlyIncomeW,
            mapsDemandScore = (round(mapsDemandScore * 100.0) / 100.0),
            dataSourceLabel = sourceParts.joinToString(" • "),
            marketTrend = marketTrend
        )
    }

    /**
     * Computes effective zone+area yield ratio for upgrading an existing parcel cleanly
     * without storing extra fields on parcels. Honors both purchase-time zone factor and live geoZones.
     */
    fun resolveUpgradeIncomeW(
        geometry: ParcelGeometry,
        areaSqMeters: Double,
        currentHourlyIncomeW: Double,
        currentLevelBaseIncomeW: Double,
        nextLevelBaseIncomeW: Double,
        geoZones: List<GeoZoneConfig>,
        standardAreaSqM: Double = EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM,
        marketTrend: EconomyConfig.MarketEconomicTrend = EconomyConfig.computeMarketEconomicTrend()
    ): Double {
        val currentBase = currentLevelBaseIncomeW.coerceAtLeast(0.1)
        val storedRatio = (currentHourlyIncomeW / currentBase).coerceIn(0.50, 8.20)
        val geoVal = evaluate(
            geometry = geometry,
            standardAreaSqM = standardAreaSqM,
            geoZones = geoZones,
            baseHourlyIncomeW = nextLevelBaseIncomeW,
            marketTrend = marketTrend
        )
        val scaledFromExisting = (round((nextLevelBaseIncomeW * storedRatio) * 100.0) / 100.0)
        return maxOf(scaledFromExisting, geoVal.hourlyIncomeW).coerceIn(
            (currentHourlyIncomeW + 0.05),
            1400.0
        )
    }

    private fun selectRegionalZone(lat: Double, lng: Double, zones: List<GeoZoneConfig>): GeoZoneConfig? {
        if (zones.isEmpty()) return null
        val targetId = when {
            abs(lat) > 64.0 -> "polar_remote"
            lat in 36.0..47.5 && lng in 6.5..18.5 -> "mediterranean_italy"
            lat in 35.0..62.0 && lng in -11.0..30.0 -> "europe_core"
            lat in 24.0..55.0 && lng in -130.0..-60.0 -> "north_america"
            lat in 10.0..50.0 && lng in 95.0..146.0 -> "asia_pacific"
            else -> "global_temperate"
        }
        return zones.firstOrNull { it.zoneId == targetId } ?: zones.first()
    }

    private fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = (lat2 - lat1) * Math.PI / 180.0
        val dLng = (lng2 - lng1) * Math.PI / 180.0
        val a = sin(dLat / 2).pow(2) +
            cos(lat1 * Math.PI / 180.0) * cos(lat2 * Math.PI / 180.0) * sin(dLng / 2).pow(2)
        return r * 2.0 * kotlin.math.asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}

