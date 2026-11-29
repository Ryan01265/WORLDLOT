package com.example

import com.example.core.bots.BotSimulation
import com.example.core.economy.EconomyConfig
import com.example.core.geo.DynamicGeoPricing
import com.example.core.geo.GeoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotSimulationTest {

    @Test
    fun botRoster_has28RealisticBotsWithinFirestoreRuleCaps() {
        assertEquals(28, BotSimulation.bots.size)
        val botUidRegex = Regex("^bot_[a-z0-9_]+$")
        val parcelIdRegex = Regex("^bot_p_[a-z0-9_]+$")
        val listingIdRegex = Regex("^bot_l_[a-z0-9_]+$")

        val distinctIds = BotSimulation.bots.map { it.uid }.toSet()
        val distinctNames = BotSimulation.bots.map { it.username }.toSet()

        assertEquals(BotSimulation.bots.size, distinctIds.size)
        assertEquals(BotSimulation.bots.size, distinctNames.size)

        val levels = EconomyConfig.defaultCivilizationLevels
        var starterListingCount = 0

        BotSimulation.bots.forEach { bot ->
            assertTrue("Invalid bot UID ${bot.uid}", botUidRegex.matches(bot.uid))
            assertTrue("Username ${bot.username} length invalid", bot.username.length in 2..40)
            assertFalse(
                "Username ${bot.username} should look human",
                bot.username.contains("bot", ignoreCase = true)
            )
            assertTrue("Bot balance ${bot.startingBalanceW} out of range", bot.startingBalanceW in 100.0..3000.0)
            assertTrue("Each bot should have 1..2 starter territories", bot.parcels.size in 1..2)

            var totalIncome = 0.0
            bot.parcels.forEach { seed ->
                assertTrue("Invalid starter parcelId ${seed.parcelId}", parcelIdRegex.matches(seed.parcelId))
                if (seed.listingId != null) {
                    assertTrue("Invalid starter listingId ${seed.listingId}", listingIdRegex.matches(seed.listingId))
                    if (seed.listForSale) starterListingCount++
                }
                assertTrue("Starter civ level ${seed.civilizationLevel} must be 1..10", seed.civilizationLevel in 1L..10L)

                val lvlCfg = levels.first { it.level == seed.civilizationLevel }
                val eval = DynamicGeoPricing.evaluate(
                    geometry = seed.buildGeometry(),
                    placeSignal = seed.toPlaceSignal(),
                    baseHourlyIncomeW = lvlCfg.hourlyIncomeW
                )
                assertTrue("Parcel ${seed.parcelId} income ${eval.hourlyIncomeW} exceeds 200 W rule cap", eval.hourlyIncomeW in 0.50..200.0)
                totalIncome += eval.hourlyIncomeW
            }
            assertTrue("Bot ${bot.uid} total income $totalIncome exceeds 250 W rule cap", totalIncome <= 250.0)
        }

        assertTrue("Expected at least 12 active starter listings", starterListingCount >= 12)
    }

    @Test
    fun botParcelsAndExpansionSpots_doNotOverlapAndHaveValidSizes() {
        val allParcels = BotSimulation.bots.flatMap { it.parcels }
        val distinctParcelIds = allParcels.map { it.parcelId }.toSet()
        assertEquals(allParcels.size, distinctParcelIds.size)

        val seededGeoms = allParcels.map { seed ->
            val g = seed.buildGeometry()
            val area = GeoMath.computeGeodesicAreaSqMeters(g)
            assertTrue(
                "Parcel ${seed.parcelId} area $area out of valid bounds",
                area in EconomyConfig.MIN_PARCEL_AREA_SQM..EconomyConfig.MAX_PARCEL_AREA_SQM
            )
            assertTrue(seed.civilizationLevel in 1L..20L)
            seed.parcelId to g
        }

        val spotGeoms = BotSimulation.expansionSpots.map { spot ->
            val g = spot.buildGeometry()
            val area = GeoMath.computeGeodesicAreaSqMeters(g)
            assertTrue(
                "Spot ${spot.spotId} area $area out of valid bounds",
                area in EconomyConfig.MIN_PARCEL_AREA_SQM..EconomyConfig.MAX_PARCEL_AREA_SQM
            )
            spot.spotId to g
        }

        val combined = seededGeoms + spotGeoms
        for (i in combined.indices) {
            for (j in (i + 1) until combined.size) {
                assertFalse(
                    "Overlap detected between ${combined[i].first} and ${combined[j].first}",
                    GeoMath.overlaps(combined[i].second, combined[j].second)
                )
            }
        }
    }

    @Test
    fun dynamicExpansionGenerator_createsValidNonOverlappingParcels() {
        val occupied = BotSimulation.bots.flatMap { it.parcels }.map { it.buildGeometry() }.toMutableList()
        occupied += BotSimulation.expansionSpots.map { it.buildGeometry() }
        val claimedIds = (
            BotSimulation.bots.flatMap { it.parcels }.map { it.parcelId } +
                BotSimulation.expansionSpots.map { "bot_p_${it.spotId}" }
            ).toMutableSet()

        val rng = kotlin.random.Random(42L)
        repeat(20) {
            val spot = BotSimulation.findAvailableNewSpot(occupied, claimedIds, rng)
            assertTrue("Expected non-null dynamic spot at iteration $it", spot != null)
            val geom = spot!!.buildGeometry()
            val area = GeoMath.computeGeodesicAreaSqMeters(geom)
            assertTrue(area in EconomyConfig.MIN_PARCEL_AREA_SQM..EconomyConfig.MAX_PARCEL_AREA_SQM)
            assertTrue(spot.locationName.isNotBlank())
            assertTrue("Dynamic spot must not overlap existing parcels", occupied.none { GeoMath.overlaps(geom, it) })
            occupied += geom
            claimedIds += "bot_p_${spot.spotId}"
        }
    }
}
