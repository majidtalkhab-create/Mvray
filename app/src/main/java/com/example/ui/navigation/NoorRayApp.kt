package com.example.ui.navigation

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AddConfigScreen
import com.example.ui.screens.ConnectionDetailsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.ServerListScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.theme.NoorRayTheme
import com.example.ui.viewmodel.NoorRayViewModel

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val SERVERS = "servers"
    const val SUBSCRIPTIONS = "subscriptions"
    const val SETTINGS = "settings"
    const val ADD_CONFIG = "add_config"
    const val QR_SCANNER = "qr_scanner"
    const val CONNECTION_DETAILS = "connection_details"
    const val ABOUT = "about"
}

private data class TopLevelTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun NoorRayApp(viewModel: NoorRayViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val activeServer by viewModel.activeServer.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val publicIp by viewModel.publicIp.collectAsStateWithLifecycle()
    val serverListState by viewModel.serverListUiState.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val isRefreshingSubs by viewModel.isRefreshingSubscriptions.collectAsStateWithLifecycle()
    val sanitizedLogs by viewModel.sanitizedLogs.collectAsStateWithLifecycle()
    val compiledSanitizedJson by viewModel.compiledSanitizedJson.collectAsStateWithLifecycle()

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onVpnPermissionGranted(context)
        } else {
            viewModel.onVpnPermissionDenied()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Proceed whether granted or not; VPN tunnel still operates safely */ }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val tabs = remember {
        listOf(
            TopLevelTab(Routes.HOME, "خانه", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
            TopLevelTab(Routes.SERVERS, "سرورها", Icons.Rounded.Dns, Icons.Outlined.Dns, "nav_servers"),
            TopLevelTab(Routes.SUBSCRIPTIONS, "اشتراک‌ها", Icons.Rounded.Link, Icons.Outlined.Link, "nav_subscriptions"),
            TopLevelTab(Routes.SETTINGS, "تنظیمات", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showTopLevelNav = currentRoute in setOf(
        Routes.HOME,
        Routes.SERVERS,
        Routes.SUBSCRIPTIONS,
        Routes.SETTINGS
    )

    val layoutDirection = if (settings.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    fun handleToggleVpn() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val consentIntent = viewModel.requestConnectOrDisconnect(context)
        if (consentIntent != null) {
            vpnPermissionLauncher.launch(consentIntent)
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    NoorRayTheme(themeMode = settings.themeMode) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (showTopLevelNav && !useNavigationRail) {
                            NavigationBar {
                                tabs.forEach { tab ->
                                    val selected = backStackEntry?.destination?.hierarchy?.any { it.route == tab.route } == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag(tab.testTag)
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
                        if (showTopLevelNav && useNavigationRail) {
                            NavigationRail {
                                tabs.forEach { tab ->
                                    val selected = backStackEntry?.destination?.hierarchy?.any { it.route == tab.route } == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = Routes.SPLASH,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable(Routes.SPLASH) {
                                SplashScreen(
                                    onFinished = {
                                        val next = if (settings.onboardingCompleted) Routes.HOME else Routes.ONBOARDING
                                        navController.navigate(next) {
                                            popUpTo(Routes.SPLASH) { inclusive = true }
                                        }
                                    }
                                )
                            }

                            composable(Routes.ONBOARDING) {
                                OnboardingScreen(
                                    onComplete = {
                                        viewModel.setOnboardingCompleted(true)
                                        navController.navigate(Routes.HOME) {
                                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                                        }
                                    }
                                )
                            }

                            composable(Routes.HOME) {
                                HomeScreen(
                                    connectionState = connectionState,
                                    activeServer = activeServer,
                                    stats = stats,
                                    publicIp = publicIp,
                                    settings = settings,
                                    onToggleConnect = ::handleToggleVpn,
                                    onOpenServers = { navigateTopLevel(Routes.SERVERS) },
                                    onOpenAddConfig = { navController.navigate(Routes.ADD_CONFIG) },
                                    onOpenConnectionDetails = { navController.navigate(Routes.CONNECTION_DETAILS) },
                                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                                    onRefreshPublicIp = viewModel::refreshPublicIp
                                )
                            }

                            composable(Routes.SERVERS) {
                                ServerListScreen(
                                    uiState = serverListState,
                                    activeServerId = activeServer?.id,
                                    connectionState = connectionState,
                                    onSelectServer = { srv ->
                                        viewModel.selectActiveServer(srv.id)
                                        viewModel.emitMessage("سرور «${srv.name}» به عنوان سرور پیش‌فرض انتخاب شد.")
                                    },
                                    onTestServerPing = viewModel::testSingleServerPing,
                                    onTestAllPings = viewModel::testAllServersPing,
                                    onDetectServerCountry = { srv -> viewModel.detectSingleServerCountry(srv) },
                                    onDetectAllCountries = viewModel::detectAllServersCountry,
                                    onRemoveDuplicates = viewModel::removeDuplicates,
                                    onRenameServer = viewModel::renameServer,
                                    onDeleteServer = viewModel::deleteServer,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onSelectGroup = viewModel::selectGroup,
                                    onSelectSort = viewModel::selectSortOption,
                                    onOpenAddConfig = { navController.navigate(Routes.ADD_CONFIG) },
                                    onCopiedNotice = viewModel::emitMessage
                                )
                            }

                            composable(Routes.SUBSCRIPTIONS) {
                                SubscriptionsScreen(
                                    subscriptions = subscriptions,
                                    isRefreshing = isRefreshingSubs,
                                    onAddSubscription = { name, url, auto ->
                                        viewModel.addSubscription(name, url, auto)
                                    },
                                    onRefreshSubscription = viewModel::refreshSubscription,
                                    onRefreshAll = viewModel::refreshAllSubscriptions,
                                    onToggleAutoUpdate = viewModel::toggleSubscriptionAutoUpdate,
                                    onDeleteSubscription = viewModel::deleteSubscription
                                )
                            }

                            composable(Routes.SETTINGS) {
                                SettingsScreen(
                                    settings = settings,
                                    onThemeModeChange = viewModel::setThemeMode,
                                    onLanguageChange = viewModel::setLanguage,
                                    onKillSwitchChange = viewModel::setKillSwitch,
                                    onIpv6Change = viewModel::setIpv6Enabled,
                                    onDnsLeakProtectionChange = viewModel::setDnsLeakProtection,
                                    onSaveDns = viewModel::setDnsServers,
                                    onRoutingModeChange = viewModel::setRoutingMode,
                                    onFragmentationChange = viewModel::setFragmentation,
                                    onAutoUpdateSubsChange = viewModel::setAutoUpdateSubscriptions,
                                    onOpenAbout = { navController.navigate(Routes.ABOUT) }
                                )
                            }

                            composable(Routes.ADD_CONFIG) {
                                AddConfigScreen(
                                    onBack = { navController.popBackStack() },
                                    onOpenQrScanner = { navController.navigate(Routes.QR_SCANNER) },
                                    onOpenSubscriptions = {
                                        navController.popBackStack()
                                        navigateTopLevel(Routes.SUBSCRIPTIONS)
                                    },
                                    onImportRawText = { raw, group ->
                                        viewModel.importRawText(raw, group) {
                                            navController.popBackStack()
                                        }
                                    },
                                    onSaveManualServer = { srv ->
                                        viewModel.saveManualServer(srv) {
                                            navController.popBackStack()
                                        }
                                    },
                                    onShowMessage = viewModel::emitMessage
                                )
                            }

                            composable(Routes.QR_SCANNER) {
                                QrScannerScreen(
                                    onBack = { navController.popBackStack() },
                                    onQrScanned = { payload ->
                                        viewModel.importRawText(payload, "اسکن QR") {
                                            navController.popBackStack(Routes.SERVERS, inclusive = false)
                                        }
                                    }
                                )
                            }

                            composable(Routes.CONNECTION_DETAILS) {
                                val jsonPreview = compiledSanitizedJson.ifBlank {
                                    viewModel.generateSanitizedPreviewForActive()
                                }
                                ConnectionDetailsScreen(
                                    connectionState = connectionState,
                                    activeServer = activeServer,
                                    stats = stats,
                                    publicIp = publicIp,
                                    settings = settings,
                                    sanitizedLogs = sanitizedLogs,
                                    sanitizedXrayJson = jsonPreview,
                                    onBack = { navController.popBackStack() },
                                    onCopiedNotice = viewModel::emitMessage
                                )
                            }

                            composable(Routes.ABOUT) {
                                AboutScreen(
                                    onBack = { navController.popBackStack() },
                                    onReplayOnboarding = {
                                        navController.navigate(Routes.ONBOARDING)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
