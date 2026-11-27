package com.example.core.geo

import com.example.core.i18n.AppLanguage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class GeoPoint(
    val lat: Double,
    val lng: Double
)

data class ParcelGeometry(
    val northLat: Double,
    val southLat: Double,
    val eastLng: Double,
    val westLng: Double
) {
    fun center(): GeoPoint = GeoPoint(
        lat = (northLat + southLat) / 2.0,
        lng = (eastLng + westLng) / 2.0
    )

    fun contains(point: GeoPoint): Boolean =
        point.lat in southLat..northLat && point.lng in westLng..eastLng

    fun toPolygonRing(): List<GeoPoint> = listOf(
        GeoPoint(northLat, westLng),
        GeoPoint(northLat, eastLng),
        GeoPoint(southLat, eastLng),
        GeoPoint(southLat, westLng),
        GeoPoint(northLat, westLng)
    )
}

data class NamedLocation(
    val displayName: String,
    val country: String,
    val lat: Double,
    val lng: Double,
    val suggestedZoom: Double = 13.0,
    val placeSignal: OsmPlaceSignal? = null
)

object GeoMath {
    // WGS-84 mean spherical Earth radius in meters
    private const val EARTH_RADIUS_METERS = 6_371_008.8

    /**
     * Computes exact spherical surface area in square meters for a lat/lng bounding rectangle,
     * properly accounting for latitude cosine convergence toward the poles.
     */
    fun computeGeodesicAreaSqMeters(geometry: ParcelGeometry): Double {
        val latN = geometry.northLat * PI / 180.0
        val latS = geometry.southLat * PI / 180.0
        val lngE = geometry.eastLng * PI / 180.0
        val lngW = geometry.westLng * PI / 180.0
        return EARTH_RADIUS_METERS * EARTH_RADIUS_METERS *
            abs(sin(latN) - sin(latS)) *
            abs(lngE - lngW)
    }

    /**
     * Builds a geographic rectangle centered at (centerLat, centerLng) with real metric
     * width and height, compensating longitude degrees by 1 / cos(latitude).
     */
    fun buildParcelFromCenterAndDimensions(
        centerLat: Double,
        centerLng: Double,
        widthMeters: Double,
        heightMeters: Double
    ): ParcelGeometry {
        val clampedLat = centerLat.coerceIn(-84.0, 84.0)
        val halfHeightDeg = ((heightMeters / 2.0) / EARTH_RADIUS_METERS) * (180.0 / PI)
        val cosLat = max(0.1, cos(clampedLat * PI / 180.0))
        val halfWidthDeg = ((widthMeters / 2.0) / (EARTH_RADIUS_METERS * cosLat)) * (180.0 / PI)

        return ParcelGeometry(
            northLat = (clampedLat + halfHeightDeg).coerceAtMost(85.0),
            southLat = (clampedLat - halfHeightDeg).coerceAtLeast(-85.0),
            eastLng = (centerLng + halfWidthDeg).coerceAtMost(180.0),
            westLng = (centerLng - halfWidthDeg).coerceAtLeast(-180.0)
        )
    }

    fun buildParcelFromTwoCorners(p1: GeoPoint, p2: GeoPoint): ParcelGeometry {
        return ParcelGeometry(
            northLat = max(p1.lat, p2.lat).coerceIn(-85.0, 85.0),
            southLat = min(p1.lat, p2.lat).coerceIn(-85.0, 85.0),
            eastLng = max(p1.lng, p2.lng).coerceIn(-180.0, 180.0),
            westLng = min(p1.lng, p2.lng).coerceIn(-180.0, 180.0)
        )
    }

    fun overlaps(a: ParcelGeometry, b: ParcelGeometry): Boolean {
        return !(a.eastLng <= b.westLng ||
            b.eastLng <= a.westLng ||
            a.northLat <= b.southLat ||
            b.northLat <= a.southLat)
    }

    fun formatArea(areaSqMeters: Double, language: AppLanguage): String {
        return when {
            areaSqMeters >= 1_000_000.0 -> {
                val km2 = areaSqMeters / 1_000_000.0
                String.format(java.util.Locale.US, "%.2f km²", km2)
            }
            areaSqMeters >= 10_000.0 -> {
                val ha = areaSqMeters / 10_000.0
                String.format(java.util.Locale.US, "%.2f ha", ha)
            }
            else -> {
                val suffix = if (language == AppLanguage.ITALIAN) "m²" else "m²"
                String.format(java.util.Locale.US, "%,.0f %s", areaSqMeters, suffix)
            }
        }
    }

    fun formatCoordinates(point: GeoPoint): String {
        val latDir = if (point.lat >= 0) "N" else "S"
        val lngDir = if (point.lng >= 0) "E" else "W"
        return String.format(
            java.util.Locale.US,
            "%.4f° %s, %.4f° %s",
            abs(point.lat),
            latDir,
            abs(point.lng),
            lngDir
        )
    }

    // Built-in global landmarks & capitals fallback when offline or rate-limited
    val fallbackLocations: List<NamedLocation> = listOf(
        NamedLocation("Roma, Italia", "Italia", 41.9028, 12.4964, 13.0),
        NamedLocation("Milano, Italia", "Italia", 45.4642, 9.1900, 13.0),
        NamedLocation("Napoli, Italia", "Italia", 40.8518, 14.2681, 13.0),
        NamedLocation("Venezia, Italia", "Italia", 45.4408, 12.3155, 13.5),
        NamedLocation("Firenze, Italia", "Italia", 43.7696, 11.2558, 13.5),
        NamedLocation("London, United Kingdom", "UK", 51.5072, -0.1276, 12.5),
        NamedLocation("Paris, France", "France", 48.8566, 2.3522, 12.5),
        NamedLocation("New York, USA", "USA", 40.7128, -74.0060, 12.5),
        NamedLocation("Tokyo, Japan", "Japan", 35.6762, 139.6503, 12.5),
        NamedLocation("Dubai, UAE", "UAE", 25.2048, 55.2708, 12.5),
        NamedLocation("Singapore", "Singapore", 1.3521, 103.8198, 12.5),
        NamedLocation("Sydney, Australia", "Australia", -33.8688, 151.2093, 12.5),
        NamedLocation("São Paulo, Brazil", "Brazil", -23.5505, -46.6333, 12.0),
        NamedLocation("Cairo, Egypt", "Egypt", 30.0444, 31.2357, 12.5),
        NamedLocation("Zürich, Switzerland", "Switzerland", 47.3769, 8.5417, 13.0)
    )
}
