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
@OptIn(ExperimentalMaterial3Api::class)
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

        val drawerState = rememberDrawerState(
        initialValue = DrawerValue.Closed,
        confirmStateChange = {
            drawerOpen = (it == DrawerValue.Open)
            true
        }
    )
    LaunchedEffect(drawerOpen) {
        if (drawerOpen) drawerState.open() else drawerState.close()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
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
                                                onCheckedChange = null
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
                                        }
                                    }
                                }
                                else -> {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (statusBanner.isNotBlank()) {
                                            item {
                                                Text(
                                                    text = statusBanner,
                                                    color = Color(0xFF93C5FD),
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                        items(scanResults) { item ->
                                            val badgeColor = when (item.severity) {
                                                FaultSeverity.ACTIVE_RED -> Color(0xFFEF4444)
                                                FaultSeverity.INTERMITTENT_YELLOW -> Color(0xFFEAB308)
                                                FaultSeverity.WEAK_BROWN -> Color(0xFF9A5B2A)
                                            }
                                            Surface(
                                                color = badgeColor.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.5.dp, badgeColor.copy(alpha = 0.75f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(14.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = item.code,
                                                            color = badgeColor,
                                                            fontSize = 18.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = item.unitName,
                                                            color = Color(0xFFD1D5DB),
                                                            fontSize = 13.sp
                                                        )
                                                    }
                                                    Text(
                                                        text = item.description,
                                                        color = Color(0xFFF3F4F6),
                                                        fontSize = 14.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AppRoute.VEHICLE_INFO -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = surfaceColor,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, textColor.copy(alpha = 0.15f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = vehicleProfile.decodedInfo.ifBlank { "جاري سحب البيانات..." },
                                        color = textColor,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        text = "بروتوكول مقترح: ATSP${vehicleProfile.recommendedProtocol}",
                                        color = accentBlue,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    val stamp = nowStamp()
                                    val updated = vehicleProfile.copy(savedAt = stamp)
                                    vehicleProfile = updated
                                    currentCar = updated
                                    historyList.add(
                                        0,
                                        HistoryRecord(
                                            id = System.currentTimeMillis(),
                                            timestamp = stamp,
                                            vehicleSummary = updated.decodedInfo,
                                            faults = emptyList()
                                        )
                                    )
                                    statusBanner = "تم الحفظ في سيارتي الآن والسجل"
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("حفظ", fontWeight = FontWeight.Bold)
                            }

                            if (statusBanner.isNotBlank()) {
                                Text(statusBanner, color = accentBlue, fontSize = 13.sp)
                            }
                        }
                    }

                    AppRoute.CURRENT_CAR -> {
                        Surface(
                            color = surfaceColor,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, textColor.copy(alpha = 0.15f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("سيارتي الآن", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = textColor)
                                Text(
                                    text = currentCar.decodedInfo.ifBlank { "لا توجد سيارة محفوظة حالياً" },
                                    color = textColor
                                )
                                Text(
                                    text = "بروتوكول التهيئة التلقائي: ATSP${LocalDiagnosticStore.inferProtocolFromVehicle(currentCar)}",
                                    color = accentBlue
                                )
                                if (currentCar.savedAt.isNotBlank()) {
                                    Text("آخر تحديث: ${currentCar.savedAt}", color = textColor.copy(alpha = 0.7f))
                                }
                            }
                        }
                    }

                    AppRoute.HISTORY -> {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(historyList) { rec ->
                                Surface(
                                    color = surfaceColor,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, textColor.copy(alpha = 0.15f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(rec.timestamp, color = accentBlue, fontSize = 12.sp)
                                        Text(rec.vehicleSummary, color = textColor, fontWeight = FontWeight.SemiBold)
                                        rec.faults.forEach { f ->
                                            Text("• ${f.code} (${f.unitName}): ${f.description}", color = textColor, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AppRoute.BRAND_PROTOCOLS -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(LocalDiagnosticStore.brandProtocols) { entry ->
                                    val isSel = entry.brand == selectedBrand.brand
                                    Surface(
                                        color = surfaceColor,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, if (isSel) accentBlue else textColor.copy(alpha = 0.15f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedBrand = entry
                                                selectedManualProtocol = entry.defaultAtSp
                                            }
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(entry.brand, color = textColor, fontWeight = FontWeight.Bold)
                                            Text(entry.protocols.joinToString(" | "), color = accentBlue, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    vehicleProfile = vehicleProfile.copy(recommendedProtocol = selectedManualProtocol)
                                    currentCar = currentCar.copy(recommendedProtocol = selectedManualProtocol)
                                    scope.launch {
                                        if (btConnected) {
                                            ecuConnecting = true
                                            ecuConnected = btManager.initEcuProtocol(selectedManualProtocol)
                                            ecuConnecting = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("تطبيق البروتوكول (ATSP$selectedManualProtocol)")
                            }
                        }
                    }

                    AppRoute.VEHICLE_PROFILE_EDIT -> {
                        var nameInput by remember { mutableStateOf(vehicleProfile.name) }
                        var modelInput by remember { mutableStateOf(vehicleProfile.model) }
                        var capInput by remember { mutableStateOf(vehicleProfile.engineCapacity) }
                        var transInput by remember { mutableStateOf(vehicleProfile.transmission) }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text("اسم العربية") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = modelInput, onValueChange = { modelInput = it }, label = { Text("الموديل") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = capInput, onValueChange = { capInput = it }, label = { Text("سعة الموتور") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = transInput, onValueChange = { transInput = it }, label = { Text("نوع الفتيس") }, modifier = Modifier.fillMaxWidth())

                            Button(
                                onClick = {
                                    val updated = vehicleProfile.copy(
                                        name = nameInput,
                                        model = modelInput,
                                        engineCapacity = capInput,
                                        transmission = transInput,
                                        decodedInfo = LocalDiagnosticStore.decodeVinInfo(
                                            vehicleProfile.vin,
                                            vehicleProfile.copy(
                                                name = nameInput,
                                                model = modelInput,
                                                engineCapacity = capInput,
                                                transmission = transInput
                                            )
                                        )
                                    )
                                    vehicleProfile = updated
                                    currentCar = updated
                                    route = AppRoute.HOME
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("حفظ")
                            }
                        }
                    }

                    AppRoute.BLUETOOTH_PAIR -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    onRequestPermissions()
                                    pairedDevices = btManager.getPairedDevices()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("تحديث الأجهزة المقترنة")
                            }

                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(pairedDevices) { dev ->
                                    Surface(
                                        color = surfaceColor,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, textColor.copy(alpha = 0.15f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                scope.launch {
                                                    btConnecting = true
                                                    btConnected = false
                                                    ecuConnected = false
                                                    val ok = btManager.connectToDevice(dev)
                                                    btConnecting = false
                                                    btConnected = ok
                                                    if (ok) {
                                                        ecuConnecting = true
                                                        ecuConnected = btManager.initEcuProtocol(
                                                            LocalDiagnosticStore.inferProtocolFromVehicle(currentCar)
                                                        )
                                                        ecuConnecting = false
                                                    }
                                                }
                                            }
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(dev.name ?: "Bluetooth Device", color = textColor, fontWeight = FontWeight.Bold)
                                            Text(dev.address, color = accentBlue, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopStatusBar(
    surfaceColor: Color,
    textColor: Color,
    accentBlue: Color,
    btConnecting: Boolean,
    btConnected: Boolean,
    ecuConnecting: Boolean,
    ecuConnected: Boolean,
    showScanMenu: Boolean,
    overflowMenuOpen: Boolean,
    onToggleOverflow: () -> Unit,
    onResetEcu: () -> Unit,
    onRefreshScan: () -> Unit,
    onSaveFaultsToHistory: () -> Unit,
    onOpenDrawer: () -> Unit,
    onBackHome: () -> Unit
) {
    Surface(color = surfaceColor, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenDrawer) {
                    Icon(Icons.Default.Menu, contentDescription = null, tint = textColor)
                }
                IconButton(onClick = onBackHome) {
                    Icon(Icons.Default.Home, contentDescription = null, tint = textColor)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                BtPlugLamp(connecting = btConnecting, connected = btConnected, activeBlue = accentBlue)
                CarLamp(connecting = ecuConnecting, connected = ecuConnected, activeBlue = accentBlue)
            }

            if (showScanMenu) {
                Box {
                    IconButton(onClick = onToggleOverflow) {
                        Icon(Icons.Default.MoreVert, contentDescription = null, tint = textColor)
                    }
                    DropdownMenu(
                        expanded = overflowMenuOpen,
                        onDismissRequest = onToggleOverflow
                    ) {
                        DropdownMenuItem(text = { Text("إعادة تعيين للكمبيوتر") }, onClick = onResetEcu)
                        DropdownMenuItem(text = { Text("تحديث") }, onClick = onRefreshScan)
                        DropdownMenuItem(text = { Text("حفظ") }, onClick = onSaveFaultsToHistory)
                    }
                }
            } else {
                Spacer(modifier = Modifier.width(48.dp))
            }
        }
    }
}

@Composable
private fun BtPlugLamp(connecting: Boolean, connected: Boolean, activeBlue: Color) {
    var blinkState by remember { mutableStateOf(true) }
    LaunchedEffect(connecting, connected) {
        if (connecting) {
            while (true) {
                blinkState = !blinkState
                kotlinx.coroutines.delay(350)
            }
        } else {
            blinkState = connected
        }
    }
    val lit = when {
        connected -> true
        connecting -> blinkState
        else -> false
    }
    val tint = if (lit) activeBlue else Color(0xFF18181B)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0A0A0A))
            .border(1.dp, if (lit) activeBlue else Color(0xFF27272A), RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Icon(Icons.Default.Power, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text("BT", color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CarLamp(connecting: Boolean, connected: Boolean, activeBlue: Color) {
    var blinkState by remember { mutableStateOf(true) }
    LaunchedEffect(connecting, connected) {
        if (connecting) {
            while (true) {
                blinkState = !blinkState
                kotlinx.coroutines.delay(350)
            }
        } else {
            blinkState = connected
        }
    }
    val lit = when {
        connected -> true
        connecting -> blinkState
        else -> false
    }
    val tint = if (lit) activeBlue else Color(0xFF18181B)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFF0A0A0A))
            .border(1.dp, if (lit) activeBlue else Color(0xFF27272A), CircleShape)
            .padding(6.dp)
    ) {
        Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun PureIconTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    surfaceColor: Color,
    onClick: () -> Unit
) {
    Surface(
        color = surfaceColor,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.5.dp, iconTint.copy(alpha = 0.5f)),
        modifier = Modifier
            .size(104.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(48.dp)
            )
        }
    }
}

@Composable
private fun DrawerActionRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null)
        Text(title, fontSize = 15.sp)
    }
}
// 1) في AppRoute أضف:
// LIVE_DATA

// 2) في الواجهة الرئيسية (AppRoute.HOME) أضف الأيقونة التالتة بدون نص (رسم بياني طالع ونازل):
PureIconTile(
    icon = Icons.Default.ShowChart,
    iconTint = Color(0xFF10B981),
    surfaceColor = surfaceColor,
    onClick = { route = AppRoute.LIVE_DATA }
)

// 3) في when (route) أضف:
AppRoute.LIVE_DATA -> {
    LiveDataScreen(
        btManager = btManager,
        isConnected = btConnected,
        accentBlue = accentBlue,
        surfaceColor = surfaceColor,
        textColor = textColor
    )
}

// 4) في BtPlugLamp اجعل الوميض شغال باستمرار طول ما !connected:
@Composable
private fun BtPlugLamp(connected: Boolean, activeBlue: Color) {
    var blinkState by remember { mutableStateOf(true) }
    LaunchedEffect(connected) {
        if (!connected) {
            while (true) {
                blinkState = !blinkState
                kotlinx.coroutines.delay(400)
            }
        } else {
            blinkState = true
        }
    }
    val lit = if (connected) true else blinkState
    val tint = if (lit) activeBlue else Color(0xFF18181B)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0A0A0A))
            .border(1.dp, if (lit) activeBlue else Color(0xFF27272A), RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Icon(Icons.Default.Power, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text("BT", color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
