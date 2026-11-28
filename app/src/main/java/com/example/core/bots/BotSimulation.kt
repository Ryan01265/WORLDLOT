package com.example.core.bots

import com.example.core.economy.EconomyConfig
import com.example.core.geo.GeoMath
import com.example.core.geo.ParcelGeometry

data class BotParcelSeed(
    val parcelId: String,
    val listingId: String?,
    val locationName: String,
    val centerLat: Double,
    val centerLng: Double,
    val widthMeters: Double,
    val heightMeters: Double,
    val geoMultiplier: Double,
    val civilizationLevel: Long,
    val listForSale: Boolean = false,
    val listingPriceMultiplier: Double = 1.05
) {
    fun buildGeometry(): ParcelGeometry = GeoMath.buildParcelFromCenterAndDimensions(
        centerLat = centerLat,
        centerLng = centerLng,
        widthMeters = widthMeters,
        heightMeters = heightMeters
    )
}

data class BotProfileSeed(
    val uid: String,
    val username: String,
    val startingBalanceW: Double,
    val parcels: List<BotParcelSeed>
)

data class BotExpansionSpot(
    val spotId: String,
    val locationName: String,
    val centerLat: Double,
    val centerLng: Double,
    val widthMeters: Double,
    val heightMeters: Double,
    val geoMultiplier: Double
) {
    fun buildGeometry(): ParcelGeometry = GeoMath.buildParcelFromCenterAndDimensions(
        centerLat = centerLat,
        centerLng = centerLng,
        widthMeters = widthMeters,
        heightMeters = heightMeters
    )
}

object BotSimulation {

    val bots: List<BotProfileSeed> = listOf(
        BotProfileSeed(
            uid = "bot_marco_94",
            username = "MarcoV_94",
            startingBalanceW = 1480.0,
            parcels = listOf(
                BotParcelSeed("bot_p_roma_1", "bot_l_roma_1", "Roma Centro", 41.9028, 12.4964, 650.0, 550.0, 2.30, 5L, listForSale = true, listingPriceMultiplier = 1.10),
                BotParcelSeed("bot_p_napoli_1", null, "Napoli Porto", 40.8401, 14.2528, 600.0, 500.0, 1.85, 3L),
                BotParcelSeed("bot_p_firenze_1", null, "Firenze Ponte Vecchio", 43.7680, 11.2531, 450.0, 450.0, 1.95, 4L)
            )
        ),
        BotProfileSeed(
            uid = "bot_elena_sky",
            username = "ElenaSky",
            startingBalanceW = 1920.0,
            parcels = listOf(
                BotParcelSeed("bot_p_milano_1", null, "Milano Duomo", 45.4642, 9.1900, 620.0, 580.0, 2.40, 7L),
                BotParcelSeed("bot_p_venezia_1", "bot_l_venezia_1", "Venezia San Marco", 45.4342, 12.3388, 500.0, 450.0, 2.15, 4L, listForSale = true, listingPriceMultiplier = 1.05),
                BotParcelSeed("bot_p_torino_1", null, "Torino Mole", 45.0692, 7.6932, 550.0, 550.0, 1.75, 2L)
            )
        ),
        BotProfileSeed(
            uid = "bot_lucas_nova",
            username = "LucasNova",
            startingBalanceW = 1350.0,
            parcels = listOf(
                BotParcelSeed("bot_p_paris_1", null, "Paris Louvre", 48.8606, 2.3376, 600.0, 520.0, 2.50, 6L),
                BotParcelSeed("bot_p_lyon_1", "bot_l_lyon_1", "Lyon Presqu'île", 45.7640, 4.8357, 500.0, 500.0, 1.65, 2L, listForSale = true, listingPriceMultiplier = 0.95),
                BotParcelSeed("bot_p_nice_1", null, "Nice Promenade", 43.6951, 7.2655, 580.0, 420.0, 1.80, 3L)
            )
        ),
        BotProfileSeed(
            uid = "bot_sophia_apex",
            username = "SophiaApex",
            startingBalanceW = 2150.0,
            parcels = listOf(
                BotParcelSeed("bot_p_london_1", null, "London Westminster", 51.5007, -0.1246, 650.0, 600.0, 2.55, 8L),
                BotParcelSeed("bot_p_manchester_1", "bot_l_manchester_1", "Manchester Deansgate", 53.4794, -2.2451, 520.0, 480.0, 1.60, 2L, listForSale = true, listingPriceMultiplier = 0.92),
                BotParcelSeed("bot_p_dublin_1", null, "Dublin Temple Bar", 53.3455, -6.2644, 500.0, 460.0, 1.75, 4L)
            )
        ),
        BotProfileSeed(
            uid = "bot_kenji_tk",
            username = "KenjiTakahashi",
            startingBalanceW = 2640.0,
            parcels = listOf(
                BotParcelSeed("bot_p_tokyo_1", null, "Tokyo Shibuya", 35.6595, 139.7004, 650.0, 650.0, 2.60, 9L),
                BotParcelSeed("bot_p_kyoto_1", "bot_l_kyoto_1", "Kyoto Gion", 35.0037, 135.7785, 480.0, 480.0, 1.95, 5L, listForSale = true, listingPriceMultiplier = 1.12),
                BotParcelSeed("bot_p_osaka_1", null, "Osaka Namba", 34.6660, 135.5003, 540.0, 500.0, 1.90, 4L)
            )
        ),
        BotProfileSeed(
            uid = "bot_alex_mercer",
            username = "AlexMercer",
            startingBalanceW = 1790.0,
            parcels = listOf(
                BotParcelSeed("bot_p_nyc_1", null, "New York Midtown", 40.7549, -73.9840, 620.0, 620.0, 2.65, 7L),
                BotParcelSeed("bot_p_miami_1", "bot_l_miami_1", "Miami Beach", 25.7907, -80.1300, 560.0, 460.0, 1.95, 3L, listForSale = true, listingPriceMultiplier = 1.00),
                BotParcelSeed("bot_p_chicago_1", null, "Chicago Loop", 41.8837, -87.6324, 520.0, 520.0, 2.00, 3L)
            )
        ),
        BotProfileSeed(
            uid = "bot_sofia_sol",
            username = "SofiaSol",
            startingBalanceW = 1120.0,
            parcels = listOf(
                BotParcelSeed("bot_p_madrid_1", null, "Madrid Sol", 40.4168, -3.7038, 560.0, 540.0, 2.10, 4L),
                BotParcelSeed("bot_p_barcelona_1", "bot_l_barcelona_1", "Barcelona Eixample", 41.3917, 2.1649, 520.0, 500.0, 2.05, 3L, listForSale = true, listingPriceMultiplier = 0.98)
            )
        ),
        BotProfileSeed(
            uid = "bot_liam_nord",
            username = "LiamNord",
            startingBalanceW = 1610.0,
            parcels = listOf(
                BotParcelSeed("bot_p_berlin_1", null, "Berlin Mitte", 52.5200, 13.4050, 600.0, 540.0, 2.15, 5L),
                BotParcelSeed("bot_p_zurich_1", "bot_l_zurich_1", "Zürich Paradeplatz", 47.3697, 8.5387, 460.0, 440.0, 2.25, 4L, listForSale = true, listingPriceMultiplier = 1.08),
                BotParcelSeed("bot_p_munich_1", null, "München Marienplatz", 48.1374, 11.5755, 500.0, 480.0, 1.85, 2L)
            )
        ),
        BotProfileSeed(
            uid = "bot_amira_gold",
            username = "AmiraGold",
            startingBalanceW = 2400.0,
            parcels = listOf(
                BotParcelSeed("bot_p_dubai_1", null, "Dubai Downtown", 25.1972, 55.2744, 680.0, 620.0, 2.45, 10L),
                BotParcelSeed("bot_p_istanbul_1", "bot_l_istanbul_1", "Istanbul Sultanahmet", 41.0054, 28.9768, 520.0, 480.0, 1.85, 3L, listForSale = true, listingPriceMultiplier = 0.94),
                BotParcelSeed("bot_p_cairo_1", null, "Cairo Zamalek", 30.0609, 31.2197, 500.0, 450.0, 1.55, 2L)
            )
        ),
        BotProfileSeed(
            uid = "bot_matteo_terra",
            username = "MatteoTerra",
            startingBalanceW = 980.0,
            parcels = listOf(
                BotParcelSeed("bot_p_bologna_1", "bot_l_bologna_1", "Bologna Piazza Maggiore", 44.4938, 11.3426, 460.0, 420.0, 1.65, 2L, listForSale = true, listingPriceMultiplier = 0.90),
                BotParcelSeed("bot_p_palermo_1", null, "Palermo Teatro Massimo", 38.1203, 13.3572, 480.0, 440.0, 1.50, 1L)
            )
        )
    )

    val expansionSpots: List<BotExpansionSpot> = listOf(
        BotExpansionSpot("spot_lisbon", "Lisboa Baixa", 38.7117, -9.1367, 480.0, 460.0, 1.75),
        BotExpansionSpot("spot_amsterdam", "Amsterdam Centrum", 52.3731, 4.8922, 480.0, 450.0, 2.05),
        BotExpansionSpot("spot_vienna", "Wien Innere Stadt", 48.2082, 16.3738, 500.0, 460.0, 1.95),
        BotExpansionSpot("spot_prague", "Praha Staré Město", 50.0875, 14.4213, 480.0, 440.0, 1.75),
        BotExpansionSpot("spot_sydney", "Sydney Harbour", -33.8568, 151.2153, 540.0, 480.0, 2.20),
        BotExpansionSpot("spot_singapore", "Singapore Marina Bay", 1.2834, 103.8607, 560.0, 500.0, 2.35),
        BotExpansionSpot("spot_seoul", "Seoul Gangnam", 37.4979, 127.0276, 560.0, 520.0, 2.20),
        BotExpansionSpot("spot_toronto", "Toronto Harbourfront", 43.6387, -79.3816, 520.0, 480.0, 1.95),
        BotExpansionSpot("spot_athens", "Athina Syntagma", 37.9755, 23.7348, 460.0, 440.0, 1.65),
        BotExpansionSpot("spot_verona", "Verona Arena", 45.4390, 10.9944, 440.0, 420.0, 1.60),
        BotExpansionSpot("spot_genova", "Genova Porto Antico", 44.4090, 8.9280, 460.0, 420.0, 1.55),
        BotExpansionSpot("spot_copenhagen", "København Nyhavn", 55.6798, 12.5912, 480.0, 440.0, 1.90)
    )
}
