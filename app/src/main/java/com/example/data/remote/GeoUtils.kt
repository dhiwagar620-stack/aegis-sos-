package com.example.data.remote

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /**
     * Spatial ~1.1km grid cell identifier matching Firestore rule pattern '^-?[0-9]+_-?[0-9]+$'.
     */
    fun gridCellFor(latitude: Double, longitude: Double): String {
        val latIdx = floor(latitude * 100.0).toInt()
        val lngIdx = floor(longitude * 100.0).toInt()
        return "${latIdx}_${lngIdx}"
    }

    /**
     * Returns the 3x3 surrounding grid cells (9 cells) around the given coordinate so beacons
     * within 100m across a grid boundary are always discovered.
     */
    fun surroundingGridCells(latitude: Double, longitude: Double): List<String> {
        val latIdx = floor(latitude * 100.0).toInt()
        val lngIdx = floor(longitude * 100.0).toInt()
        val cells = ArrayList<String>(9)
        for (dLat in -1..1) {
            for (dLng in -1..1) {
                cells.add("${latIdx + dLat}_${lngIdx + dLng}")
            }
        }
        return cells
    }

    /**
     * High-precision Haversine distance in meters between two WGS-84 coordinates.
     */
    fun distanceMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(rLat1) * cos(rLat2) * sin(dLng / 2.0) * sin(dLng / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_METERS * c
    }

    /**
     * Initial compass bearing in degrees [0, 360) from point 1 to point 2.
     */
    fun bearingDegrees(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Double {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLng = Math.toRadians(lng2 - lng1)

        val y = sin(dLng) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLng)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun cardinalDirection(bearingDeg: Double): String {
        val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = (((bearingDeg + 22.5) % 360.0) / 45.0).toInt()
        return dirs[index.coerceIn(0, 7)]
    }

    fun mapsLink(latitude: Double, longitude: Double): String {
        return "https://maps.google.com/?q=%.6f,%.6f".format(latitude, longitude)
    }

    fun formatCoord(value: Double, isLat: Boolean): String {
        val hemi = if (isLat) {
            if (value >= 0) "N" else "S"
        } else {
            if (value >= 0) "E" else "W"
        }
        return "%.6f° %s".format(kotlin.math.abs(value), hemi)
    }
}
