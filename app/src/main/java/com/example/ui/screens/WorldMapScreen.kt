package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.economy.EconomyConfig
import com.example.core.geo.DynamicGeoPricing
import com.example.core.geo.GeoMath
import com.example.core.geo.GeoPoint
import com.example.core.geo.OsmPlaceSignal
import com.example.core.geo.ParcelGeometry
import com.example.core.i18n.LocalStrings
import com.example.data.model.CivilizationLevelConfig
import com.example.data.model.MarketplaceListing
import com.example.data.model.Parcel
import com.example.ui.components.CivilizationBadge
import com.example.ui.components.TerritoryTierBadge
import com.example.ui.components.WAmountText
import com.example.ui.components.WorldlotCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.GameNumericFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.VioletAccent
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorldlotUiState
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

private enum class ParcelDrawMode {
    POINT_PRESET,
    TWO_CORNERS
}

private const val PARCELS_SOURCE_ID = "worldlot-parcels-source"
private const val PARCELS_FILL_LAYER_ID = "worldlot-parcels-fill"
private const val PARCELS_LINE_LAYER_ID = "worldlot-parcels-line"
private const val SELECTION_SOURCE_ID = "worldlot-selection-source"
private const val SELECTION_FILL_LAYER_ID = "worldlot-selection-fill"
private const val SELECTION_LINE_LAYER_ID = "worldlot-selection-line"

@Composable
fun WorldMapScreen(
    uiState: WorldlotUiState,
    currentUserId: String,
    onSearchLocation: (String) -> Unit,
    onClearSearchResults: () -> Unit,
    onResolveLocation: (Double, Double) -> Unit,
    onSelectSearchLocation: (OsmPlaceSignal?) -> Unit,
    onPurchaseParcel: (ParcelGeometry, String, Double) -> Unit,
    onClearMapFocus: () -> Unit,
    onOpenCivilizationDetail: (String) -> Unit,
    onCreateListing: (String, Double) -> Unit,
    onBuyListedParcelNow: (String) -> Unit
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var searchQuery by remember { mutableStateOf("") }
    var drawMode by remember { mutableStateOf(ParcelDrawMode.POINT_PRESET) }
    var widthMeters by remember { mutableDoubleStateOf(500.0) }
    var heightMeters by remember { mutableDoubleStateOf(500.0) }
    var firstCorner by remember { mutableStateOf<GeoPoint?>(null) }
    var selectedGeometry by remember { mutableStateOf<ParcelGeometry?>(null) }
    var inspectedParcelId by remember { mutableStateOf<String?>(null) }
    var fallbackLocationName by remember { mutableStateOf("") }
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var activeStyleUrl by remember { mutableStateOf(EconomyConfig.DEFAULT_MAP_STYLE_URL) }
    var styleLoadFailed by remember { mutableStateOf(false) }

    var listingDialogParcel by remember { mutableStateOf<Parcel?>(null) }
    var askingPriceInput by remember { mutableStateOf("") }
    var buyConfirmListing by remember { mutableStateOf<MarketplaceListing?>(null) }

    val latestAllParcels by rememberUpdatedState(uiState.allParcels)
    val latestDrawMode by rememberUpdatedState(drawMode)
    val latestWidthMeters by rememberUpdatedState(widthMeters)
    val latestHeightMeters by rememberUpdatedState(heightMeters)
    val latestOnResolveLocation by rememberUpdatedState(onResolveLocation)

    val inspectedParcel = remember(inspectedParcelId, uiState.allParcels) {
        inspectedParcelId?.let { id -> uiState.allParcels.firstOrNull { it.parcelId == id } }
    }

    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        val options = MapLibreMapOptions.createFromAttributes(context, null)
            .textureMode(true)
        MapView(context, options).apply {
            onCreate(null)
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        var started = false
        var resumed = false
        val stateNow = lifecycleOwner.lifecycle.currentState
        if (stateNow.isAtLeast(Lifecycle.State.STARTED)) {
            mapView.onStart()
            started = true
        }
        if (stateNow.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume()
            resumed = true
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!started) {
                    mapView.onStart()
                    started = true
                }
                Lifecycle.Event.ON_RESUME -> if (!resumed) {
                    mapView.onResume()
                    resumed = true
                }
                Lifecycle.Event.ON_PAUSE -> if (resumed) {
                    mapView.onPause()
                    resumed = false
                }
                Lifecycle.Event.ON_STOP -> if (started) {
                    mapView.onStop()
                    started = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }

    fun refreshMapSources(style: Style) {
        val parcelCollection = buildParcelsFeatureCollection(
            parcels = uiState.allParcels,
            levels = uiState.civilizationLevels,
            currentUserId = currentUserId
        )
        val selectionCollection = buildSelectionFeatureCollection(selectedGeometry)

        val parcelsSource = style.getSourceAs<GeoJsonSource>(PARCELS_SOURCE_ID)
        if (parcelsSource != null) {
            parcelsSource.setGeoJson(parcelCollection)
        } else {
            style.addSource(GeoJsonSource(PARCELS_SOURCE_ID, parcelCollection))
            style.addLayer(
                FillLayer(PARCELS_FILL_LAYER_ID, PARCELS_SOURCE_ID).withProperties(
                    PropertyFactory.fillColor(Expression.get("fillColor")),
                    PropertyFactory.fillOpacity(0.50f)
                )
            )
            style.addLayer(
                LineLayer(PARCELS_LINE_LAYER_ID, PARCELS_SOURCE_ID).withProperties(
                    PropertyFactory.lineColor(Expression.get("borderColor")),
                    PropertyFactory.lineWidth(2.6f)
                )
            )
        }

        val selectionSource = style.getSourceAs<GeoJsonSource>(SELECTION_SOURCE_ID)
        if (selectionSource != null) {
            selectionSource.setGeoJson(selectionCollection)
        } else {
            style.addSource(GeoJsonSource(SELECTION_SOURCE_ID, selectionCollection))
            style.addLayer(
                FillLayer(SELECTION_FILL_LAYER_ID, SELECTION_SOURCE_ID).withProperties(
                    PropertyFactory.fillColor("#24E5FF"),
                    PropertyFactory.fillOpacity(0.32f)
                )
            )
            style.addLayer(
                LineLayer(SELECTION_LINE_LAYER_ID, SELECTION_SOURCE_ID).withProperties(
                    PropertyFactory.lineColor("#2196FF"),
                    PropertyFactory.lineWidth(3.2f)
                )
            )
        }
    }

    LaunchedEffect(mapLibreMap, activeStyleUrl) {
        val map = mapLibreMap ?: return@LaunchedEffect
        styleLoadFailed = false
        map.setStyle(Style.Builder().fromUri(activeStyleUrl)) { style ->
            refreshMapSources(style)
        }
    }

    LaunchedEffect(uiState.allParcels, selectedGeometry, uiState.civilizationLevels) {
        mapLibreMap?.getStyle { style ->
            refreshMapSources(style)
        }
    }

    LaunchedEffect(uiState.targetMapParcelId, mapLibreMap, uiState.allParcels) {
        val targetId = uiState.targetMapParcelId ?: return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val target = uiState.allParcels.firstOrNull { it.parcelId == targetId }
        if (target != null) {
            val center = target.toGeometry().center()
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(center.lat, center.lng), 13.5)
            )
            inspectedParcelId = target.parcelId
            selectedGeometry = null
            firstCorner = null
            onClearMapFocus()
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        if (uiState.snackbarMessage == "PARCEL_PURCHASED") {
            selectedGeometry = null
            firstCorner = null
            inspectedParcelId = null
            onSelectSearchLocation(null)
        }
    }

    val hudSurfaceColor = Color(0xFF15264E).copy(alpha = 0.94f)

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                mapView.apply {
                    addOnDidFailLoadingMapListener {
                        if (!styleLoadFailed) {
                            styleLoadFailed = true
                            activeStyleUrl = EconomyConfig.FALLBACK_MAP_STYLE_URL
                        }
                    }
                    getMapAsync { map ->
                        mapLibreMap = map
                        map.uiSettings.isAttributionEnabled = false
                        map.uiSettings.isLogoEnabled = false
                        map.cameraPosition = CameraPosition.Builder()
                            .target(LatLng(41.9028, 12.4964))
                            .zoom(5.2)
                            .build()

                        map.setStyle(Style.Builder().fromUri(activeStyleUrl)) { style ->
                            refreshMapSources(style)
                        }

                        map.addOnMapClickListener { latLng ->
                            val tapped = GeoPoint(latLng.latitude, latLng.longitude)
                            val hitParcel = latestAllParcels.firstOrNull { it.toGeometry().contains(tapped) }
                            if (hitParcel != null) {
                                inspectedParcelId = hitParcel.parcelId
                                selectedGeometry = null
                                firstCorner = null
                                return@addOnMapClickListener true
                            }

                            inspectedParcelId = null
                            if (latestDrawMode == ParcelDrawMode.POINT_PRESET) {
                                val geom = GeoMath.buildParcelFromCenterAndDimensions(
                                    centerLat = tapped.lat,
                                    centerLng = tapped.lng,
                                    widthMeters = latestWidthMeters,
                                    heightMeters = latestHeightMeters
                                )
                                selectedGeometry = geom
                                fallbackLocationName = ""
                                latestOnResolveLocation(tapped.lat, tapped.lng)
                            } else {
                                val c1 = firstCorner
                                if (c1 == null) {
                                    firstCorner = tapped
                                    selectedGeometry = null
                                } else {
                                    val geom = GeoMath.buildParcelFromTwoCorners(c1, tapped)
                                    val center = geom.center()
                                    selectedGeometry = geom
                                    fallbackLocationName = ""
                                    firstCorner = null
                                    latestOnResolveLocation(center.lat, center.lng)
                                }
                            }
                            true
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("world_map_view")
        )

        // Top Search & Mode Controls Overlay
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = hudSurfaceColor,
                border = BorderStroke(1.2.dp, CyanAccent.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    strings.searchLocationHint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("map_search_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanAccent,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onSearchLocation(searchQuery) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("map_search_button"),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            if (uiState.isSearchingLocation) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Outlined.Search, contentDescription = strings.searchAction)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = drawMode == ParcelDrawMode.POINT_PRESET,
                            onClick = {
                                drawMode = ParcelDrawMode.POINT_PRESET
                                firstCorner = null
                            },
                            label = { Text(strings.drawModeTapPreset) },
                            leadingIcon = { Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("draw_mode_preset_chip"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanAccent.copy(alpha = 0.25f),
                                selectedLabelColor = CyanAccent,
                                selectedLeadingIconColor = CyanAccent
                            )
                        )
                        FilterChip(
                            selected = drawMode == ParcelDrawMode.TWO_CORNERS,
                            onClick = {
                                drawMode = ParcelDrawMode.TWO_CORNERS
                                firstCorner = null
                            },
                            label = { Text(strings.drawModeTwoCorners) },
                            leadingIcon = { Icon(Icons.Outlined.CropFree, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("draw_mode_corners_chip"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = VioletAccent.copy(alpha = 0.28f),
                                selectedLabelColor = VioletAccent,
                                selectedLeadingIconColor = VioletAccent
                            )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LegendDot(ElectricBlue, strings.legendOwnedByYou)
                            LegendDot(WarningAmber, strings.legendOwnedOther)
                            LegendDot(SuccessGreen, strings.legendForSale)
                            LegendDot(CyanAccent, strings.legendSelection)
                        }
                        Text(
                            text = strings.mapAttribution,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (uiState.searchResults.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = hudSurfaceColor,
                    border = BorderStroke(1.2.dp, CyanAccent.copy(alpha = 0.65f))
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                    ) {
                        items(uiState.searchResults) { loc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        mapLibreMap?.animateCamera(
                                            CameraUpdateFactory.newLatLngZoom(
                                                LatLng(loc.lat, loc.lng),
                                                loc.suggestedZoom
                                            )
                                        )
                                        val cleanPlace = loc.placeSignal?.shortName?.takeIf { it.isNotBlank() }
                                            ?: loc.displayName.substringBefore(",")
                                        fallbackLocationName = cleanPlace
                                        inspectedParcelId = null
                                        onSelectSearchLocation(loc.placeSignal)
                                        if (drawMode == ParcelDrawMode.POINT_PRESET) {
                                            selectedGeometry = GeoMath.buildParcelFromCenterAndDimensions(
                                                centerLat = loc.lat,
                                                centerLng = loc.lng,
                                                widthMeters = widthMeters,
                                                heightMeters = heightMeters
                                            )
                                        }
                                        if (loc.placeSignal == null) {
                                            onResolveLocation(loc.lat, loc.lng)
                                        }
                                        onClearSearchResults()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MyLocation,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = loc.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom HUD: Territory Inspector OR Selection Valuation OR Draw Prompt
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            if (inspectedParcel != null) {
                val parcel = inspectedParcel
                val isOwner = parcel.ownerId == currentUserId
                val lvlCfg = uiState.civilizationLevels.firstOrNull { it.level == parcel.civilizationLevel }
                    ?: EconomyConfig.defaultCivilizationLevels.first()
                val lvlColor = EconomyConfig.parseColor(lvlCfg.colorHex)
                val activeListing = uiState.listings.firstOrNull {
                    it.parcelId == parcel.parcelId && it.status == "ACTIVE"
                }

                WorldlotCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("map_parcel_inspector_card"),
                    highlighted = true,
                    accentColor = lvlColor
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = parcel.locationName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isOwner) strings.inspectYourLandTag else "${strings.inspectOwnerLabel}: ${parcel.ownerUsername}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isOwner) CyanAccent else WarningAmber
                            )
                        }
                        IconButton(
                            onClick = { inspectedParcelId = null },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_inspector_button")
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = strings.inspectNewSelectionButton)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CivilizationBadge(
                            level = parcel.civilizationLevel.toInt(),
                            colorHex = lvlCfg.colorHex,
                            label = EconomyConfig.levelName(lvlCfg, uiState.activeLanguage)
                        )
                        Text(
                            text = GeoMath.formatArea(parcel.areaSqMeters, uiState.activeLanguage),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = GameNumericFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = strings.hourlyIncomeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            WAmountText(
                                amountW = parcel.hourlyIncomeW,
                                color = SuccessGreen
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (activeListing != null) strings.askingPriceLabel else strings.currentValueLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            WAmountText(
                                amountW = activeListing?.askingPriceW ?: parcel.currentGameValueW,
                                color = WarningAmber
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isOwner) {
                            Button(
                                onClick = { onOpenCivilizationDetail(parcel.parcelId) },
                                colors = ButtonDefaults.buttonColors(containerColor = VioletAccent, contentColor = Color(0xFF0A1026)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("inspector_upgrade_button")
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.civilizationDetailTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (!parcel.listedForSale) {
                                OutlinedButton(
                                    onClick = {
                                        listingDialogParcel = parcel
                                        askingPriceInput = parcel.currentGameValueW.toInt().toString()
                                    },
                                    border = BorderStroke(1.2.dp, WarningAmber),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WarningAmber),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("inspector_sell_button")
                                ) {
                                    Icon(Icons.Outlined.Sell, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.listForSaleButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        } else if (activeListing != null) {
                            val canAfford = uiState.balanceW >= activeListing.askingPriceW
                            Button(
                                onClick = { buyConfirmListing = activeListing },
                                enabled = canAfford && !uiState.isActionRunning,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SuccessGreen,
                                    contentColor = Color(0xFF061326)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(48.dp)
                                    .testTag("inspector_buy_now_button")
                            ) {
                                Icon(Icons.Outlined.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${strings.buyNowButton} • ${EconomyConfig.formatW(activeListing.askingPriceW)}",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { inspectedParcelId = null },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp)
                            ) {
                                Text(strings.inspectNewSelectionButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { inspectedParcelId = null },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(strings.inspectNewSelectionButton)
                            }
                        }
                    }
                }
            } else if (selectedGeometry == null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = hudSurfaceColor,
                    border = BorderStroke(1.2.dp, CyanAccent.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val promptText = when {
                                drawMode == ParcelDrawMode.POINT_PRESET -> strings.selectPointPrompt
                                firstCorner == null -> strings.tapFirstCornerPrompt
                                else -> strings.tapSecondCornerPrompt
                            }
                            Text(
                                text = promptText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = CyanAccent,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = strings.baseRateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber
                            )
                        }
                        if (drawMode == ParcelDrawMode.POINT_PRESET) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${strings.parcelWidthMeters}: ${widthMeters.toInt()}m",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Slider(
                                        value = widthMeters.toFloat(),
                                        onValueChange = { widthMeters = it.toDouble() },
                                        valueRange = 100f..2000f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = CyanAccent,
                                            activeTrackColor = ElectricBlue
                                        )
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${strings.parcelHeightMeters}: ${heightMeters.toInt()}m",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Slider(
                                        value = heightMeters.toFloat(),
                                        onValueChange = { heightMeters = it.toDouble() },
                                        valueRange = 100f..2000f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = VioletAccent,
                                            activeTrackColor = VioletAccent
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val geom = selectedGeometry!!
                val areaSqM = GeoMath.computeGeodesicAreaSqMeters(geom)
                val lvl1BaseIncomeW = uiState.civilizationLevels
                    .firstOrNull { it.level == 1L }?.hourlyIncomeW ?: 1.0
                val valuation = remember(
                    geom,
                    uiState.baseReferencePriceW,
                    uiState.standardParcelAreaSqM,
                    uiState.resolvedPlaceSignal,
                    uiState.geoZones,
                    fallbackLocationName,
                    lvl1BaseIncomeW
                ) {
                    DynamicGeoPricing.evaluate(
                        geometry = geom,
                        basePricePerKm2W = uiState.baseReferencePriceW,
                        standardAreaSqM = uiState.standardParcelAreaSqM,
                        placeSignal = uiState.resolvedPlaceSignal,
                        geoZones = uiState.geoZones,
                        fallbackLocationName = fallbackLocationName,
                        baseHourlyIncomeW = lvl1BaseIncomeW
                    )
                }
                val hasOverlap = uiState.allParcels.any { GeoMath.overlaps(geom, it.toGeometry()) }
                val hasFunds = uiState.balanceW >= valuation.priceW

                WorldlotCard(
                    modifier = Modifier.fillMaxWidth(),
                    highlighted = !hasOverlap,
                    accentColor = if (hasOverlap) ErrorCrimson else SuccessGreen
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (uiState.isResolvingPlace) strings.evaluatingLocation else valuation.resolvedPlaceName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${valuation.zoneName} • ${valuation.dataSourceLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyanAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                selectedGeometry = null
                                firstCorner = null
                                onSelectSearchLocation(null)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("clear_parcel_selection_button")
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = strings.cancelSelection)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TerritoryTierBadge(
                            tier = valuation.tier,
                            tierLabel = valuation.tierLabel(uiState.activeLanguage),
                            multiplier = valuation.multiplier
                        )
                        Text(
                            text = strings.baseRateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = strings.surfaceAreaLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = GeoMath.formatArea(areaSqM, uiState.activeLanguage),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = GameNumericFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = strings.hourlyIncomeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "+${EconomyConfig.formatW(valuation.hourlyIncomeW)}/h",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = GameNumericFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = SuccessGreen
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = strings.estimatedValueLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            WAmountText(
                                amountW = valuation.estimatedValueW,
                                color = VioletAccent
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = strings.estimatedPriceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            WAmountText(
                                amountW = valuation.priceW,
                                color = WarningAmber
                            )
                        }
                    }

                    if (hasOverlap) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.overlapDetectedError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (!hasFunds) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.insufficientBalanceError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedGeometry = null
                                firstCorner = null
                                onSelectSearchLocation(null)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(strings.cancelSelection, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                onPurchaseParcel(
                                    geom,
                                    valuation.resolvedPlaceName,
                                    valuation.multiplier
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            enabled = !hasOverlap && hasFunds && !uiState.isActionRunning,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SuccessGreen,
                                contentColor = Color(0xFF061326)
                            ),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("confirm_purchase_parcel_button")
                        ) {
                            if (uiState.isActionRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color(0xFF061326),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Outlined.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.confirmPurchase, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    listingDialogParcel?.let { parcel ->
        AlertDialog(
            onDismissRequest = { listingDialogParcel = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.listForSaleButton) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(parcel.locationName, style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = askingPriceInput,
                        onValueChange = { askingPriceInput = it },
                        label = { Text(strings.enterAskingPrice) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.testTag("map_listing_price_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val price = askingPriceInput.toDoubleOrNull()
                        if (price != null && price > 0) {
                            onCreateListing(parcel.parcelId, price)
                            listingDialogParcel = null
                        }
                    },
                    modifier = Modifier.testTag("map_confirm_create_listing_button")
                ) {
                    Text(strings.submit)
                }
            },
            dismissButton = {
                TextButton(onClick = { listingDialogParcel = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    buyConfirmListing?.let { listing ->
        val balanceAfter = (uiState.balanceW - listing.askingPriceW).coerceAtLeast(0.0)
        AlertDialog(
            onDismissRequest = { buyConfirmListing = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(strings.confirmBuyNowTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(listing.locationName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(strings.confirmBuyNowMessage, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${strings.askingPriceLabel}: ${EconomyConfig.formatW(listing.askingPriceW)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = WarningAmber
                    )
                    Text(
                        text = "${strings.balanceAfterPurchaseLabel}: ${EconomyConfig.formatW(balanceAfter)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SuccessGreen
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onBuyListedParcelNow(listing.listingId)
                        buyConfirmListing = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SuccessGreen,
                        contentColor = Color(0xFF061326)
                    ),
                    modifier = Modifier.testTag("map_confirm_buy_now_button")
                ) {
                    Text(strings.buyNowButton, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { buyConfirmListing = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun buildParcelsFeatureCollection(
    parcels: List<Parcel>,
    levels: List<CivilizationLevelConfig>,
    currentUserId: String
): FeatureCollection {
    val features = parcels.map { parcel ->
        val lvlColor = levels.firstOrNull { it.level == parcel.civilizationLevel }?.colorHex ?: "#2196FF"
        val borderColor = when {
            parcel.listedForSale -> "#22E6A0"
            parcel.ownerId == currentUserId -> "#24E5FF"
            else -> "#FFC857"
        }
        val ring = parcel.toGeometry().toPolygonRing().map { Point.fromLngLat(it.lng, it.lat) }
        Feature.fromGeometry(Polygon.fromLngLats(listOf(ring))).apply {
            addStringProperty("parcelId", parcel.parcelId)
            addStringProperty("fillColor", lvlColor)
            addStringProperty("borderColor", borderColor)
        }
    }
    return FeatureCollection.fromFeatures(features)
}

private fun buildSelectionFeatureCollection(geometry: ParcelGeometry?): FeatureCollection {
    if (geometry == null) return FeatureCollection.fromFeatures(emptyList())
    val ring = geometry.toPolygonRing().map { Point.fromLngLat(it.lng, it.lat) }
    val feature = Feature.fromGeometry(Polygon.fromLngLats(listOf(ring)))
    return FeatureCollection.fromFeatures(listOf(feature))
}
