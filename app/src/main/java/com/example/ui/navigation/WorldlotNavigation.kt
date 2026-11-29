package com.example.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.core.economy.EconomyConfig
import com.example.core.i18n.LocalStrings
import com.example.core.i18n.stringsFor
import com.example.data.remote.CloudFunctionsClient
import com.example.data.remote.GeocodingClient
import com.example.data.repository.AuthHelper
import com.example.data.repository.LocalAppPreferences
import com.example.data.repository.SettingsRepository
import com.example.data.repository.WorldlotRepository
import com.example.data.repository.authStateFlow
import com.example.ui.auth.AuthScreen
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.WorldlotBrandHeader
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.CivilizationDetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MarketplaceScreen
import com.example.ui.screens.MyLandsScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.screens.WorldMapScreen
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GameNumericFontFamily
import com.example.ui.viewmodel.WorldlotUiState
import com.example.ui.viewmodel.WorldlotViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

object WorldlotRoutes {
    const val HOME = "home"
    const val WORLD_MAP = "world_map"
    const val MY_LANDS = "my_lands"
    const val MARKETPLACE = "marketplace"
    const val WALLET = "wallet"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val NOTIFICATIONS = "notifications"
    const val ADMIN = "admin"
    const val CIVILIZATION_DETAIL = "civilization/{parcelId}"

    fun civilizationDetail(parcelId: String) = "civilization/$parcelId"
}

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun WorldlotRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsRepo = remember(context) { SettingsRepository(context.applicationContext) }
    val localPrefs by settingsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = LocalAppPreferences())
    val currentUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val user = currentUser
    if (user == null) {
        val authStrings = stringsFor(localPrefs.language)
        CompositionLocalProvider(LocalStrings provides authStrings) {
            AuthScreen(
                selectedLanguage = localPrefs.language,
                onLanguageSelected = { lang ->
                    scope.launch { settingsRepo.setLanguage(lang) }
                },
                onAuthSuccess = { }
            )
        }
    } else {
        key(user.uid) {
            AuthenticatedWorldlotApp(
                currentUserId = user.uid,
                settingsRepository = settingsRepo
            )
        }
    }
}

@Composable
private fun AuthenticatedWorldlotApp(
    currentUserId: String,
    settingsRepository: SettingsRepository
) {
    val viewModel: WorldlotViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                WorldlotViewModel(
                    repository = WorldlotRepository(db, Firebase.auth, settingsRepository),
                    settingsRepository = settingsRepository,
                    geocodingClient = GeocodingClient(),
                    cloudFunctionsClient = CloudFunctionsClient(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppForegrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activeStrings = stringsFor(uiState.activeLanguage)

    CompositionLocalProvider(LocalStrings provides activeStrings) {
        when {
            uiState.isInitializing -> {
                LoadingStateView(message = activeStrings.loading)
            }
            uiState.streamError != null -> {
                ErrorStateView(
                    message = "${activeStrings.errorPrefix}${uiState.streamError}",
                    onRetry = { viewModel.retryInitialization() }
                )
            }
            uiState.shouldShowOnboarding -> {
                OnboardingScreen(
                    startingBalanceW = uiState.balanceW,
                    onFinish = { viewModel.completeOnboarding() }
                )
            }
            else -> {
                MainWorldlotShell(
                    uiState = uiState,
                    currentUserId = currentUserId,
                    viewModel = viewModel
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainWorldlotShell(
    uiState: WorldlotUiState,
    currentUserId: String,
    viewModel: WorldlotViewModel
) {
    val strings = LocalStrings.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: WorldlotRoutes.HOME
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(uiState.snackbarMessage) {
        val code = uiState.snackbarMessage ?: return@LaunchedEffect
        val localized = when (code) {
            "OVERLAP" -> strings.overlapDetectedError
            "INSUFFICIENT_FUNDS" -> strings.insufficientBalanceError
            "NOTHING_TO_CLAIM" -> strings.nothingToClaimError
            "PARCEL_PURCHASED" -> "${strings.confirmPurchase} ✓"
            "PARCEL_UPGRADED" -> "${strings.upgradeCivilizationButton} ✓"
            "INCOME_CLAIMED" -> "${strings.claimPassiveIncome} ✓"
            "LISTING_CREATED" -> "${strings.listForSaleButton} ✓"
            "LISTING_CANCELLED" -> "${strings.cancelListingButton} ✓"
            "LISTING_BOUGHT" -> "${strings.buyNowButton} ✓"
            "WALLET_ADJUSTED" -> "${strings.adminAdjustBalanceButton} ✓"
            "GEO_ZONE_SAVED" -> "${strings.adminSaveGeoZoneButton} ✓"
            "OFFER_SUBMITTED" -> "${strings.makeOfferButton} ✓"
            "OFFER_UPDATED" -> "✓"
            "ADMIN_SEEDED" -> "✓"
            "BOTS_SEEDED" -> "${strings.adminSeedBotsButton} ✓"
            "BOT_TURN_DONE" -> "${strings.adminRunBotTurnButton} ✓"
            "MARKET_REFRESHED" -> "${strings.refreshMarketplaceAndBots} ✓"
            "SETTING_SAVED", "LEVEL_SAVED" -> "${strings.saveSettingButton} ✓"
            else -> code
        }
        snackbarHostState.showSnackbar(localized)
        viewModel.dismissSnackbar()
    }

    val allDestinations = listOf(
        NavDestinationItem(WorldlotRoutes.HOME, strings.navHome, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
        NavDestinationItem(WorldlotRoutes.WORLD_MAP, strings.navWorldMap, Icons.Filled.Explore, Icons.Outlined.Explore, "nav_world_map"),
        NavDestinationItem(WorldlotRoutes.MY_LANDS, strings.navMyLands, Icons.Filled.Landscape, Icons.Outlined.Landscape, "nav_my_lands"),
        NavDestinationItem(WorldlotRoutes.MARKETPLACE, strings.navMarketplace, Icons.Filled.Storefront, Icons.Outlined.Storefront, "nav_marketplace"),
        NavDestinationItem(WorldlotRoutes.WALLET, strings.navWallet, Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_wallet"),
        NavDestinationItem(WorldlotRoutes.PROFILE, strings.navProfile, Icons.Filled.Person, Icons.Outlined.Person, "nav_profile"),
        NavDestinationItem(WorldlotRoutes.SETTINGS, strings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
    )
    val phoneBottomDestinations = allDestinations.take(5)

    fun navigateSingleTop(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val barContainerColor = Color(0xFF132245)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = barContainerColor,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = {
                        WorldlotBrandHeader(showSlogan = false, compact = true)
                    },
                    actions = {
                        // Treasury W Pill
                        Surface(
                            onClick = { navigateSingleTop(WorldlotRoutes.WALLET) },
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF1D3263),
                            border = BorderStroke(1.2.dp, com.example.ui.theme.WarningAmber.copy(alpha = 0.72f)),
                            modifier = Modifier.testTag("topbar_balance_pill")
                        ) {
                            Text(
                                text = EconomyConfig.formatW(uiState.balanceW),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = GameNumericFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = com.example.ui.theme.WarningAmber
                            )
                        }

                        IconButton(
                            onClick = { navigateSingleTop(WorldlotRoutes.NOTIFICATIONS) },
                            modifier = Modifier.testTag("topbar_notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (uiState.unreadNotificationsCount > 0) {
                                        Badge { Text(uiState.unreadNotificationsCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Notifications,
                                    contentDescription = strings.navNotifications
                                )
                            }
                        }

                        if (!isWideScreen) {
                            IconButton(
                                onClick = { navigateSingleTop(WorldlotRoutes.PROFILE) },
                                modifier = Modifier.testTag("topbar_profile_button")
                            ) {
                                Icon(Icons.Outlined.Person, contentDescription = strings.navProfile)
                            }
                            IconButton(
                                onClick = { navigateSingleTop(WorldlotRoutes.SETTINGS) },
                                modifier = Modifier.testTag("topbar_settings_button")
                            ) {
                                Icon(Icons.Outlined.Settings, contentDescription = strings.navSettings)
                            }
                        }

                        if (uiState.isServerAdmin) {
                            IconButton(
                                onClick = { navigateSingleTop(WorldlotRoutes.ADMIN) },
                                modifier = Modifier.testTag("topbar_admin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AdminPanelSettings,
                                    contentDescription = strings.navAdmin,
                                    tint = CyanAccent
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = barContainerColor,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        phoneBottomDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateSingleTop(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(dest.testTag),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyanAccent,
                                    selectedTextColor = CyanAccent,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.28f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = barContainerColor,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.size(8.dp))
                        allDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateSingleTop(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("${dest.testTag}_rail"),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CyanAccent,
                                    selectedTextColor = CyanAccent,
                                    indicatorColor = ElectricBlue.copy(alpha = 0.28f)
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = WorldlotRoutes.HOME,
                        enterTransition = { fadeIn(tween(150)) },
                        exitTransition = { fadeOut(tween(120)) },
                        popEnterTransition = { fadeIn(tween(150)) },
                        popExitTransition = { fadeOut(tween(120)) }
                    ) {
                        composable(WorldlotRoutes.HOME) {
                            HomeScreen(
                                uiState = uiState,
                                onNavigateMap = { navigateSingleTop(WorldlotRoutes.WORLD_MAP) },
                                onNavigateMyLands = { navigateSingleTop(WorldlotRoutes.MY_LANDS) },
                                onNavigateMarketplace = { navigateSingleTop(WorldlotRoutes.MARKETPLACE) },
                                onNavigateWallet = { navigateSingleTop(WorldlotRoutes.WALLET) },
                                onNavigateNotifications = { navigateSingleTop(WorldlotRoutes.NOTIFICATIONS) },
                                onReplayOnboarding = { viewModel.replayOnboarding() }
                            )
                        }
                        composable(WorldlotRoutes.WORLD_MAP) {
                            WorldMapScreen(
                                uiState = uiState,
                                currentUserId = currentUserId,
                                onSearchLocation = { q -> viewModel.searchLocations(q) },
                                onClearSearchResults = { viewModel.clearSearchResults() },
                                onResolveLocation = { lat, lng -> viewModel.resolveGeoContext(lat, lng) },
                                onSelectSearchLocation = { signal -> viewModel.setKnownPlaceSignal(signal) },
                                onPurchaseParcel = { geom, name, mult ->
                                    viewModel.purchaseParcel(geom, name, mult)
                                },
                                onClearMapFocus = { viewModel.clearMapFocus() },
                                onOpenCivilizationDetail = { parcelId ->
                                    navController.navigate(WorldlotRoutes.civilizationDetail(parcelId))
                                },
                                onCreateListing = { parcelId, price -> viewModel.createListing(parcelId, price) },
                                onBuyListedParcelNow = { listingId -> viewModel.buyListedParcelNow(listingId) }
                            )
                        }
                        composable(WorldlotRoutes.MY_LANDS) {
                            MyLandsScreen(
                                uiState = uiState,
                                onOpenWorldMap = { navigateSingleTop(WorldlotRoutes.WORLD_MAP) },
                                onFocusOnMap = { parcelId ->
                                    viewModel.focusParcelOnMap(parcelId)
                                    navigateSingleTop(WorldlotRoutes.WORLD_MAP)
                                },
                                onOpenCivilizationDetail = { parcelId ->
                                    navController.navigate(WorldlotRoutes.civilizationDetail(parcelId))
                                },
                                onClaimPassiveIncome = { viewModel.claimPassiveIncome() },
                                onCreateListing = { parcelId, price -> viewModel.createListing(parcelId, price) }
                            )
                        }
                        composable(
                            route = WorldlotRoutes.CIVILIZATION_DETAIL,
                            arguments = listOf(navArgument("parcelId") { type = NavType.StringType })
                        ) { entry ->
                            val parcelId = entry.arguments?.getString("parcelId").orEmpty()
                            CivilizationDetailScreen(
                                parcelId = parcelId,
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onUpgradeParcel = { id -> viewModel.upgradeParcel(id) }
                            )
                        }
                        composable(WorldlotRoutes.MARKETPLACE) {
                            MarketplaceScreen(
                                uiState = uiState,
                                currentUserId = currentUserId,
                                onBuyNow = { listingId -> viewModel.buyListedParcelNow(listingId) },
                                onCancelListing = { listingId -> viewModel.cancelListing(listingId) },
                                onFocusOnMap = { parcelId ->
                                    viewModel.focusParcelOnMap(parcelId)
                                    navigateSingleTop(WorldlotRoutes.WORLD_MAP)
                                },
                                onRefreshBots = { viewModel.refreshMarketplaceAndBots() }
                            )
                        }
                        composable(WorldlotRoutes.WALLET) {
                            WalletScreen(uiState = uiState)
                        }
                        composable(WorldlotRoutes.PROFILE) {
                            ProfileScreen(
                                uiState = uiState,
                                onUpdateUsername = { name, cb -> viewModel.updateUsername(name, cb) },
                                onRefreshBots = { viewModel.refreshMarketplaceAndBots() }
                            )
                        }
                        composable(WorldlotRoutes.SETTINGS) {
                            SettingsScreen(
                                uiState = uiState,
                                onSelectLanguage = { lang -> viewModel.setLanguage(lang) },
                                onReplayOnboarding = { viewModel.replayOnboarding() },
                                onOpenAdminPanel = { navigateSingleTop(WorldlotRoutes.ADMIN) },
                                onSignOut = {
                                    AuthHelper.signOut(credentialManager, scope)
                                }
                            )
                        }
                        composable(WorldlotRoutes.NOTIFICATIONS) {
                            NotificationsScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onMarkRead = { id -> viewModel.markNotificationRead(id) }
                            )
                        }
                        composable(WorldlotRoutes.ADMIN) {
                            AdminScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onRefreshAdminData = { viewModel.loadAdminData() },
                                onSeedDefaultConfig = { viewModel.adminSeedDefaultConfig() },
                                onUpdateSetting = { k, v, d -> viewModel.adminUpdateSetting(k, v, d) },
                                onUpdateCivilizationLevel = { cfg -> viewModel.adminUpdateCivilizationLevel(cfg) },
                                onAdjustUserWallet = { uid, delta, reason ->
                                    viewModel.adminAdjustUserWallet(uid, delta, reason)
                                },
                                onUpdateGeoZone = { zone -> viewModel.adminUpdateGeoZone(zone) },
                                onSeedBots = { viewModel.adminSeedBots() },
                                onRunBotTurn = { viewModel.adminRunBotTurn() },
                                onHardReset = { viewModel.adminHardResetAllData() }
                            )
                        }
                    }
                }
            }
        }
    }
}
