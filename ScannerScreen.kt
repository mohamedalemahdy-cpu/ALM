package com.hamoudi.obdscanner.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamoudi.obdscanner.bluetooth.Elm327BluetoothManager
import com.hamoudi.obdscanner.data.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AppRoute {
    HOME,
    UNIT_SELECT,
    SCAN_RESULTS,
    VEHICLE_INFO,
    CURRENT_CAR,
    HISTORY,
    BRAND_PROTOCOLS,
    VEHICLE_PROFILE_EDIT,
    BLUETOOTH_PAIR
}

@SuppressLint("MissingPermission")
@Composable
fun ScannerScreen(
    btManager: Elm327BluetoothManager,
    onRequestPermissions: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val systemDark = isSystemInDarkTheme()

    var language by remember { mutableStateOf(AppLanguage.EGYPTIAN) }
    var themeOption by remember { mutableStateOf(ThemeModeOption.SYSTEM_AUTO) }

    val isDark = when (themeOption) {
        ThemeModeOption.SYSTEM_AUTO -> systemDark
        ThemeModeOption.FORCE_DARK -> true
        ThemeModeOption.FORCE_LIGHT -> false
    }

    val bgColor = if (isDark) Color(0xFF050505) else Color(0xFFF7F8FA)
    val surfaceColor = if (isDark) Color(0xFF101216) else Color(0xFFFFFFFF)
    val textColor = if (isDark) Color(0xFFE6EAF0) else Color(0xFF14181F)
    val accentBlue = if (isDark) Color(0xFF3B82F6) else Color(0xFF1D4ED8)

    var btConnecting by remember { mutableStateOf(false) }
    var btConnected by remember { mutableStateOf(false) }
    var ecuConnecting by remember { mutableStateOf(false) }
    var ecuConnected by remember { mutableStateOf(false) }

    var route by remember { mutableStateOf(AppRoute.HOME) }
    var drawerOpen by remember { mutableStateOf(false) }

    var vehicleProfile by remember { mutableStateOf(VehicleProfile()) }
    var currentCar by remember { mutableStateOf(VehicleProfile()) }
    val historyList = remember { mutableStateListOf<HistoryRecord>() }

    val selectedUnitIds = remember { mutableStateListOf("engine") }
    var isScanning by remember { mutableStateOf(false) }
    val scanResults = remember { mutableStateListOf<DtcResultItem>() }
    var overflowMenuOpen by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf("") }

    var selectedBrand by remember { mutableStateOf(LocalDiagnosticStore.brandProtocols.first()) }
    var selectedManualProtocol by remember { mutableStateOf("0") }
    var pairedDevices by remember { mutableStateOf(btManager.getPairedDevices()) }

    fun nowStamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

    fun actionButtonLabel(): String = when (language) {
        AppLanguage.EGYPTIAN -> "دوس"
        AppLanguage.MSA -> "ابدأ"
        AppLanguage.ENGLISH -> "Scan"
    }

    fun unitDisplayName(unit: ControlUnit): String = when (language) {
        AppLanguage.EGYPTIAN -> unit.nameEg
        AppLanguage.MSA, AppLanguage.ENGLISH -> unit.nameEn
    }

    fun triggerAutoConnect() {
        onRequestPermissions()
        scope.launch {
            btConnecting = true
            btConnected = false
            ecuConnecting = false
            ecuConnected = false
            pairedDevices = btManager.getPairedDevices()
            val target = pairedDevices.firstOrNull {
                val n = it.name ?: ""
                n.contains("OBD", true) || n.contains("ELM", true) || n.contains("CH", true)
            } ?: pairedDevices.firstOrNull()

            if (target != null && btManager.connectToDevice(target)) {
                btConnecting = false
                btConnected = true
                ecuConnecting = true
                val sp = LocalDiagnosticStore.inferProtocolFromVehicle(currentCar)
                ecuConnected = btManager.initEcuProtocol(sp)
                ecuConnecting = false
            } else {
                btConnecting = false
                ecuConnecting = false
            }
        }
    }

    fun runScanOnSelectedUnits() {
        route = AppRoute.SCAN_RESULTS
        isScanning = true
        scanResults.clear()
        statusBanner = ""
        scope.launch {
            if (!ecuConnected && btConnected) {
                ecuConnecting = true
                val sp = LocalDiagnosticStore.inferProtocolFromVehicle(currentCar)
                ecuConnected = btManager.initEcuProtocol(sp)
                ecuConnecting = false
            }
            val chosen = LocalDiagnosticStore.controlUnits.filter { it.id in selectedUnitIds }
            val stamp = nowStamp()
            for (unit in chosen) {
                val codes = btManager.scanDtcsForHeader(unit.headerHex)
                for (c in codes) {
                    scanResults.add(
                        LocalDiagnosticStore.resolveDtc(
                            code = c,
                            unitName = unitDisplayName(unit),
                            language = language,
                            timestamp = stamp
                        )
                    )
                }
            }
            isScanning = false
        }
    }

    fun fetchVehicleInfo() {
        route = AppRoute.VEHICLE_INFO
        scope.launch {
            val rawVin = btManager.readVinFromEcu()
            val decoded = LocalDiagnosticStore.decodeVinInfo(rawVin, vehicleProfile)
            vehicleProfile = vehicleProfile.copy(
                vin = rawVin.takeIf { it.isNotBlank() } ?: vehicleProfile.vin,
                decodedInfo = decoded,
                recommendedProtocol = LocalDiagnosticStore.inferProtocolFromVehicle(vehicleProfile)
            )
        }
    }

    LaunchedEffect(Unit) {
        triggerAutoConnect()
    }

    ModalNavigationDrawer(
        drawerState = rememberDrawerState(
            initialValue = if (drawerOpen) DrawerValue.Open else DrawerValue.Closed,
            confirmStateChange = {
                drawerOpen = (it == DrawerValue.Open)
                true
            }
        ),
        gesturesEnabled = drawerOpen,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = surfaceColor,
                drawerContentColor = textColor
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "القائمة والإعدادات",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )

                    DrawerActionRow("الاقتران والبلوتوث", Icons.Default.Bluetooth) {
                        pairedDevices = btManager.getPairedDevices()
                        route = AppRoute.BLUETOOTH_PAIR
                        drawerOpen = false
                    }

                    DrawerActionRow("سيارتي الآن", Icons.Default.DirectionsCar) {
                        route = AppRoute.CURRENT_CAR
                        drawerOpen = false
                    }

                    DrawerActionRow("السجل", Icons.Default.History) {
                        route = AppRoute.HISTORY
                        drawerOpen = false
                    }

                    DrawerActionRow("شركات السيارات والبروتوكولات", Icons.Default.SettingsInputComponent) {
                        route = AppRoute.BRAND_PROTOCOLS
                        drawerOpen = false
                    }

                    DrawerActionRow("ملف العربية", Icons.Default.EditNote) {
                        route = AppRoute.VEHICLE_PROFILE_EDIT
                        drawerOpen = false
                    }

                    HorizontalDivider()

                    Text("اللغة", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = language == lang,
                                onClick = { language = lang },
                                label = {
                                    Text(
                                        text = when (lang) {
                                            AppLanguage.EGYPTIAN -> "مصري"
                                            AppLanguage.MSA -> "فصحى"
                                            AppLanguage.ENGLISH -> "EN"
                                        },
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }

                    Text("وضع الألوان", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = themeOption == ThemeModeOption.SYSTEM_AUTO,
                            onClick = { themeOption = ThemeModeOption.SYSTEM_AUTO },
                            label = { Text("تلقائي", maxLines = 1) }
                        )
                        FilterChip(
                            selected = themeOption == ThemeModeOption.FORCE_DARK,
                            onClick = { themeOption = ThemeModeOption.FORCE_DARK },
                            label = { Text("ليلي", maxLines = 1) }
                        )
                        FilterChip(
                            selected = themeOption == ThemeModeOption.FORCE_LIGHT,
                            onClick = { themeOption = ThemeModeOption.FORCE_LIGHT },
                            label = { Text("فاتح", maxLines = 1) }
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            containerColor = bgColor,
            topBar = {
                TopStatusBar(
                    surfaceColor = surfaceColor,
                    textColor = textColor,
                    accentBlue = accentBlue,
                    btConnecting = btConnecting,
                    btConnected = btConnected,
                    ecuConnecting = ecuConnecting,
                    ecuConnected = ecuConnected,
                    showScanMenu = route == AppRoute.SCAN_RESULTS,
                    overflowMenuOpen = overflowMenuOpen,
                    onToggleOverflow = { overflowMenuOpen = !overflowMenuOpen },
                    onResetEcu = {
                        overflowMenuOpen = false
                        scope.launch {
                            val chosen = LocalDiagnosticStore.controlUnits.filter { it.id in selectedUnitIds }
                            var ok = false
                            for (u in chosen) {
                                if (btManager.clearDtcsForHeader(u.headerHex)) ok = true
                            }
                            if (ok) scanResults.clear()
                            statusBanner = if (ok) "تمت إعادة تعيين الكمبيوتر" else "تعذر إتمام إعادة التعيين"
                        }
                    },
                    onRefreshScan = {
                        overflowMenuOpen = false
                        runScanOnSelectedUnits()
                    },
                    onSaveFaultsToHistory = {
                        overflowMenuOpen = false
                        if (scanResults.isNotEmpty()) {
                            val summary = currentCar.name.ifBlank {
                                currentCar.model.ifBlank { "سيارتي الآن" }
                            }
                            historyList.add(
                                0,
                                HistoryRecord(
                                    id = System.currentTimeMillis(),
                                    timestamp = nowStamp(),
                                    vehicleSummary = summary,
                                    faults = scanResults.toList()
                                )
                            )
                            statusBanner = "تم حفظ الأعطال في السجل"
                        }
                    },
                    onOpenDrawer = { drawerOpen = true },
                    onBackHome = { route = AppRoute.HOME }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
            ) {
                when (route) {
                    AppRoute.HOME -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PureIconTile(
                                    icon = Icons.Default.WarningAmber,
                                    iconTint = Color(0xFFEF4444),
                                    surfaceColor = surfaceColor,
                                    onClick = { route = AppRoute.UNIT_SELECT }
                                )
                                PureIconTile(
                                    icon = Icons.Default.DirectionsCar,
                                    iconTint = accentBlue,
                                    surfaceColor = surfaceColor,
                                    onClick = { fetchVehicleInfo() }
                                )
                            }
                        }
                    }

                    AppRoute.UNIT_SELECT -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(onClick = {
                                    selectedUnitIds.clear()
                                    selectedUnitIds.addAll(LocalDiagnosticStore.controlUnits.map { it.id })
                                }) {
                                    Text("تحديد الكل", color = accentBlue)
                                }
                                TextButton(onClick = { selectedUnitIds.clear() }) {
                                    Text("إلغاء التحديد", color = textColor)
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(LocalDiagnosticStore.controlUnits) { unit ->
                                    val checked = unit.id in selectedUnitIds
                                    Surface(
                                        color = surfaceColor,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, textColor.copy(alpha = 0.12f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (checked) selectedUnitIds.remove(unit.id)
                                                else selectedUnitIds.add(unit.id)
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(unitDisplayName(unit), color = textColor, fontSize = 16.sp)
                                            Checkbox(
                                                checked = checked,
                                                onClick = null
                                            )
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = { runScanOnSelectedUnits() },
                                enabled = selectedUnitIds.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(actionButtonLabel(), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    AppRoute.SCAN_RESULTS -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF040404), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            when {
                                isScanning -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.align(Alignment.Center),
                                        color = accentBlue
                                    )
                                }
                                scanResults.isEmpty() -> {
                                    Column(
                                        modifier = Modifier.align(Alignment.Center),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF22C55E),
                                            modifier = Modifier.size(72.dp)
                                        )
                                        if (statusBanner.isNotBlank()) {
                                            Text(statusBanner, color = Color(0xFFE5E7EB))
                     
