package com.example.core.economy

import androidx.compose.ui.graphics.Color
import com.example.core.i18n.AppLanguage
import com.example.data.model.CivilizationLevelConfig
import com.example.data.model.GameSetting
import com.example.data.model.GeoZoneConfig
import kotlin.math.round

object EconomyConfig {
    const val NEW_PLAYER_STARTING_BALANCE_W = 1000.0
    const val BASE_REFERENCE_PRICE_W = 200.0
    const val DEFAULT_STANDARD_PARCEL_AREA_SQM = 1_000_000.0 // 1 km² = 200 W base
    const val MIN_PARCEL_AREA_SQM = 100.0
    const val MAX_PARCEL_AREA_SQM = 100_000_000.0
    const val MIN_PARCEL_PRICE_W = 1.0
    const val DEFAULT_MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
    const val FALLBACK_MAP_STYLE_URL = "https://demotiles.maplibre.org/style.json"
    const val DEFAULT_CLOUD_FUNCTIONS_BASE_URL = "https://us-central1-gen-lang-client-0914861207.cloudfunctions.net"

    const val GAME_EPOCH_VERSION = "v4_definitive_clean_reset"
    const val KEY_BASE_PRICE_W = "base_reference_price_w"
    const val KEY_STANDARD_AREA_SQM = "standard_parcel_area_sqm"
    const val KEY_MAP_STYLE_URL = "map_style_url"
    const val KEY_CLOUD_FUNCTIONS_URL = "cloud_functions_base_url"
    const val KEY_GAME_EPOCH = "game_epoch_version"
    const val KEY_BOTS_LAST_TICK_MS = "bots_last_tick_ms"
    const val KEY_BOTS_LAST_DAILY_ADDITION_MS = "bots_last_daily_addition_ms"
    const val KEY_BOTS_LAST_MONTHLY_PRUNE_MS = "bots_last_monthly_prune_ms"

    data class MarketEconomicTrend(
        val demandMultiplier: Double,
        val timeCycleMultiplier: Double,
        val combinedFactor: Double,
        val trendPercentage: Int
    ) {
        fun label(language: AppLanguage): String {
            val sign = if (trendPercentage >= 0) "+$trendPercentage%" else "$trendPercentage%"
            return when {
                trendPercentage >= 4 -> if (language == AppLanguage.ITALIAN) "Boom economico ($sign)" else "Economic Boom ($sign)"
                trendPercentage <= -4 -> if (language == AppLanguage.ITALIAN) "Sconto mercato ($sign)" else "Market Discount ($sign)"
                else -> if (language == AppLanguage.ITALIAN) "Mercato stabile ($sign)" else "Stable Market ($sign)"
            }
        }
    }

    fun computeMarketEconomicTrend(
        nowMs: Long = System.currentTimeMillis(),
        totalParcelsCount: Int = 30,
        activeListingsCount: Int = 10
    ): MarketEconomicTrend {
        // 24h harmonic wave cycle (±6% cyclical fluctuation)
        val dayPhase = (nowMs % 86_400_000L).toDouble() / 86_400_000L
        val timeCycle = kotlin.math.sin(dayPhase * 2.0 * Math.PI) * 0.06
        val timeMultiplier = 1.0 + timeCycle

        // Scarcity vs Oversupply liquidity ratio
        val safeTotal = totalParcelsCount.coerceAtLeast(1)
        val marketRatio = activeListingsCount.toDouble() / safeTotal
        val demandBonus = when {
            marketRatio < 0.15 -> ((0.15 - marketRatio) * 0.8).coerceIn(0.0, 0.14)
            marketRatio > 0.40 -> (-((marketRatio - 0.40) * 0.4)).coerceIn(-0.08, 0.0)
            else -> 0.02
        }
        val demandMultiplier = 1.0 + demandBonus
        val combined = (timeMultiplier * demandMultiplier).coerceIn(0.85, 1.25)
        val pct = (round((combined - 1.0) * 100.0)).toInt()

        return MarketEconomicTrend(
            demandMultiplier = round(demandMultiplier * 100.0) / 100.0,
            timeCycleMultiplier = round(timeMultiplier * 100.0) / 100.0,
            combinedFactor = round(combined * 100.0) / 100.0,
            trendPercentage = pct
        )
    }

    val defaultCivilizationLevels: List<CivilizationLevelConfig> = listOf(
        level(1, "Terreno Vergine", "Untamed Land", "#3B5998", 0.0, 1.0, 1.00),
        level(2, "Avamposto", "Outpost", "#2E7D9B", 150.0, 1.3, 1.35),
        level(3, "Accampamento", "Encampment", "#209CEE", 210.0, 1.7, 1.75),
        level(4, "Insediamento", "Settlement", "#20D9F5", 290.0, 2.2, 2.20),
        level(5, "Borgo", "Hamlet", "#1DE9B6", 400.0, 2.9, 2.75),
        level(6, "Villaggio", "Village", "#00C853", 540.0, 3.8, 3.40),
        level(7, "Comune", "Township", "#64DD17", 730.0, 5.0, 4.15),
        level(8, "Cittadina", "Town", "#AEEA00", 980.0, 6.5, 5.00),
        level(9, "Distretto", "District", "#FFD600", 1320.0, 8.5, 6.00),
        level(10, "Città", "City", "#FFAB00", 1780.0, 11.0, 7.20),
        level(11, "Polo Commerciale", "Trade Hub", "#FF9100", 2400.0, 14.5, 8.60),
        level(12, "Centro Industriale", "Industrial Center", "#FF6D00", 3240.0, 19.0, 10.20),
        level(13, "Metropoli", "Metropolis", "#FF3D00", 4380.0, 25.0, 12.00),
        level(14, "Megalopoli", "Megalopolis", "#F50057", 5900.0, 32.5, 14.20),
        level(15, "Città Futuristica", "Futuristic City", "#D500F9", 7960.0, 42.0, 16.80),
        level(16, "Cittadella Orbitale", "Orbital Citadel", "#AA00FF", 10750.0, 55.0, 19.80),
        level(17, "Nexus Energetico", "Energy Nexus", "#651FFF", 14500.0, 72.0, 23.20),
        level(18, "Arcipelago Tecnologico", "Tech Arc", "#3D5AFE", 19600.0, 94.0, 27.00),
        level(19, "Capitale Globale", "Global Capital", "#00B0FF", 26500.0, 122.0, 31.50),
        level(20, "Civiltà Apice", "Apex Civilization", "#FFFFFF", 36000.0, 160.0, 38.00)
    )

    private fun level(
        lvl: Int,
        nameIt: String,
        nameEn: String,
        hex: String,
        cost: Double,
        income: Double,
        multiplier: Double
    ) = CivilizationLevelConfig(
        levelId = lvl.toString(),
        level = lvl.toLong(),
        nameIt = nameIt,
        nameEn = nameEn,
        colorHex = hex,
        upgradeCostW = cost,
        hourlyIncomeW = income,
        valueMultiplier = multiplier
    )

    val defaultGameSettings: List<GameSetting> = listOf(
        GameSetting(
            settingKey = KEY_BASE_PRICE_W,
            key = KEY_BASE_PRICE_W,
            value = BASE_REFERENCE_PRICE_W.toString(),
            description = "Prezzo base in W per 1 km²"
        ),
        GameSetting(
            settingKey = KEY_STANDARD_AREA_SQM,
            key = KEY_STANDARD_AREA_SQM,
            value = DEFAULT_STANDARD_PARCEL_AREA_SQM.toString(),
            description = "Superficie standard di riferimento in m² (1 km² = 1.000.000 m²)"
        ),
        GameSetting(
            settingKey = KEY_MAP_STYLE_URL,
            key = KEY_MAP_STYLE_URL,
            value = DEFAULT_MAP_STYLE_URL,
            description = "Stile mappa MapLibre predefinito"
        ),
        GameSetting(
            settingKey = KEY_CLOUD_FUNCTIONS_URL,
            key = KEY_CLOUD_FUNCTIONS_URL,
            value = DEFAULT_CLOUD_FUNCTIONS_BASE_URL,
            description = "Endpoint Firebase Cloud Functions"
        ),
        GameSetting(
            settingKey = KEY_GAME_EPOCH,
            key = KEY_GAME_EPOCH,
            value = GAME_EPOCH_VERSION,
            description = "Versione epoch stato globale di gioco e reset pulito"
        )
    )

    val defaultGeoZones: List<GeoZoneConfig> = listOf(
        GeoZoneConfig(
            zoneId = "mediterranean_italy",
            name = "Europa Mediterranea & Italia",
            sourceAttribution = "OpenStreetMap / Natural Earth / Copernicus",
            provisional = false,
            populationWeight = 0.30,
            economicWeight = 0.25,
            accessibilityWeight = 0.20,
            tourismWeight = 0.25,
            infrastructureWeight = 0.15,
            terrainWeight = 0.15
        ),
        GeoZoneConfig(
            zoneId = "europe_core",
            name = "Europa Centrale & Occidentale",
            sourceAttribution = "OpenStreetMap / Natural Earth / Copernicus",
            provisional = false,
            populationWeight = 0.30,
            economicWeight = 0.32,
            accessibilityWeight = 0.22,
            tourismWeight = 0.18,
            infrastructureWeight = 0.20,
            terrainWeight = 0.12
        ),
        GeoZoneConfig(
            zoneId = "north_america",
            name = "Nord America",
            sourceAttribution = "OpenStreetMap / Natural Earth / Copernicus",
            provisional = false,
            populationWeight = 0.28,
            economicWeight = 0.34,
            accessibilityWeight = 0.20,
            tourismWeight = 0.16,
            infrastructureWeight = 0.20,
            terrainWeight = 0.12
        ),
        GeoZoneConfig(
            zoneId = "asia_pacific",
            name = "Asia-Pacifico",
            sourceAttribution = "OpenStreetMap / Natural Earth / Copernicus",
            provisional = false,
            populationWeight = 0.34,
            economicWeight = 0.30,
            accessibilityWeight = 0.18,
            tourismWeight = 0.18,
            infrastructureWeight = 0.18,
            terrainWeight = 0.12
        ),
        GeoZoneConfig(
            zoneId = "global_temperate",
            name = "Fascia Globale Standard",
            sourceAttribution = "OpenStreetMap / Natural Earth / Copernicus",
            provisional = false,
            populationWeight = 0.20,
            economicWeight = 0.20,
            accessibilityWeight = 0.15,
            tourismWeight = 0.15,
            infrastructureWeight = 0.15,
            terrainWeight = 0.15
        ),
        GeoZoneConfig(
            zoneId = "polar_remote",
            name = "Terre Polari & Remote",
            sourceAttribution = "OpenStreetMap / Natural Earth / Copernicus",
            provisional = false,
            populationWeight = 0.08,
            economicWeight = 0.10,
            accessibilityWeight = 0.10,
            tourismWeight = 0.12,
            infrastructureWeight = 0.10,
            terrainWeight = 0.20
        )
    )

    fun estimateParcelPriceW(
        areaSqMeters: Double,
        basePriceW: Double = BASE_REFERENCE_PRICE_W,
        standardAreaSqMeters: Double = DEFAULT_STANDARD_PARCEL_AREA_SQM,
        geoMultiplier: Double = 1.0
    ): Double {
        val ratio = areaSqMeters / standardAreaSqMeters.coerceAtLeast(1000.0)
        val raw = ratio * basePriceW * geoMultiplier
        return (round(raw * 100.0) / 100.0).coerceAtLeast(MIN_PARCEL_PRICE_W)
    }

    fun areaIncomeScale(
        areaSqMeters: Double,
        standardAreaSqMeters: Double = DEFAULT_STANDARD_PARCEL_AREA_SQM
    ): Double {
        val ratio = (areaSqMeters / standardAreaSqMeters.coerceAtLeast(1000.0)).coerceIn(0.05, 4.0)
        return (0.65 + ratio * 0.35).coerceIn(0.65, 2.05)
    }

    fun estimateParcelHourlyIncomeW(
        areaSqMeters: Double,
        levelBaseIncomeW: Double,
        standardAreaSqMeters: Double = DEFAULT_STANDARD_PARCEL_AREA_SQM,
        geoMultiplier: Double = 1.0
    ): Double {
        val zoneFactor = geoMultiplier.coerceIn(0.60, 4.00)
        val scale = areaIncomeScale(areaSqMeters, standardAreaSqMeters)
        val raw = levelBaseIncomeW.coerceAtLeast(0.1) * zoneFactor * scale
        return (round(raw * 100.0) / 100.0).coerceIn(0.50, 1400.0)
    }

    fun parseColor(hex: String): Color {
        return try {
            Color(android.graphics.Color.parseColor(hex))
        } catch (_: Exception) {
            Color(0xFF168BFF)
        }
    }

    fun formatW(amount: Double): String {
        return if (amount % 1.0 == 0.0) {
            String.format(java.util.Locale.US, "%,.0f W", amount)
        } else {
            String.format(java.util.Locale.US, "%,.2f W", amount)
        }
    }

    fun levelName(config: CivilizationLevelConfig, language: AppLanguage): String {
        return if (language == AppLanguage.ITALIAN) config.nameIt else config.nameEn
    }
}
