package com.example

import com.example.core.economy.EconomyConfig
import com.example.core.geo.GeoMath
import com.example.core.geo.GeoPoint
import com.example.core.geo.ParcelGeometry
import com.example.core.geo.DynamicGeoPricing
import com.example.core.geo.OsmPlaceSignal
import com.example.core.geo.TerritoryTier
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldlotCoreUnitTest {
    @Test
    fun geodesicArea_accountsForLatitudeDistortion() {
        val equatorBox = ParcelGeometry(0.01, 0.0, 0.01, 0.0)
        val nordicBox = ParcelGeometry(60.01, 60.0, 0.01, 0.0)
        val equatorArea = GeoMath.computeGeodesicAreaSqMeters(equatorBox)
        val nordicArea = GeoMath.computeGeodesicAreaSqMeters(nordicBox)
        // At 60 deg N, cos(60) = 0.5, so area is roughly half of the equator box
        assertTrue(nordicArea < equatorArea * 0.55)
        assertTrue(nordicArea > equatorArea * 0.45)
    }

    @Test
    fun buildParcelFromCenter_producesExpectedMetricDimensions() {
        val parcel = GeoMath.buildParcelFromCenterAndDimensions(
            centerLat = 41.9028,
            centerLng = 12.4964,
            widthMeters = 100.0,
            heightMeters = 100.0
        )
        val area = GeoMath.computeGeodesicAreaSqMeters(parcel)
        assertEquals(10_000.0, area, 150.0)
    }

    @Test
    fun overlapDetection_blocksOverlappingParcelsAndAllowsAdjacent() {
        val a = ParcelGeometry(41.91, 41.90, 12.50, 12.49)
        val overlapping = ParcelGeometry(41.915, 41.905, 12.505, 12.495)
        val disjoint = ParcelGeometry(41.91, 41.90, 12.52, 12.51)
        assertTrue(GeoMath.overlaps(a, overlapping))
        assertFalse(GeoMath.overlaps(a, disjoint))
    }

    @Test
    fun twoCornersBuilder_normalizesArbitraryTapOrder() {
        val geom = GeoMath.buildParcelFromTwoCorners(
            GeoPoint(41.90, 12.50),
            GeoPoint(41.92, 12.48)
        )
        assertEquals(41.92, geom.northLat, 1e-6)
        assertEquals(41.90, geom.southLat, 1e-6)
        assertEquals(12.50, geom.eastLng, 1e-6)
        assertEquals(12.48, geom.westLng, 1e-6)
    }

    @Test
    fun economy_has20DistinctCivilizationLevelsAnd200WPerKm2BasePrice() {
        assertEquals(20, EconomyConfig.defaultCivilizationLevels.size)
        val distinctColors = EconomyConfig.defaultCivilizationLevels.map { it.colorHex }.toSet()
        assertEquals(20, distinctColors.size)
        assertEquals(200.0, EconomyConfig.BASE_REFERENCE_PRICE_W, 0.01)
        assertEquals(1_000_000.0, EconomyConfig.DEFAULT_STANDARD_PARCEL_AREA_SQM, 0.01)
        assertEquals(
            200.0,
            EconomyConfig.estimateParcelPriceW(1_000_000.0),
            0.01
        )
        // Minimum price floor applies to tiny parcels
        assertTrue(EconomyConfig.estimateParcelPriceW(100.0) >= EconomyConfig.MIN_PARCEL_PRICE_W)
    }

    @Test
    fun dynamicGeoPricing_valuesUrbanHubsHigherThanPolarNaturalTerrain() {
        val romeParcel = GeoMath.buildParcelFromCenterAndDimensions(41.9028, 12.4964, 1000.0, 1000.0)
        val polarParcel = GeoMath.buildParcelFromCenterAndDimensions(76.5, 18.0, 1000.0, 1000.0)

        val romeValuation = DynamicGeoPricing.evaluate(
            geometry = romeParcel,
            placeSignal = OsmPlaceSignal(
                displayName = "Roma, Lazio, Italia",
                shortName = "Roma",
                category = "place",
                type = "city",
                placeRank = 16,
                importance = 0.88
            )
        )
        val polarValuation = DynamicGeoPricing.evaluate(
            geometry = polarParcel,
            placeSignal = OsmPlaceSignal(
                displayName = "Svalbard",
                shortName = "Svalbard",
                category = "natural",
                type = "glacier",
                placeRank = 24,
                importance = 0.10
            )
        )

        assertTrue(romeValuation.multiplier in 0.60..4.00)
        assertTrue(polarValuation.multiplier in 0.60..4.00)
        assertTrue(romeValuation.multiplier > polarValuation.multiplier)
        assertTrue(romeValuation.priceW > polarValuation.priceW)
        assertTrue(romeValuation.hourlyIncomeW > polarValuation.hourlyIncomeW)
        assertEquals(TerritoryTier.METROPOLIS, romeValuation.tier)
        assertEquals(TerritoryTier.NATURAL, polarValuation.tier)
        assertTrue(polarValuation.priceW >= EconomyConfig.MIN_PARCEL_PRICE_W)
    }

    @Test
    fun dynamicGeoIncome_scalesUpgradesByZoneAndArea() {
        val romeParcel = GeoMath.buildParcelFromCenterAndDimensions(41.9028, 12.4964, 1000.0, 1000.0)
        val polarParcel = GeoMath.buildParcelFromCenterAndDimensions(76.5, 18.0, 1000.0, 1000.0)
        val primeNextIncome = DynamicGeoPricing.resolveUpgradeIncomeW(
            geometry = romeParcel,
            areaSqMeters = 1_000_000.0,
            currentHourlyIncomeW = 3.0,
            currentLevelBaseIncomeW = 1.0,
            nextLevelBaseIncomeW = 2.0,
            geoZones = EconomyConfig.defaultGeoZones
        )
        val ruralNextIncome = DynamicGeoPricing.resolveUpgradeIncomeW(
            geometry = polarParcel,
            areaSqMeters = 1_000_000.0,
            currentHourlyIncomeW = 0.7,
            currentLevelBaseIncomeW = 1.0,
            nextLevelBaseIncomeW = 2.0,
            geoZones = EconomyConfig.defaultGeoZones
        )
        assertTrue(primeNextIncome > ruralNextIncome)
        assertTrue(primeNextIncome >= 5.5)
        assertTrue(ruralNextIncome <= 2.0)
    }

    @Test
    fun dynamicGeoPricing_settlementTypeBoostsStreetReverseGeocode() {
        val sampleBox = GeoMath.buildParcelFromCenterAndDimensions(44.4949, 11.3426, 500.0, 500.0)
        val cityStreet = DynamicGeoPricing.evaluate(
            geometry = sampleBox,
            placeSignal = OsmPlaceSignal(
                displayName = "Via Indipendenza, Bologna, Italia",
                shortName = "Bologna, Italia",
                category = "highway",
                type = "residential",
                importance = 0.35,
                settlementType = "city"
            )
        )
        val ruralTrack = DynamicGeoPricing.evaluate(
            geometry = sampleBox,
            placeSignal = OsmPlaceSignal(
                displayName = "Strada rurale",
                shortName = "Campagna",
                category = "landuse",
                type = "farmland",
                importance = 0.05
            )
        )
        assertTrue(cityStreet.multiplier > ruralTrack.multiplier)
        assertTrue(cityStreet.priceW > ruralTrack.priceW)
        assertTrue(cityStreet.hourlyIncomeW > ruralTrack.hourlyIncomeW)
    }

    @Test
    fun dynamicGeoPricing_googleMapsPoiAndElevationShapeValuePriceAndIncome() {
        val sameArea = GeoMath.buildParcelFromCenterAndDimensions(45.4642, 9.1900, 1000.0, 1000.0)
        val denseHub = DynamicGeoPricing.evaluate(
            geometry = sameArea,
            placeSignal = OsmPlaceSignal(
                displayName = "Milano Duomo",
                shortName = "Milano",
                category = "place",
                type = "city",
                settlementType = "city",
                dataSource = "Google Maps",
                googlePlaceTypes = listOf("locality", "shopping_mall", "transit_station"),
                googleLocationType = "ROOFTOP",
                nearbyPoiCount = 20,
                nearbyTotalRatings = 15_000,
                nearbyAvgRating = 4.6,
                transitHubCount = 5,
                commercialPoiCount = 10,
                tourismPoiCount = 6,
                elevationMeters = 122.0
            )
        )
        val highAltitudeLowPoi = DynamicGeoPricing.evaluate(
            geometry = sameArea,
            placeSignal = OsmPlaceSignal(
                displayName = "Passo Alpino",
                shortName = "Passo Alpino",
                category = "natural",
                type = "peak",
                settlementType = "",
                dataSource = "Google Maps",
                googlePlaceTypes = listOf("natural_feature"),
                nearbyPoiCount = 1,
                nearbyTotalRatings = 12,
                transitHubCount = 0,
                commercialPoiCount = 0,
                tourismPoiCount = 1,
                elevationMeters = 2850.0
            )
        )

        assertTrue(denseHub.priceW > highAltitudeLowPoi.priceW)
        assertTrue(denseHub.estimatedValueW > highAltitudeLowPoi.estimatedValueW)
        assertTrue(denseHub.hourlyIncomeW > highAltitudeLowPoi.hourlyIncomeW)
        assertTrue("High-demand city should have distinct estimatedValueW > priceW", denseHub.estimatedValueW > denseHub.priceW)
        assertTrue("Lv.1 hourly income must stay <= 24.5 for rules compliance", denseHub.hourlyIncomeW <= 24.5)
        assertTrue(denseHub.dataSourceLabel.contains("Google Maps"))
        assertTrue(denseHub.dataSourceLabel.contains("20 POI"))
        assertTrue(denseHub.dataSourceLabel.contains("122m"))
    }

    @Test
    fun i18n_defaultIsItalianAndBothLanguagesPopulated() {
        assertEquals(AppLanguage.ITALIAN, AppLanguage.DEFAULT)
        val it = stringsFor(AppLanguage.ITALIAN)
        val en = stringsFor(AppLanguage.ENGLISH)
        assertEquals("Il mondo è tuo.", it.slogan)
        assertEquals("The world is yours.", en.slogan)
    }
}
