package com.example.core.geo

import com.example.core.economy.EconomyConfig
import com.example.core.i18n.AppLanguage
import com.example.data.model.GeoZoneConfig
import kotlin.math.abs
import kotlin.math.cos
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
    val isCoastal: Boolean = false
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
    val hourlyIncomeW: Double
) {
    fun tierLabel(language: AppLanguage): String = when (tier) {
        TerritoryTier.METROPOLIS -> if (language == AppLanguage.ITALIAN) "Polo Metropolitano" else "Metropolitan Hub"
        TerritoryTier.URBAN_CENTER -> if (language == AppLanguage.ITALIAN) "Centro Urbano" else "Urban Center"
        TerritoryTier.TOWN -> if (language == AppLanguage.ITALIAN) "Area Residenziale" else "Residential Town"
        TerritoryTier.RURAL -> if (language == AppLanguage.ITALIAN) "Area Rurale" else "Rural Area"
        TerritoryTier.NATURAL -> if (language == AppLanguage.ITALIAN) "Territorio Naturale" else "Natural Terrain"
    }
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
        GlobalHubAnchor("London", 51.5072, -0.1276, 55.0, 2.85, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Paris", 48.8566, 2.3522, 50.0, 2.80, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Berlin", 52.5200, 13.4050, 45.0, 2.25, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Madrid", 40.4168, -3.7038, 40.0, 2.15, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Zürich", 47.3769, 8.5417, 30.0, 2.60, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("New York", 40.7128, -74.0060, 60.0, 3.10, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("San Francisco", 37.7749, -122.4194, 45.0, 2.75, TerritoryTier.METROPOLIS),
        GlobalHubAnchor("Tokyo", 35.6762, 139.6503, 60.0, 2.95, TerritoryTier.METROPOLIS),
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
        baseHourlyIncomeW: Double = 1.0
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
            val weighted = (
                selectedZone.populationWeight +
                    selectedZone.economicWeight +
                    selectedZone.accessibilityWeight +
                    selectedZone.tourismWeight +
                    selectedZone.infrastructureWeight +
                    selectedZone.terrainWeight
                ).coerceIn(0.65, 2.2)
            weighted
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

        // 4. OpenStreetMap Nominatim real-time feature signal
        var osmBonus = 0.0
        var osmTier: TerritoryTier? = null
        if (placeSignal != null) {
            val cat = placeSignal.category.lowercase()
            val typ = placeSignal.type.lowercase()
            val importanceBoost = (placeSignal.importance.coerceIn(0.0, 1.0) * 0.85)
            when {
                typ in listOf("city", "capital", "commercial", "retail", "financial", "aerodrome") ||
                    cat in listOf("aeroway", "railway") ||
                    (placeSignal.placeRank in 1..16 && placeSignal.importance > 0.55) -> {
                    osmBonus = 0.75 + importanceBoost
                    osmTier = TerritoryTier.METROPOLIS
                }
                typ in listOf("town", "suburb", "quarter", "neighbourhood", "residential", "university", "industrial") ||
                    cat in listOf("amenity", "shop", "building", "tourism", "historic") ||
                    placeSignal.placeRank in 17..22 -> {
                    osmBonus = 0.35 + importanceBoost * 0.7
                    osmTier = TerritoryTier.URBAN_CENTER
                }
                typ in listOf("village", "hamlet", "isolated_dwelling") -> {
                    osmBonus = 0.15 + importanceBoost * 0.4
                    osmTier = TerritoryTier.TOWN
                }
                typ in listOf("farmland", "meadow", "orchard", "vineyard") -> {
                    osmBonus = -0.05
                    osmTier = TerritoryTier.RURAL
                }
                typ in listOf("forest", "wood", "desert", "glacier", "peak", "wetland", "scrub", "heath") -> {
                    osmBonus = -0.22
                    osmTier = TerritoryTier.NATURAL
                }
            }
            if (placeSignal.isCoastal) {
                osmBonus += 0.20
            }
        }

        val combinedRaw = (latitudeFactor * 0.55 + zoneFactor * 0.45) + maxOf(hubBonus, osmBonus) +
            minOf(hubBonus, osmBonus) * 0.35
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

        val priceW = EconomyConfig.estimateParcelPriceW(
            areaSqMeters = areaSqM,
            basePriceW = basePricePerKm2W,
            standardAreaSqMeters = standardAreaSqM,
            geoMultiplier = multiplier
        )

        val hourlyIncomeW = EconomyConfig.estimateParcelHourlyIncomeW(
            areaSqMeters = areaSqM,
            levelBaseIncomeW = baseHourlyIncomeW,
            standardAreaSqMeters = standardAreaSqM,
            geoMultiplier = multiplier
        )

        return DynamicGeoValuation(
            multiplier = multiplier,
            tier = finalTier,
            zoneName = selectedZone?.name ?: "Global",
            resolvedPlaceName = resolvedName,
            priceW = priceW,
            hourlyIncomeW = hourlyIncomeW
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
        standardAreaSqM: Double = EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM
    ): Double {
        val currentBase = currentLevelBaseIncomeW.coerceAtLeast(0.1)
        val storedRatio = (currentHourlyIncomeW / currentBase).coerceIn(0.50, 8.20)
        val geoVal = evaluate(
            geometry = geometry,
            standardAreaSqM = standardAreaSqM,
            geoZones = geoZones,
            baseHourlyIncomeW = nextLevelBaseIncomeW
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
