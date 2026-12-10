package com.example

import android.Manifest
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.prefs.LocalUiStrings
import com.example.data.prefs.stringsForLanguage
import com.example.ui.components.DirectPrinterPickerDialog
import com.example.ui.components.LivePrintModal
import com.example.ui.components.PrintGoSplashScreen
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.ConnectPrinterScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.IdCardMakerScreen
import com.example.ui.screens.PassportStudioScreen
import com.example.ui.screens.PdfToolsScreen
import com.example.ui.screens.PhotoEditorScreen
import com.example.ui.screens.PrintDocumentsScreen
import com.example.ui.screens.PrintHistoryScreen
import com.example.ui.screens.PrintPhotosScreen
import com.example.ui.screens.QrPrintingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PrintGoTheme
import com.example.ui.viewmodel.PrintGoViewModel

class MainActivity : ComponentActivity() {
    private val printGoViewModel: PrintGoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        setContent {
            PrintGoApp(viewModel = printGoViewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                printGoViewModel.handleUsbDeviceAttached(device)
            }
            Intent.ACTION_SEND -> {
                val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    printGoViewModel.handleSharedUri(uri, intent.type)
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri != null) {
                    printGoViewModel.handleSharedUri(uri, intent.type)
                }
            }
        }
    }
}

private data class TopLevelTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun PrintGoApp(viewModel: PrintGoViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val savedPrinters by viewModel.savedPrinters.collectAsStateWithLifecycle()
    val defaultPrinter by viewModel.defaultPrinter.collectAsStateWithLifecycle()
    val printHistory by viewModel.printHistory.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val discoveredWifi by viewModel.discoveredWifiPrinters.collectAsStateWithLifecycle()
    val isWifiScanning by viewModel.isWifiScanning.collectAsStateWithLifecycle()
    val wifiScanStatus by viewModel.wifiScanStatus.collectAsStateWithLifecycle()
    val wifiScanProgress by viewModel.wifiScanProgress.collectAsStateWithLifecycle()
    val useThermalEscPos by viewModel.useThermalEscPos.collectAsStateWithLifecycle()
    val isAutoSettingUp by viewModel.isAutoSettingUp.collectAsStateWithLifecycle()
    val autoSetupStatus by viewModel.autoSetupStatus.collectAsStateWithLifecycle()
    val usbPrinters by viewModel.usbPrinters.collectAsStateWithLifecycle()
    val usbMessage by viewModel.usbMessage.collectAsStateWithLifecycle()
    val probeFeedback by viewModel.probeFeedback.collectAsStateWithLifecycle()
    val livePrintState by viewModel.livePrintState.collectAsStateWithLifecycle()
    val queuedJobForPicker by viewModel.queuedJobForPicker.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()

    var showSplash by rememberSaveable { mutableStateOf(true) }

    // Android 13+ notification permission for printing completed & error notifications
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(showSplash) {
        if (!showSplash && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val localizedStrings = stringsForLanguage(settings.language)

    PrintGoTheme(themeStyle = settings.themeStyle) {
        CompositionLocalProvider(LocalUiStrings provides localizedStrings) {
            if (showSplash) {
                PrintGoSplashScreen(onFinished = { showSplash = false })
            } else {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route ?: AppRoute.DASHBOARD

                val topTabs = listOf(
                    TopLevelTab(AppRoute.DASHBOARD, localizedStrings.dashboard, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
                    TopLevelTab(AppRoute.CONNECT_PRINTER, localizedStrings.printers, Icons.Filled.Print, Icons.Outlined.Print, "nav_printers"),
                    TopLevelTab(AppRoute.PRINT_HISTORY, localizedStrings.history, Icons.Filled.History, Icons.Outlined.History, "nav_history"),
                    TopLevelTab(AppRoute.SETTINGS, localizedStrings.settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
                )
                val isTopLevel = topTabs.any { it.route == currentRoute }

                fun navigateTopTab(route: String) {
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavigationRail = maxWidth >= 600.dp

                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            if (isTopLevel && !useNavigationRail) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 4.dp
                                ) {
                                    topTabs.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateTopTab(tab.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                            ),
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
                            if (isTopLevel && useNavigationRail) {
                                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                                    topTabs.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateTopTab(tab.route) },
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
                                startDestination = AppRoute.DASHBOARD,
                                modifier = Modifier.weight(1f)
                            ) {
                                composable(AppRoute.DASHBOARD) {
                                    DashboardScreen(
                                        defaultPrinter = defaultPrinter,
                                        settings = settings,
                                        recentHistory = recentHistory,
                                        isAutoSettingUp = isAutoSettingUp,
                                        autoSetupStatus = autoSetupStatus,
                                        onSelectTheme = { viewModel.setThemeStyle(it) },
                                        onAutoSetupPrinter = { viewModel.runAutoPrinterSetup(userInitiated = true) },
                                        onNavigate = { route ->
                                            if (topTabs.any { it.route == route }) {
                                                navigateTopTab(route)
                                            } else {
                                                navController.navigate(route)
                                            }
                                        },
                                        onPrintTestPage = { viewModel.printDiagnosticTestPage() }
                                    )
                                }

                                composable(AppRoute.CONNECT_PRINTER) {
                                    ConnectPrinterScreen(
                                        savedPrinters = savedPrinters,
                                        discoveredWifiPrinters = discoveredWifi,
                                        isWifiScanning = isWifiScanning,
                                        wifiScanStatus = wifiScanStatus,
                                        wifiScanProgress = wifiScanProgress,
                                        usbPrinters = usbPrinters,
                                        probeFeedback = probeFeedback,
                                        usbMessage = usbMessage,
                                        defaultPort = settings.wifiDefaultPort,
                                        useThermalEscPos = useThermalEscPos,
                                        isAutoSettingUp = isAutoSettingUp,
                                        autoSetupStatus = autoSetupStatus,
                                        onAutoSetupPrinter = { viewModel.runAutoPrinterSetup(userInitiated = true) },
                                        onToggleThermalEscPos = { viewModel.setUseThermalEscPos(it) },
                                        onStartWifiScan = { viewModel.startWifiScan() },
                                        onStopWifiScan = { viewModel.stopWifiScan() },
                                        onConnectWifiDiscovered = { viewModel.connectDiscoveredWifiPrinter(it) },
                                        onAddManualWifi = { name, host, port, proto, ipp ->
                                            viewModel.addManualWifiPrinter(name, host, port, proto, ipp)
                                        },
                                        onScanUsb = { viewModel.scanUsb(it) },
                                        onConnectUsb = { viewModel.connectUsbPrinter(it) },
                                        onSelectSaved = { viewModel.selectSavedPrinter(it) },
                                        onTestSaved = { viewModel.testSavedPrinter(it) },
                                        onDeleteSaved = { viewModel.deleteSavedPrinter(it) },
                                        onPrintTestPage = { viewModel.printDiagnosticTestPage() }
                                    )
                                }

                                composable(AppRoute.PRINT_HISTORY) {
                                    PrintHistoryScreen(
                                        history = printHistory,
                                        onReprintFile = { file, name, type, pages ->
                                            viewModel.printPdfFile(file, name, type, pages)
                                        },
                                        onDeleteItem = { viewModel.deleteHistoryItem(it) },
                                        onClearAll = { viewModel.clearAllHistory() }
                                    )
                                }

                                composable(AppRoute.SETTINGS) {
                                    SettingsScreen(
                                        settings = settings,
                                        defaultPrinter = defaultPrinter,
                                        storageStats = storageStats,
                                        onSelectTheme = { viewModel.setThemeStyle(it) },
                                        onSelectPaperSize = { viewModel.setPaperSize(it) },
                                        onSelectPrintQuality = { viewModel.setPrintQuality(it) },
                                        onSelectColorMode = { viewModel.setColorMode(it) },
                                        onSelectLanguage = { viewModel.setLanguage(it) },
                                        onToggleWifiAutoDiscovery = { viewModel.setWifiAutoDiscovery(it) },
                                        onTogglePreferIpp = { viewModel.setPreferIpp(it) },
                                        onSetDefaultPort = { viewModel.setWifiDefaultPort(it) },
                                        onToggleUsbAutoDetect = { viewModel.setUsbAutoDetect(it) },
                                        onSetCopies = { viewModel.setCopies(it) },
                                        onOpenPrinters = { navigateTopTab(AppRoute.CONNECT_PRINTER) },
                                        onRefreshStorage = { viewModel.refreshStorageStats() },
                                        onClearCache = { viewModel.clearTempCache() },
                                        onClearExports = { viewModel.clearExportedFiles() }
                                    )
                                }

                                composable(AppRoute.PRINT_DOCUMENTS) {
                                    PrintDocumentsScreen(
                                        defaultPrinter = defaultPrinter,
                                        settings = settings,
                                        onColorModeChange = { viewModel.setColorMode(it) },
                                        onCopiesChange = { viewModel.setCopies(it) },
                                        onPrintPdf = { file, name, type, pages ->
                                            viewModel.printPdfFile(file, name, type, pages)
                                        },
                                        onPrintTextDocument = { title, body ->
                                            viewModel.printTextDocument(title, body)
                                        },
                                        onPrintTestPage = { viewModel.printDiagnosticTestPage() },
                                        onSwitchPrinter = { navigateTopTab(AppRoute.CONNECT_PRINTER) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(AppRoute.PRINT_PHOTOS) {
                                    PrintPhotosScreen(
                                        defaultPrinter = defaultPrinter,
                                        settings = settings,
                                        onPaperSizeChange = { viewModel.setPaperSize(it) },
                                        onColorModeChange = { viewModel.setColorMode(it) },
                                        onPrintBitmap = { bmp, name, type ->
                                            viewModel.printBitmap(bmp, name, type)
                                        },
                                        onPrintPdf = { file, name, type, pages ->
                                            viewModel.printPdfFile(file, name, type, pages)
                                        },
                                        onOpenPhotoEditor = { navController.navigate(AppRoute.PHOTO_EDITOR) },
                                        onSwitchPrinter = { navigateTopTab(AppRoute.CONNECT_PRINTER) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(AppRoute.PHOTO_EDITOR) {
                                    PhotoEditorScreen(
                                        defaultPrinter = defaultPrinter,
                                        settings = settings,
                                        onPrintBitmap = { bmp, name, type ->
                                            viewModel.printBitmap(bmp, name, type)
                                        },
                                        onSwitchPrinter = { navigateTopTab(AppRoute.CONNECT_PRINTER) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(AppRoute.PASSPORT_STUDIO) {
                                    PassportStudioScreen(
                                        defaultPrinter = defaultPrinter,
                                        settings = settings,
                                        onPrintBitmap = { bmp, name, type ->
                                            viewModel.printBitmap(bmp, name, type)
                                        },
                                        onSwitchPrinter = { navigateTopTab(AppRoute.CONNECT_PRINTER) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(AppRoute.ID_CARD_MAKER) {
                                    IdCardMakerScreen(
                                        defaultPrinter = defaultPrinter,
                                        settings = settings,
                                        onPrintBitmap = { bmp, name, type ->
                                            viewModel.printBitmap(bmp, name, type)
                                        },
                                        onSwitchPrinter = { navigateTopTab(AppRoute.CONNECT_PRINTER) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(AppRoute.PDF_TOOLS) {
                                    PdfToolsScreen(
                                        defaultPrinter = defaultPrinter,
                                        settings = settings,
                                        onPrintPdf = { file, name, type, pages ->
                                            viewModel.printPdfFile(file, name, type, pages)
                                        },
                                        onSwitchPrinter = { navigateTopTab(AppRoute.CONNECT_PRINTER) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(AppRoute.QR_PRINTING) {
                                    QrPrintingScreen(
                                        defaultPrinter = defaultPrinter,
                                        settings = settings,
                                        onPrintBitmap = { bmp, name, type ->
                                            viewModel.printBitmap(bmp, name, type)
                                        },
                                        onPrintPdf = { file, name, type, pages ->
                                            viewModel.printPdfFile(file, name, type, pages)
                                        },
                                        onSwitchPrinter = { navigateTopTab(AppRoute.CONNECT_PRINTER) },
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }
                        }
                    }

                    // In-App Direct Printer Picker Dialog (opens automatically if printing with no Wi-Fi/USB printer yet)
                    DirectPrinterPickerDialog(
                        queuedJob = queuedJobForPicker,
                        savedPrinters = savedPrinters,
                        discoveredWifi = discoveredWifi,
                        usbPrinters = usbPrinters,
                        isWifiScanning = isWifiScanning,
                        wifiScanStatus = wifiScanStatus,
                        onStartWifiScan = { viewModel.startWifiScan() },
                        onScanUsb = { viewModel.scanUsb(false) },
                        onSelectSavedPrinter = { viewModel.selectSavedPrinter(it, dispatchPendingJob = true) },
                        onSelectDiscoveredWifi = { viewModel.connectDiscoveredWifiPrinter(it, dispatchPendingJob = true) },
                        onSelectUsbPrinter = { viewModel.connectUsbPrinter(it, dispatchPendingJob = true) },
                        onConnectManualWifiAndPrint = { name, host, port, proto, thermal ->
                            viewModel.addManualWifiPrinter(
                                name = name,
                                host = host,
                                port = port,
                                protocol = proto,
                                dispatchPendingJob = true,
                                thermalMode = thermal
                            )
                        },
                        onDismiss = { viewModel.dismissDirectPrinterPicker() }
                    )

                    // Global Live Direct Printing Modal Overlay (works from every screen)
                    LivePrintModal(
                        state = livePrintState,
                        onPause = { viewModel.livePrintEngine.pause() },
                        onResume = { viewModel.livePrintEngine.resume() },
                        onCancel = { viewModel.livePrintEngine.cancel() },
                        onRetry = { viewModel.livePrintEngine.retry() },
                        onSwitchDirectPrinter = { viewModel.switchDirectPrinterForLastJob() },
                        onDismiss = { viewModel.livePrintEngine.dismiss() }
                    )
                }
            }
        }
    }
}
