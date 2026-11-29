package com.example.core.bots

import com.example.core.economy.EconomyConfig
import com.example.core.geo.GeoMath
import com.example.core.geo.OsmPlaceSignal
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
    val listingPriceMultiplier: Double = 1.05,
    val nearbyPoiCount: Int = 8,
    val commercialPoiCount: Int = 3,
    val tourismPoiCount: Int = 2,
    val transitHubCount: Int = 1,
    val elevationMeters: Double = 45.0,
    val isCoastal: Boolean = false,
    val settlementType: String = "town"
) {
    fun buildGeometry(): ParcelGeometry = GeoMath.buildParcelFromCenterAndDimensions(
        centerLat = centerLat,
        centerLng = centerLng,
        widthMeters = widthMeters,
        heightMeters = heightMeters
    )

    fun toPlaceSignal(): OsmPlaceSignal = OsmPlaceSignal(
        displayName = locationName,
        shortName = locationName,
        category = if (settlementType == "city") "place" else "boundary",
        type = settlementType,
        placeRank = when (settlementType) {
            "city" -> 16
            "town" -> 18
            else -> 20
        },
        importance = ((geoMultiplier - 0.85) / 2.2).coerceIn(0.18, 0.94),
        isCoastal = isCoastal,
        settlementType = settlementType,
        dataSource = "Google Maps",
        googlePlaceTypes = buildList {
            add("locality")
            if (commercialPoiCount >= 4) add("shopping_mall")
            if (transitHubCount >= 2) add("transit_station")
            if (tourismPoiCount >= 3) add("tourist_attraction")
        },
        googleLocationType = "ROOFTOP",
        nearbyPoiCount = nearbyPoiCount,
        nearbyTotalRatings = (nearbyPoiCount * 145).coerceAtLeast(35),
        nearbyAvgRating = if (tourismPoiCount >= 3) 4.5 else 4.2,
        transitHubCount = transitHubCount,
        commercialPoiCount = commercialPoiCount,
        tourismPoiCount = tourismPoiCount,
        elevationMeters = elevationMeters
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
    val geoMultiplier: Double,
    val nearbyPoiCount: Int = 10,
    val commercialPoiCount: Int = 4,
    val tourismPoiCount: Int = 2,
    val transitHubCount: Int = 2,
    val elevationMeters: Double = 35.0,
    val isCoastal: Boolean = false,
    val settlementType: String = "city"
) {
    fun buildGeometry(): ParcelGeometry = GeoMath.buildParcelFromCenterAndDimensions(
        centerLat = centerLat,
        centerLng = centerLng,
        widthMeters = widthMeters,
        heightMeters = heightMeters
    )

    fun toPlaceSignal(): OsmPlaceSignal = OsmPlaceSignal(
        displayName = locationName,
        shortName = locationName,
        category = "place",
        type = settlementType,
        placeRank = if (settlementType == "city") 16 else 18,
        importance = ((geoMultiplier - 0.90) / 2.1).coerceIn(0.25, 0.90),
        isCoastal = isCoastal,
        settlementType = settlementType,
        dataSource = "Google Maps",
        googlePlaceTypes = listOf("locality", "point_of_interest"),
        googleLocationType = "GEOMETRIC_CENTER",
        nearbyPoiCount = nearbyPoiCount,
        nearbyTotalRatings = nearbyPoiCount * 130,
        nearbyAvgRating = 4.3,
        transitHubCount = transitHubCount,
        commercialPoiCount = commercialPoiCount,
        tourismPoiCount = tourismPoiCount,
        elevationMeters = elevationMeters
    )
}

object BotSimulation {

    val bots: List<BotProfileSeed> = listOf(
        // 1..10 Core veterans (1-2 moderate territories each)
        BotProfileSeed(
            uid = "bot_marco_94",
            username = "MarcoV_94",
            startingBalanceW = 1420.0,
            parcels = listOf(
                BotParcelSeed("bot_p_roma_1", "bot_l_roma_1", "Roma Centro", 41.9028, 12.4964, 620.0, 520.0, 2.35, 5L, listForSale = true, listingPriceMultiplier = 1.12, nearbyPoiCount = 19, commercialPoiCount = 8, tourismPoiCount = 7, transitHubCount = 4, elevationMeters = 37.0, settlementType = "city"),
                BotParcelSeed("bot_p_napoli_1", null, "Napoli Porto", 40.8401, 14.2528, 560.0, 480.0, 1.95, 3L, nearbyPoiCount = 16, commercialPoiCount = 6, tourismPoiCount = 5, transitHubCount = 3, elevationMeters = 14.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_elena_sky",
            username = "ElenaSky",
            startingBalanceW = 1860.0,
            parcels = listOf(
                BotParcelSeed("bot_p_milano_1", null, "Milano Duomo", 45.4642, 9.1900, 600.0, 560.0, 2.45, 7L, nearbyPoiCount = 20, commercialPoiCount = 10, tourismPoiCount = 6, transitHubCount = 5, elevationMeters = 122.0, settlementType = "city"),
                BotParcelSeed("bot_p_venezia_1", "bot_l_venezia_1", "Venezia San Marco", 45.4342, 12.3388, 480.0, 440.0, 2.25, 4L, listForSale = true, listingPriceMultiplier = 1.08, nearbyPoiCount = 18, commercialPoiCount = 6, tourismPoiCount = 8, transitHubCount = 2, elevationMeters = 2.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_lucas_nova",
            username = "LucasNova",
            startingBalanceW = 1340.0,
            parcels = listOf(
                BotParcelSeed("bot_p_paris_1", null, "Paris Louvre", 48.8606, 2.3376, 580.0, 500.0, 2.65, 6L, nearbyPoiCount = 20, commercialPoiCount = 9, tourismPoiCount = 8, transitHubCount = 5, elevationMeters = 35.0, settlementType = "city"),
                BotParcelSeed("bot_p_lyon_1", "bot_l_lyon_1", "Lyon Presqu'île", 45.7640, 4.8357, 480.0, 480.0, 1.75, 2L, listForSale = true, listingPriceMultiplier = 0.96, nearbyPoiCount = 14, commercialPoiCount = 6, tourismPoiCount = 3, transitHubCount = 3, elevationMeters = 173.0, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_sophia_apex",
            username = "SophiaApex",
            startingBalanceW = 2080.0,
            parcels = listOf(
                BotParcelSeed("bot_p_london_1", null, "London Westminster", 51.5007, -0.1246, 620.0, 560.0, 2.75, 8L, nearbyPoiCount = 20, commercialPoiCount = 9, tourismPoiCount = 8, transitHubCount = 6, elevationMeters = 11.0, settlementType = "city"),
                BotParcelSeed("bot_p_manchester_1", "bot_l_manchester_1", "Manchester Deansgate", 53.4794, -2.2451, 500.0, 460.0, 1.70, 2L, listForSale = true, listingPriceMultiplier = 0.93, nearbyPoiCount = 15, commercialPoiCount = 7, tourismPoiCount = 2, transitHubCount = 3, elevationMeters = 38.0, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_kenji_tk",
            username = "KenjiTakahashi",
            startingBalanceW = 2520.0,
            parcels = listOf(
                BotParcelSeed("bot_p_tokyo_1", null, "Tokyo Shibuya", 35.6595, 139.7004, 600.0, 600.0, 2.85, 9L, nearbyPoiCount = 20, commercialPoiCount = 12, tourismPoiCount = 6, transitHubCount = 6, elevationMeters = 28.0, settlementType = "city"),
                BotParcelSeed("bot_p_kyoto_1", "bot_l_kyoto_1", "Kyoto Gion", 35.0037, 135.7785, 480.0, 460.0, 2.05, 5L, listForSale = true, listingPriceMultiplier = 1.14, nearbyPoiCount = 17, commercialPoiCount = 5, tourismPoiCount = 8, transitHubCount = 2, elevationMeters = 52.0, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_alex_mercer",
            username = "AlexMercer",
            startingBalanceW = 1760.0,
            parcels = listOf(
                BotParcelSeed("bot_p_nyc_1", null, "New York Midtown", 40.7549, -73.9840, 600.0, 580.0, 2.95, 7L, nearbyPoiCount = 20, commercialPoiCount = 11, tourismPoiCount = 7, transitHubCount = 6, elevationMeters = 18.0, settlementType = "city"),
                BotParcelSeed("bot_p_miami_1", "bot_l_miami_1", "Miami Beach", 25.7907, -80.1300, 540.0, 450.0, 2.05, 3L, listForSale = true, listingPriceMultiplier = 1.02, nearbyPoiCount = 16, commercialPoiCount = 7, tourismPoiCount = 6, transitHubCount = 2, elevationMeters = 3.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_sofia_sol",
            username = "SofiaSol",
            startingBalanceW = 1150.0,
            parcels = listOf(
                BotParcelSeed("bot_p_madrid_1", null, "Madrid Sol", 40.4168, -3.7038, 540.0, 520.0, 2.15, 4L, nearbyPoiCount = 19, commercialPoiCount = 9, tourismPoiCount = 6, transitHubCount = 5, elevationMeters = 655.0, settlementType = "city"),
                BotParcelSeed("bot_p_barcelona_1", "bot_l_barcelona_1", "Barcelona Eixample", 41.3917, 2.1649, 500.0, 480.0, 2.15, 3L, listForSale = true, listingPriceMultiplier = 0.99, nearbyPoiCount = 18, commercialPoiCount = 8, tourismPoiCount = 6, transitHubCount = 4, elevationMeters = 24.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_liam_nord",
            username = "LiamNord",
            startingBalanceW = 1580.0,
            parcels = listOf(
                BotParcelSeed("bot_p_berlin_1", null, "Berlin Mitte", 52.5200, 13.4050, 580.0, 520.0, 2.20, 5L, nearbyPoiCount = 19, commercialPoiCount = 8, tourismPoiCount = 6, transitHubCount = 5, elevationMeters = 36.0, settlementType = "city"),
                BotParcelSeed("bot_p_zurich_1", "bot_l_zurich_1", "Zürich Paradeplatz", 47.3697, 8.5387, 450.0, 430.0, 2.45, 4L, listForSale = true, listingPriceMultiplier = 1.09, nearbyPoiCount = 17, commercialPoiCount = 9, tourismPoiCount = 4, transitHubCount = 4, elevationMeters = 410.0, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_amira_gold",
            username = "AmiraGold",
            startingBalanceW = 2320.0,
            parcels = listOf(
                BotParcelSeed("bot_p_dubai_1", null, "Dubai Downtown", 25.1972, 55.2744, 620.0, 580.0, 2.60, 10L, nearbyPoiCount = 20, commercialPoiCount = 11, tourismPoiCount = 8, transitHubCount = 3, elevationMeters = 8.0, isCoastal = true, settlementType = "city"),
                BotParcelSeed("bot_p_istanbul_1", "bot_l_istanbul_1", "Istanbul Sultanahmet", 41.0054, 28.9768, 500.0, 460.0, 1.95, 3L, listForSale = true, listingPriceMultiplier = 0.95, nearbyPoiCount = 18, commercialPoiCount = 7, tourismPoiCount = 8, transitHubCount = 3, elevationMeters = 32.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_matteo_terra",
            username = "MatteoTerra",
            startingBalanceW = 980.0,
            parcels = listOf(
                BotParcelSeed("bot_p_bologna_1", "bot_l_bologna_1", "Bologna Piazza Maggiore", 44.4938, 11.3426, 460.0, 420.0, 1.85, 3L, listForSale = true, listingPriceMultiplier = 0.91, nearbyPoiCount = 16, commercialPoiCount = 7, tourismPoiCount = 5, transitHubCount = 2, elevationMeters = 54.0, settlementType = "city"),
                BotParcelSeed("bot_p_palermo_1", null, "Palermo Teatro Massimo", 38.1203, 13.3572, 460.0, 440.0, 1.65, 2L, nearbyPoiCount = 14, commercialPoiCount = 5, tourismPoiCount = 5, transitHubCount = 2, elevationMeters = 19.0, isCoastal = true, settlementType = "city")
            )
        ),
        // 11..28 Expanded community of low-activity regional & global strategists
        BotProfileSeed(
            uid = "bot_chiara_fiori",
            username = "ChiaraFiori",
            startingBalanceW = 1240.0,
            parcels = listOf(
                BotParcelSeed("bot_p_firenze_1", null, "Firenze Ponte Vecchio", 43.7680, 11.2531, 450.0, 440.0, 2.15, 4L, nearbyPoiCount = 19, commercialPoiCount = 7, tourismPoiCount = 8, transitHubCount = 2, elevationMeters = 50.0, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_lorenzo_alp",
            username = "LorenzoAlp",
            startingBalanceW = 1090.0,
            parcels = listOf(
                BotParcelSeed("bot_p_torino_1", null, "Torino Mole", 45.0692, 7.6932, 520.0, 500.0, 1.85, 3L, nearbyPoiCount = 15, commercialPoiCount = 6, tourismPoiCount = 4, transitHubCount = 3, elevationMeters = 239.0, settlementType = "city"),
                BotParcelSeed("bot_p_aosta_1", null, "Courmayeur Monte Bianco", 45.7969, 6.9689, 440.0, 420.0, 1.15, 1L, nearbyPoiCount = 6, commercialPoiCount = 2, tourismPoiCount = 4, transitHubCount = 1, elevationMeters = 1224.0, settlementType = "village")
            )
        ),
        BotProfileSeed(
            uid = "bot_giulia_mare",
            username = "GiuliaMare",
            startingBalanceW = 1180.0,
            parcels = listOf(
                BotParcelSeed("bot_p_nice_1", null, "Nice Promenade", 43.6951, 7.2655, 540.0, 420.0, 1.90, 3L, nearbyPoiCount = 16, commercialPoiCount = 6, tourismPoiCount = 6, transitHubCount = 2, elevationMeters = 6.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_daniele_adri",
            username = "DanieleAdri",
            startingBalanceW = 940.0,
            parcels = listOf(
                BotParcelSeed("bot_p_bari_1", "bot_l_bari_1", "Bari Lungomare", 41.1259, 16.8719, 480.0, 440.0, 1.65, 2L, listForSale = true, listingPriceMultiplier = 0.94, nearbyPoiCount = 13, commercialPoiCount = 5, tourismPoiCount = 3, transitHubCount = 2, elevationMeters = 5.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_federica_etna",
            username = "FedericaEtna",
            startingBalanceW = 870.0,
            parcels = listOf(
                BotParcelSeed("bot_p_catania_1", null, "Catania Via Etnea", 37.5079, 15.0830, 460.0, 440.0, 1.60, 2L, nearbyPoiCount = 13, commercialPoiCount = 6, tourismPoiCount = 4, transitHubCount = 2, elevationMeters = 42.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_conor_emerald",
            username = "ConorEmerald",
            startingBalanceW = 1310.0,
            parcels = listOf(
                BotParcelSeed("bot_p_dublin_1", null, "Dublin Temple Bar", 53.3455, -6.2644, 480.0, 450.0, 1.85, 4L, nearbyPoiCount = 17, commercialPoiCount = 7, tourismPoiCount = 5, transitHubCount = 3, elevationMeters = 12.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_sakura_west",
            username = "SakuraWest",
            startingBalanceW = 1490.0,
            parcels = listOf(
                BotParcelSeed("bot_p_osaka_1", null, "Osaka Namba", 34.6660, 135.5003, 520.0, 480.0, 2.05, 4L, nearbyPoiCount = 19, commercialPoiCount = 10, tourismPoiCount = 5, transitHubCount = 5, elevationMeters = 7.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_noah_wind",
            username = "NoahWind",
            startingBalanceW = 1380.0,
            parcels = listOf(
                BotParcelSeed("bot_p_chicago_1", null, "Chicago Loop", 41.8837, -87.6324, 500.0, 500.0, 2.15, 3L, nearbyPoiCount = 18, commercialPoiCount = 9, tourismPoiCount = 5, transitHubCount = 5, elevationMeters = 181.0, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_lukas_bavaria",
            username = "LukasBavaria",
            startingBalanceW = 1290.0,
            parcels = listOf(
                BotParcelSeed("bot_p_munich_1", null, "München Marienplatz", 48.1374, 11.5755, 480.0, 460.0, 1.95, 3L, nearbyPoiCount = 18, commercialPoiCount = 8, tourismPoiCount = 5, transitHubCount = 4, elevationMeters = 519.0, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_layla_nile",
            username = "LaylaNile",
            startingBalanceW = 1040.0,
            parcels = listOf(
                BotParcelSeed("bot_p_cairo_1", "bot_l_cairo_1", "Cairo Zamalek", 30.0609, 31.2197, 480.0, 440.0, 1.75, 2L, listForSale = true, listingPriceMultiplier = 0.97, nearbyPoiCount = 15, commercialPoiCount = 6, tourismPoiCount = 5, transitHubCount = 2, elevationMeters = 23.0, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_maya_bay",
            username = "MayaBay",
            startingBalanceW = 1910.0,
            parcels = listOf(
                BotParcelSeed("bot_p_sf_1", null, "San Francisco Embarcadero", 37.7955, -122.3937, 520.0, 460.0, 2.55, 5L, nearbyPoiCount = 18, commercialPoiCount = 8, tourismPoiCount = 6, transitHubCount = 4, elevationMeters = 5.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_minho_han",
            username = "MinhoHan",
            startingBalanceW = 1670.0,
            parcels = listOf(
                BotParcelSeed("bot_p_myeongdong_1", "bot_l_myeongdong_1", "Seoul Myeongdong", 37.5636, 126.9826, 500.0, 480.0, 2.40, 4L, listForSale = true, listingPriceMultiplier = 1.06, nearbyPoiCount = 20, commercialPoiCount = 11, tourismPoiCount = 6, transitHubCount = 5, elevationMeters = 38.0, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_rafael_rio",
            username = "RafaelRio",
            startingBalanceW = 1190.0,
            parcels = listOf(
                BotParcelSeed("bot_p_saopaulo_1", null, "São Paulo Paulista", -23.5614, -46.6559, 540.0, 480.0, 2.10, 3L, nearbyPoiCount = 18, commercialPoiCount = 9, tourismPoiCount = 4, transitHubCount = 4, elevationMeters = 815.0, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_claire_sydney",
            username = "ClaireHarbour",
            startingBalanceW = 1540.0,
            parcels = listOf(
                BotParcelSeed("bot_p_bondi_1", null, "Sydney Bondi Beach", -33.8915, 151.2767, 480.0, 430.0, 2.05, 3L, nearbyPoiCount = 15, commercialPoiCount = 5, tourismPoiCount = 7, transitHubCount = 2, elevationMeters = 9.0, isCoastal = true, settlementType = "town")
            )
        ),
        BotProfileSeed(
            uid = "bot_soren_fjord",
            username = "SorenFjord",
            startingBalanceW = 1260.0,
            parcels = listOf(
                BotParcelSeed("bot_p_oslo_1", "bot_l_oslo_1", "Oslo Aker Brygge", 59.9106, 10.7277, 470.0, 440.0, 1.85, 2L, listForSale = true, listingPriceMultiplier = 0.99, nearbyPoiCount = 14, commercialPoiCount = 6, tourismPoiCount = 4, transitHubCount = 3, elevationMeters = 6.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_ines_tejo",
            username = "InesTejo",
            startingBalanceW = 1110.0,
            parcels = listOf(
                BotParcelSeed("bot_p_porto_1", null, "Porto Ribeira", 41.1406, -8.6130, 460.0, 420.0, 1.75, 2L, nearbyPoiCount = 15, commercialPoiCount = 5, tourismPoiCount = 6, transitHubCount = 2, elevationMeters = 28.0, isCoastal = true, settlementType = "city")
            )
        ),
        BotProfileSeed(
            uid = "bot_tomas_delta",
            username = "TomasDelta",
            startingBalanceW = 910.0,
            parcels = listOf(
                BotParcelSeed("bot_p_padova_1", null, "Padova Prato della Valle", 45.3986, 11.8764, 440.0, 420.0, 1.65, 2L, nearbyPoiCount = 13, commercialPoiCount = 5, tourismPoiCount = 4, transitHubCount = 2, elevationMeters = 12.0, settlementType = "town")
            )
        ),
        BotProfileSeed(
            uid = "bot_alessia_sard",
            username = "AlessiaSard",
            startingBalanceW = 990.0,
            parcels = listOf(
                BotParcelSeed("bot_p_cagliari_1", null, "Cagliari Marina", 39.2145, 9.1128, 460.0, 430.0, 1.65, 2L, nearbyPoiCount = 13, commercialPoiCount = 5, tourismPoiCount = 4, transitHubCount = 2, elevationMeters = 11.0, isCoastal = true, settlementType = "city")
            )
        )
    )

    val expansionSpots: List<BotExpansionSpot> = listOf(
        BotExpansionSpot("spot_lisbon", "Lisboa Baixa", 38.7117, -9.1367, 480.0, 460.0, 1.85, 17, 7, 6, 3, 18.0, true, "city"),
        BotExpansionSpot("spot_amsterdam", "Amsterdam Centrum", 52.3731, 4.8922, 480.0, 450.0, 2.20, 19, 9, 7, 4, 2.0, true, "city"),
        BotExpansionSpot("spot_vienna", "Wien Innere Stadt", 48.2082, 16.3738, 500.0, 460.0, 2.05, 18, 8, 7, 4, 171.0, false, "city"),
        BotExpansionSpot("spot_prague", "Praha Staré Město", 50.0875, 14.4213, 480.0, 440.0, 1.85, 17, 7, 7, 3, 195.0, false, "city"),
        BotExpansionSpot("spot_sydney", "Sydney Harbour", -33.8568, 151.2153, 520.0, 460.0, 2.25, 18, 7, 8, 4, 10.0, true, "city"),
        BotExpansionSpot("spot_singapore", "Singapore Marina Bay", 1.2834, 103.8607, 540.0, 480.0, 2.65, 20, 10, 8, 5, 5.0, true, "city"),
        BotExpansionSpot("spot_seoul", "Seoul Gangnam", 37.4979, 127.0276, 540.0, 500.0, 2.35, 20, 11, 4, 5, 25.0, false, "city"),
        BotExpansionSpot("spot_toronto", "Toronto Harbourfront", 43.6387, -79.3816, 500.0, 460.0, 2.05, 17, 8, 5, 4, 78.0, false, "city"),
        BotExpansionSpot("spot_athens", "Athina Syntagma", 37.9755, 23.7348, 460.0, 440.0, 1.75, 16, 6, 7, 3, 74.0, false, "city"),
        BotExpansionSpot("spot_verona", "Verona Arena", 45.4390, 10.9944, 440.0, 420.0, 1.75, 15, 6, 6, 2, 59.0, false, "town"),
        BotExpansionSpot("spot_genova", "Genova Porto Antico", 44.4090, 8.9280, 460.0, 420.0, 1.70, 15, 6, 5, 3, 8.0, true, "city"),
        BotExpansionSpot("spot_copenhagen", "København Nyhavn", 55.6798, 12.5912, 480.0, 440.0, 2.00, 16, 7, 6, 3, 4.0, true, "city")
    )

    data class BotCityHub(
        val city: String,
        val centerLat: Double,
        val centerLng: Double,
        val geoMultiplier: Double,
        val districts: List<String>,
        val avgElevationMeters: Double = 45.0,
        val isCoastal: Boolean = false
    )

    val cityHubs: List<BotCityHub> = listOf(
        BotCityHub("Roma", 41.9028, 12.4964, 2.15, listOf("Trastevere", "Prati", "Testaccio", "Parioli", "EUR"), 35.0, false),
        BotCityHub("Milano", 45.4642, 9.1900, 2.25, listOf("Brera", "Navigli", "Isola", "Porta Romana", "CityLife"), 120.0, false),
        BotCityHub("Napoli", 40.8518, 14.2681, 1.85, listOf("Chiaia", "Vomero", "Posillipo", "Centro", "Bagnoli"), 25.0, true),
        BotCityHub("Torino", 45.0703, 7.6869, 1.80, listOf("Crocetta", "San Salvario", "Quadrilatero", "Vanchiglia"), 240.0, false),
        BotCityHub("Firenze", 43.7696, 11.2558, 2.00, listOf("Oltrarno", "Santa Croce", "San Lorenzo", "Campo di Marte"), 50.0, false),
        BotCityHub("Bologna", 44.4949, 11.3426, 1.75, listOf("Santo Stefano", "Bolognina", "Saragozza", "Murri"), 54.0, false),
        BotCityHub("Venezia", 45.4408, 12.3155, 2.15, listOf("Dorsoduro", "Cannaregio", "Castello", "Mestre"), 2.0, true),
        BotCityHub("Palermo", 38.1157, 13.3615, 1.60, listOf("Politeama", "Kalsa", "Mondello", "Libertà"), 18.0, true),
        BotCityHub("Bari", 41.1171, 16.8719, 1.55, listOf("Murat", "Bari Vecchia", "Poggiofranco", "Carrassi"), 8.0, true),
        BotCityHub("Catania", 37.5079, 15.0830, 1.55, listOf("Via Etnea", "Ognina", "Borgo", "San Berillo"), 40.0, true),
        BotCityHub("Paris", 48.8566, 2.3522, 2.50, listOf("Le Marais", "Montmartre", "Saint-Germain", "La Défense", "Bastille"), 35.0, false),
        BotCityHub("London", 51.5074, -0.1278, 2.55, listOf("Soho", "Camden", "Canary Wharf", "Kensington", "Shoreditch"), 14.0, false),
        BotCityHub("Madrid", 40.4168, -3.7038, 2.05, listOf("Salamanca", "Malasaña", "Retiro", "Chamberí"), 650.0, false),
        BotCityHub("Barcelona", 41.3874, 2.1686, 2.10, listOf("Gràcia", "Barceloneta", "Born", "Sarrià"), 25.0, true),
        BotCityHub("Berlin", 52.5200, 13.4050, 2.15, listOf("Kreuzberg", "Charlottenburg", "Prenzlauer Berg", "Friedrichshain"), 36.0, false),
        BotCityHub("München", 48.1351, 11.5820, 1.95, listOf("Schwabing", "Glockenbach", "Maxvorstadt", "Haidhausen"), 520.0, false),
        BotCityHub("Wien", 48.2082, 16.3738, 1.95, listOf("Neubau", "Leopoldstadt", "Mariahilf", "Landstraße"), 175.0, false),
        BotCityHub("Amsterdam", 52.3676, 4.9041, 2.10, listOf("Jordaan", "De Pijp", "Zuidas", "Oud-West"), 2.0, true),
        BotCityHub("Zürich", 47.3769, 8.5417, 2.30, listOf("Seefeld", "Enge", "Niederdorf", "Oerlikon"), 410.0, false),
        BotCityHub("Stockholm", 59.3293, 18.0686, 2.00, listOf("Södermalm", "Östermalm", "Gamla Stan", "Vasastan"), 18.0, true),
        BotCityHub("Tokyo", 35.6762, 139.6503, 2.65, listOf("Shinjuku", "Ginza", "Roppongi", "Akihabara", "Asakusa"), 30.0, true),
        BotCityHub("Osaka", 34.6937, 135.5023, 2.00, listOf("Umeda", "Tennoji", "Shinsekai", "Kitahama"), 10.0, true),
        BotCityHub("Seoul", 37.5665, 126.9780, 2.25, listOf("Hongdae", "Itaewon", "Jongno", "Yeouido"), 38.0, false),
        BotCityHub("Singapore", 1.3521, 103.8198, 2.45, listOf("Orchard", "Clarke Quay", "Tanjong Pagar", "Bugis"), 12.0, true),
        BotCityHub("Sydney", -33.8688, 151.2093, 2.15, listOf("Surry Hills", "Bondi", "Barangaroo", "Manly"), 20.0, true),
        BotCityHub("New York", 40.7128, -74.0060, 2.65, listOf("SoHo", "Brooklyn Heights", "Upper East", "Chelsea", "Williamsburg"), 15.0, true),
        BotCityHub("Miami", 25.7617, -80.1918, 2.00, listOf("Brickell", "Wynwood", "Coral Gables", "Coconut Grove"), 4.0, true),
        BotCityHub("Chicago", 41.8781, -87.6298, 2.05, listOf("River North", "West Loop", "Lincoln Park", "Hyde Park"), 181.0, false),
        BotCityHub("San Francisco", 37.7749, -122.4194, 2.45, listOf("Mission", "SoMa", "Marina", "Pacific Heights"), 35.0, true),
        BotCityHub("Toronto", 43.6532, -79.3832, 2.00, listOf("Yorkville", "Distillery", "Liberty Village", "Annex"), 85.0, false),
        BotCityHub("Dubai", 25.2048, 55.2708, 2.40, listOf("Marina", "Jumeirah", "DIFC", "Palm West"), 8.0, true),
        BotCityHub("Istanbul", 41.0082, 28.9784, 1.85, listOf("Kadıköy", "Beşiktaş", "Nişantaşı", "Karaköy"), 35.0, true)
    )

    fun findAvailableNewSpot(
        existingGeoms: List<ParcelGeometry>,
        claimedSpotIds: Set<String> = emptySet(),
        random: kotlin.random.Random = kotlin.random.Random.Default
    ): BotExpansionSpot? {
        val curated = expansionSpots.firstOrNull { spot ->
            "bot_p_${spot.spotId}" !in claimedSpotIds &&
                existingGeoms.none { GeoMath.overlaps(spot.buildGeometry(), it) }
        }
        if (curated != null) return curated

        val hubsShuffled = cityHubs.shuffled(random)
        for (attempt in 0 until 120) {
            val hub = hubsShuffled[attempt % hubsShuffled.size]
            val ringStep = 1 + (attempt / hubsShuffled.size)
            val angle = random.nextDouble(0.0, kotlin.math.PI * 2.0)
            val radiusDeg = 0.015 + ringStep * 0.018 + random.nextDouble(0.0, 0.012)
            val lat = (hub.centerLat + kotlin.math.sin(angle) * radiusDeg).coerceIn(-80.0, 80.0)
            val lng = (hub.centerLng + kotlin.math.cos(angle) * radiusDeg).coerceIn(-179.0, 179.0)
            val widthM = random.nextInt(380, 620).toDouble()
            val heightM = random.nextInt(360, 580).toDouble()
            val candidateGeom = GeoMath.buildParcelFromCenterAndDimensions(lat, lng, widthM, heightM)
            val areaSqM = GeoMath.computeGeodesicAreaSqMeters(candidateGeom)
            if (areaSqM !in EconomyConfig.MIN_PARCEL_AREA_SQM..EconomyConfig.MAX_PARCEL_AREA_SQM) continue
            if (existingGeoms.none { GeoMath.overlaps(candidateGeom, it) }) {
                val district = hub.districts[random.nextInt(hub.districts.size)]
                val idSuffix = "${attempt}_${random.nextInt(1000, 9999)}"
                val poiBase = random.nextInt(9, 19)
                return BotExpansionSpot(
                    spotId = "dyn_$idSuffix",
                    locationName = "${hub.city} $district",
                    centerLat = lat,
                    centerLng = lng,
                    widthMeters = widthM,
                    heightMeters = heightM,
                    geoMultiplier = hub.geoMultiplier,
                    nearbyPoiCount = poiBase,
                    commercialPoiCount = (poiBase / 2).coerceIn(2, 10),
                    tourismPoiCount = random.nextInt(1, 6),
                    transitHubCount = random.nextInt(1, 5),
                    elevationMeters = hub.avgElevationMeters,
                    isCoastal = hub.isCoastal,
                    settlementType = "city"
                )
            }
        }
        return null
    }

    val coreVeteranBotUids: Set<String> = setOf(
        "bot_marco_94", "bot_elena_sky", "bot_lucas_nova", "bot_sophia_apex",
        "bot_kenji_tk", "bot_alex_mercer", "bot_sofia_sol", "bot_liam_nord",
        "bot_amira_gold", "bot_matteo_terra"
    )

    data class DailyBotCandidate(
        val uid: String,
        val username: String,
        val startingBalanceW: Double,
        val preferredRegion: String
    )

    val candidateDailyBots: List<DailyBotCandidate> = listOf(
        DailyBotCandidate("bot_pietro_vr", "PietroVerona", 1120.0, "Verona"),
        DailyBotCandidate("bot_camilla_alp", "CamillaAlpi", 1250.0, "Aosta"),
        DailyBotCandidate("bot_niko_ath", "NikoAthens", 1080.0, "Athens"),
        DailyBotCandidate("bot_zara_sg", "ZaraSingapore", 1750.0, "Singapore"),
        DailyBotCandidate("bot_leo_melb", "LeoMelbourne", 1430.0, "Melbourne"),
        DailyBotCandidate("bot_hana_seo", "HanaSeoul", 1520.0, "Seoul"),
        DailyBotCandidate("bot_viktor_prg", "ViktorPrague", 1190.0, "Prague"),
        DailyBotCandidate("bot_astrid_cph", "AstridNordic", 1360.0, "Copenhagen"),
        DailyBotCandidate("bot_liam_van", "LiamPacific", 1400.0, "Vancouver"),
        DailyBotCandidate("bot_kaito_kyoto", "KaitoKyoto", 1600.0, "Kyoto"),
        DailyBotCandidate("bot_chloe_mtl", "ChloeMontreal", 1280.0, "Montreal"),
        DailyBotCandidate("bot_mateo_lima", "MateoAndes", 1050.0, "Lima"),
        DailyBotCandidate("bot_sari_jkt", "SariJakarta", 1180.0, "Jakarta"),
        DailyBotCandidate("bot_fatima_casa", "FatimaAtlas", 1140.0, "Casablanca"),
        DailyBotCandidate("bot_enzo_modena", "EnzoModena", 1220.0, "Modena"),
        DailyBotCandidate("bot_beatrice_lucca", "BeatriceLucca", 1160.0, "Lucca"),
        DailyBotCandidate("bot_gianni_como", "GianniComo", 1340.0, "Como"),
        DailyBotCandidate("bot_simone_siena", "SimoneSiena", 1190.0, "Siena"),
        DailyBotCandidate("bot_martina_elba", "MartinaElba", 1090.0, "Elba"),
        DailyBotCandidate("bot_clara_vienna", "ClaraDanube", 1380.0, "Vienna"),
        DailyBotCandidate("bot_lars_bergen", "LarsBergen", 1290.0, "Bergen"),
        DailyBotCandidate("bot_hugo_lyon", "HugoRhone", 1210.0, "Lyon"),
        DailyBotCandidate("bot_carmen_sevilla", "CarmenSevilla", 1170.0, "Sevilla"),
        DailyBotCandidate("bot_andre_lisboa", "AndreTejo", 1240.0, "Lisboa"),
        DailyBotCandidate("bot_maya_bali", "MayaBali", 1150.0, "Bali"),
        DailyBotCandidate("bot_taro_fukuoka", "TaroFukuoka", 1410.0, "Fukuoka"),
        DailyBotCandidate("bot_elena_thess", "ElenaAegean", 1110.0, "Thessaloniki"),
        DailyBotCandidate("bot_arthur_edinburgh", "ArthurHighland", 1270.0, "Edinburgh"),
        DailyBotCandidate("bot_gabriel_valpo", "GabrielPacific", 1060.0, "Valparaiso"),
        DailyBotCandidate("bot_leila_dubai", "LeilaCrescent", 1820.0, "Dubai"),
        DailyBotCandidate("bot_finn_helsinki", "FinnBaltic", 1310.0, "Helsinki"),
        DailyBotCandidate("bot_zoe_auckland", "ZoeKiwi", 1350.0, "Auckland"),
        DailyBotCandidate("bot_marcus_rhine", "MarcusRhine", 1280.0, "Koln"),
        DailyBotCandidate("bot_nadia_marseille", "NadiaRiviera", 1200.0, "Marseille"),
        DailyBotCandidate("bot_diego_valencia", "DiegoTuria", 1180.0, "Valencia"),
        DailyBotCandidate("bot_giulio_trento", "GiulioDolomiti", 1230.0, "Trento"),
        DailyBotCandidate("bot_silvia_trieste", "SilviaCarso", 1150.0, "Trieste"),
        DailyBotCandidate("bot_fabio_ancona", "FabioConero", 1120.0, "Ancona"),
        DailyBotCandidate("bot_anna_salento", "AnnaSalento", 1100.0, "Lecce"),
        DailyBotCandidate("bot_stefano_reggio", "StefanoAspromonte", 1070.0, "ReggioCalabria"),
        DailyBotCandidate("bot_olivia_boston", "OliviaAtlantic", 1450.0, "Boston"),
        DailyBotCandidate("bot_kai_honolulu", "KaiPacific", 1390.0, "Honolulu")
    )

    fun generateNextDailyBot(
        existingUids: Set<String>,
        existingUsernames: Set<String>,
        existingGeoms: List<ParcelGeometry>,
        random: kotlin.random.Random = kotlin.random.Random.Default
    ): Pair<BotProfileSeed, BotExpansionSpot>? {
        val candidate = candidateDailyBots.firstOrNull { it.uid !in existingUids && it.username !in existingUsernames }
            ?: run {
                val suffix = (1000 + (existingUids.size % 9000))
                DailyBotCandidate(
                    uid = "bot_global_$suffix",
                    username = "GlobalTrader_$suffix",
                    startingBalanceW = 1200.0 + random.nextInt(50, 400),
                    preferredRegion = "Global"
                )
            }

        val spot = findAvailableNewSpot(
            existingGeoms = existingGeoms,
            claimedSpotIds = emptySet(),
            random = random
        ) ?: return null

        val starterParcel = BotParcelSeed(
            parcelId = "bot_p_${spot.spotId}",
            listingId = if (random.nextBoolean()) "bot_l_${spot.spotId}" else null,
            locationName = spot.locationName,
            centerLat = spot.centerLat,
            centerLng = spot.centerLng,
            widthMeters = spot.widthMeters,
            heightMeters = spot.heightMeters,
            geoMultiplier = spot.geoMultiplier,
            civilizationLevel = (1L + random.nextInt(0, 3)),
            listForSale = random.nextDouble() < 0.35,
            listingPriceMultiplier = 1.02 + random.nextDouble(0.0, 0.15),
            nearbyPoiCount = spot.nearbyPoiCount,
            commercialPoiCount = spot.commercialPoiCount,
            tourismPoiCount = spot.tourismPoiCount,
            transitHubCount = spot.transitHubCount,
            elevationMeters = spot.elevationMeters,
            isCoastal = spot.isCoastal,
            settlementType = spot.settlementType
        )

        val profile = BotProfileSeed(
            uid = candidate.uid,
            username = candidate.username,
            startingBalanceW = candidate.startingBalanceW,
            parcels = listOf(starterParcel)
        )
        return Pair(profile, spot)
    }

    fun selectBotToPrune(
        allBotUids: List<String>,
        botParcelCounts: Map<String, Int>,
        botParcelsOnMarket: Set<String>
    ): String? {
        if (allBotUids.size <= 24) return null
        val prunable = allBotUids.filter { uid ->
            uid !in coreVeteranBotUids
        }
        if (prunable.isEmpty()) return null

        return prunable.minByOrNull { uid ->
            val pCount = botParcelCounts[uid] ?: 0
            val onMarketPenalty = if (botParcelsOnMarket.any { it.startsWith(uid) }) 10 else 0
            pCount * 100 + onMarketPenalty
        }
    }
}
