package com.example

import com.example.core.bots.BotSimulation
import com.example.core.economy.EconomyConfig
import com.example.core.geo.GeoMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotSimulationTest {

    @Test
    fun botRoster_hasRealisticNamesAndValidIds() {
        assertEquals(10, BotSimulation.bots.size)
        val idRegex = Regex("^[a-zA-Z0-9_\\-]+$")
        val distinctIds = BotSimulation.bots.map { it.uid }.toSet()
        val distinctNames = BotSimulation.bots.map { it.username }.toSet()

        assertEquals(BotSimulation.bots.size, distinctIds.size)
        assertEquals(BotSimulation.bots.size, distinctNames.size)

        BotSimulation.bots.forEach { bot ->
            assertTrue("Invalid UID ${bot.uid}", idRegex.matches(bot.uid))
            assertTrue("Username ${bot.username} length invalid", bot.username.length in 2..40)
            assertFalse(
                "Username ${bot.username} should look human",
                bot.username.contains("bot", ignoreCase = true)
            )
            assertTrue("Bot balance invalid", bot.startingBalanceW >= 100.0)
            assertTrue("Bot must own parcels", bot.parcels.isNotEmpty())
        }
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
}
