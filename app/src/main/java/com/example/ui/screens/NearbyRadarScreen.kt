package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.GeoUtils
import com.example.data.remote.NearbyBeaconWithDistance
import com.example.hardware.LiveGpsFix
import com.example.ui.UiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.MonoCoordinateStyle
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun NearbyRadarScreen(
    currentUserId: String,
    liveGpsFix: LiveGpsFix?,
    nearbyRadiusMeters: Double,
    beaconsState: UiState<List<NearbyBeaconWithDistance>>,
    hasLocationPermission: Boolean,
    onRequestLocationPermission: () -> Unit
) {
    val context = LocalContext.current
    val beacons = (beaconsState as? UiState.Success)?.data ?: emptyList()
    val withinRangeBeacons = beacons.filter { it.withinRange }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "NEARBY ${nearbyRadiusMeters.toInt()}M RADAR",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Real-Time Proximity Distress Network",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = if (withinRangeBeacons.isNotEmpty()) CrimsonContainer else EmeraldContainer,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Radar,
                                contentDescription = null,
                                tint = if (withinRangeBeacons.isNotEmpty()) CrimsonBright else EmeraldSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${withinRangeBeacons.size} IN ZONE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (withinRangeBeacons.isNotEmpty()) CrimsonBright else EmeraldSecondary
                            )
                        }
                    }
                }
            }

            if (!hasLocationPermission) {
                item {
                    Surface(
                        color = AmberContainer,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AmberTertiary.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationSearching,
                                contentDescription = null,
                                tint = AmberTertiary,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "High-Precision GPS Required",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Enable fine location access to scan for active SOS beacons within ${nearbyRadiusMeters.toInt()} meters.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onRequestLocationPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberTertiary,
                                    contentColor = Color(0xFF1F1300)
                                ),
                                modifier = Modifier.testTag("radar_enable_gps_button")
                            ) {
                                Text("Enable GPS Radar")
                            }
                        }
                    }
                }
            } else {
                // Live Custom Sonar Canvas plotting real beacons by bearing & distance
                item {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ObsidianOutline, RoundedCornerShape(24.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TacticalPerimeterRadar(
                                beacons = beacons,
                                currentUserId = currentUserId,
                                rangeMeters = nearbyRadiusMeters,
                                modifier = Modifier
                                    .size(230.dp)
                                    .testTag("tactical_perimeter_radar")
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = liveGpsFix?.let {
                                        "GPS ${GeoUtils.formatCoord(it.latitude, true)}, ${GeoUtils.formatCoord(it.longitude, false)}"
                                    } ?: "Acquiring high-precision GPS lock...",
                                    style = MonoTelemetryStyle,
                                    color = EmeraldSecondary
                                )
                                Text(
                                    text = liveGpsFix?.let { "±%.0fm".format(it.accuracyMeters) } ?: "--",
                                    style = MonoTelemetryStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // State-specific beacons list
            when (beaconsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = EmeraldSecondary)
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = beaconsState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (beacons.isEmpty()) {
                        item {
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ObsidianOutline, RoundedCornerShape(22.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_radar_perimeter),
                                        contentDescription = "Clear 100m perimeter radar graphic",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                    Text(
                                        text = "Perimeter Clear (${nearbyRadiusMeters.toInt()}m)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "No active emergency signals detected nearby. When anyone within ${nearbyRadiusMeters.toInt()} meters triggers Aegis SOS, their live beacon and direction appear here automatically.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(beacons, key = { it.beacon.id }) { item ->
                            NearbyBeaconCard(
                                item = item,
                                isOwnBeacon = item.beacon.senderUid == currentUserId,
                                onOpenDirections = {
                                    val uri = Uri.parse(
                                        GeoUtils.mapsLink(
                                            item.beacon.latitude,
                                            item.beacon.longitude
                                        )
                                    )
                                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TacticalPerimeterRadar(
    beacons: List<NearbyBeaconWithDistance>,
    currentUserId: String,
    rangeMeters: Double,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "radar_sweep")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep_angle"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f - 8.dp.toPx()

            // Dark radar disc
            drawCircle(
                color = ObsidianBg,
                radius = maxR,
                center = center
            )

            // Sweep sector
            drawArc(
                brush = Brush.sweepGradient(
                    0f to Color.Transparent,
                    0.75f to Color.Transparent,
                    1f to EmeraldSecondary.copy(alpha = 0.28f),
                    center = center
                ),
                startAngle = sweepAngle - 90f,
                sweepAngle = 70f,
                useCenter = true,
                topLeft = Offset(center.x - maxR, center.y - maxR),
                size = Size(maxR * 2f, maxR * 2f)
            )

            // Concentric range rings (25%, 50%, 75%, 100%)
            listOf(0.25f, 0.5f, 0.75f, 1.0f).forEachIndexed { idx, fraction ->
                val r = maxR * fraction
                drawCircle(
                    color = if (idx == 3) CrimsonPrimary.copy(alpha = 0.75f)
                    else EmeraldSecondary.copy(alpha = 0.28f),
                    radius = r,
                    center = center,
                    style = Stroke(width = if (idx == 3) 2.dp.toPx() else 1.dp.toPx())
                )
            }

            // Crosshair axes
            drawLine(
                color = EmeraldSecondary.copy(alpha = 0.2f),
                start = Offset(center.x - maxR, center.y),
                end = Offset(center.x + maxR, center.y),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = EmeraldSecondary.copy(alpha = 0.2f),
                start = Offset(center.x, center.y - maxR),
                end = Offset(center.x, center.y + maxR),
                strokeWidth = 1.dp.toPx()
            )

            // User center dot
            drawCircle(
                color = EmeraldSecondary,
                radius = 5.dp.toPx(),
                center = center
            )

            // Plot real active beacons relative to rangeMeters
            beacons.forEach { item ->
                val normalized = (item.distanceMeters / rangeMeters).coerceIn(0.05, 0.96).toFloat()
                val rad = Math.toRadians(item.bearingDegrees - 90.0)
                val bx = center.x + (maxR * normalized * cos(rad)).toFloat()
                val by = center.y + (maxR * normalized * sin(rad)).toFloat()
                val dotColor = if (item.withinRange) CrimsonBright else AmberTertiary

                drawCircle(
                    color = dotColor.copy(alpha = 0.3f),
                    radius = 12.dp.toPx(),
                    center = Offset(bx, by)
                )
                drawCircle(
                    color = dotColor,
                    radius = if (item.beacon.senderUid == currentUserId) 6.dp.toPx() else 5.dp.toPx(),
                    center = Offset(bx, by)
                )
            }
        }

        // Outer range tag
        Surface(
            color = CrimsonContainer.copy(alpha = 0.9f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
        ) {
            Text(
                text = "${rangeMeters.toInt()}m RANGE",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun NearbyBeaconCard(
    item: NearbyBeaconWithDistance,
    isOwnBeacon: Boolean,
    onOpenDirections: () -> Unit
) {
    val accent = if (item.withinRange) CrimsonPrimary else AmberTertiary
    Surface(
        color = if (item.withinRange) CrimsonContainer.copy(alpha = 0.55f) else ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
            .testTag("nearby_beacon_card_${item.beacon.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = accent.copy(alpha = 0.2f),
                        shape = CircleShape,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isOwnBeacon) "${item.beacon.senderAlias} (Your Beacon)" else item.beacon.senderAlias,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (item.withinRange) "WITHIN 100M EMERGENCY ZONE" else "NEARBY PERIMETER ALERT",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }

                Surface(
                    color = ObsidianSurfaceHigh,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "%.0fm %s".format(
                            item.distanceMeters,
                            GeoUtils.cardinalDirection(item.bearingDegrees)
                        ),
                        style = MonoCoordinateStyle,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Text(
                text = item.beacon.alertMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.GpsFixed,
                        contentDescription = null,
                        tint = EmeraldSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "%.5f, %.5f (±%.0fm)".format(
                            item.beacon.latitude,
                            item.beacon.longitude,
                            item.beacon.accuracyMeters
                        ),
                        style = MonoTelemetryStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onOpenDirections,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("beacon_directions_${item.beacon.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Directions,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Locate", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
