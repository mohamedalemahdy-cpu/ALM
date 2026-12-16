package com.hamoudi.obdscanner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hamoudi.obdscanner.bluetooth.Elm327BluetoothManager
import com.hamoudi.obdscanner.data.*
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

private enum class LiveSubStep {
    SELECT_UNITS,
    SELECT_SENSORS,
    SELECT_STYLE,
    STREAMING
}

@Composable
fun LiveDataScreen(
    btManager: Elm327BluetoothManager,
    isConnected: Boolean,
    accentBlue: Color,
    surfaceColor: Color,
    textColor: Color
) {
    var step by remember { mutableStateOf(LiveSubStep.SELECT_UNITS) }

    val selectedUnits = remember { mutableStateListOf("engine") }
    val selectedSensorIds = remember { mutableStateListOf<String>() }
    var displayStyle by remember { mutableStateOf(LiveDisplayStyle.LINE_GRAPH) }
    var menuOpen by remember { mutableStateOf(false) }

    val availableSensors = remember(selectedUnits.toList()) {
        LocalDiagnosticStore.liveSensors.filter { it.unitId in selectedUnits }
    }

    val activeSensors = remember(availableSensors, selectedSensorIds.toList()) {
        availableSensors.filter { it.id in selectedSensorIds }
    }

    val liveValues = remember { mutableStateMapOf<String, Float>() }
    val liveVoltages = remember { mutableStateMapOf<String, Float>() }
    val historyMap = remember { mutableStateMapOf<String, List<Float>>() }

    LaunchedEffect(step, activeSensors, isConnected) {
        if (step != LiveSubStep.STREAMING) return@LaunchedEffect

        activeSensors.forEach { s ->
            if (!liveValues.containsKey(s.id)) liveValues[s.id] = s.sampleValue
            if (!liveVoltages.containsKey(s.id)) liveVoltages[s.id] = s.sampleVoltage
            if (!historyMap.containsKey(s.id)) historyMap[s.id] = List(24) { s.sampleValue }
        }

        var tick = 0
        while (true) {
            tick++
            for (s in activeSensors) {
                val unit = LocalDiagnosticStore.controlUnits.firstOrNull { it.id == s.unitId }
                val raw = if (isConnected && unit != null) {
                    btManager.readLiveSensorRaw(unit.headerHex, s.pidCommand)
                } else ""

                val parsedVal = parseSensorNumericValue(raw)
                val span = (s.maxValue - s.minValue).coerceAtLeast(1f)
                val wave = sin(tick * 0.45f + s.sampleValue) * (span * 0.025f)
                val nextVal = (parsedVal ?: (s.sampleValue + wave)).coerceIn(s.minValue, s.maxValue)
                val nextVolt = ((nextVal - s.minValue) / span * 4.5f).coerceIn(0f, 14.8f)

                liveValues[s.id] = nextVal
                liveVoltages[s.id] = if (parsedVal != null) nextVolt else s.sampleVoltage

                val oldHist = historyMap[s.id] ?: emptyList()
                historyMap[s.id] = (oldHist + nextVal).takeLast(28)
            }
            delay(450)
        }
    }

    when (step) {
        LiveSubStep.SELECT_UNITS -> {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        selectedUnits.clear()
                        selectedUnits.addAll(LocalDiagnosticStore.controlUnits.map { it.id })
                    }) { Text("كل الوحدات", color = accentBlue) }

                    TextButton(onClick = { selectedUnits.clear() }) { Text("إلغاء", color = textColor) }
                }

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LocalDiagnosticStore.controlUnits) { unit ->
                        val checked = unit.id in selectedUnits
                        Surface(
                            color = surfaceColor,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, textColor.copy(alpha = 0.14f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedUnits.remove(unit.id) else selectedUnits.add(unit.id)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(unit.nameEg, color = textColor, fontWeight = FontWeight.Bold)
                                    Text(unit.nameEn, color = textColor.copy(alpha = 0.7f), fontSize = 12.sp)
                                }
                                Checkbox(checked = checked, onClick = null)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        selectedSensorIds.clear()
                        selectedSensorIds.addAll(availableSensors.map { it.id })
                        step = LiveSubStep.SELECT_SENSORS
                    },
                    enabled = selectedUnits.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("التالي: الحساسات")
                }
            }
        }

        LiveSubStep.SELECT_SENSORS -> {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        selectedSensorIds.clear()
                        selectedSensorIds.addAll(availableSensors.map { it.id })
                    }) { Text("تحديد الكل", color = accentBlue) }

                    TextButton(onClick = { selectedSensorIds.clear() }) { Text("إلغاء الكل", color = textColor) }
                }

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableSensors) { sensor ->
                        val checked = sensor.id in selectedSensorIds
                        Surface(
                            color = surfaceColor,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, textColor.copy(alpha = 0.14f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedSensorIds.remove(sensor.id) else selectedSensorIds.add(sensor.id)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sensor.englishName, color = textColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(sensor.arabicName, color = accentBlue, fontSize = 13.sp)
                                }
                                Checkbox(checked = checked, onClick = null)
                            }
                        }
                    }
                }

                Button(
                    onClick = { step = LiveSubStep.SELECT_STYLE },
                    enabled = selectedSensorIds.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("التالي: اختيار المقياس")
                }
            }
        }

        LiveSubStep.SELECT_STYLE -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LiveDisplayStyle.entries.forEach { style ->
                    Surface(
                        color = surfaceColor,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, if (displayStyle == style) accentBlue else textColor.copy(alpha = 0.15f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                displayStyle = style
                                step = LiveSubStep.STREAMING
                            }
                    ) {
                        Box(modifier = Modifier.padding(18.dp)) {
                            Text(style.titleAr, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        LiveSubStep.STREAMING -> {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { step = LiveSubStep.SELECT_SENSORS }) {
                        Text("تعديل الحساسات", color = accentBlue)
                    }

                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = null, tint = textColor)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            LiveDisplayStyle.entries.forEach { style ->
                                DropdownMenuItem(
                                    text = { Text(style.titleAr) },
                                    onClick = {
                                        displayStyle = style
                                        menuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(activeSensors, key = { it.id }) { sensor ->
                        val currentVal = liveValues[sensor.id] ?: sensor.sampleValue
                        val currentVolt = liveVoltages[sensor.id] ?: sensor.sampleVoltage
                        val points = historyMap[sensor.id] ?: listOf(currentVal)

                        when (displayStyle) {
                            LiveDisplayStyle.LINE_GRAPH -> {
                                WhiteGraphSensorCard(sensor, currentVal, currentVolt, points, accentBlue)
                            }
                            LiveDisplayStyle.CIRCULAR_GAUGE -> {
                                CircularGaugeSensorCard(sensor, currentVal, currentVolt, surfaceColor, textColor, accentBlue)
                            }
                            LiveDisplayStyle.DIGITAL_TABLE -> {
                                DigitalReadoutSensorCard(sensor, currentVal, currentVolt, surfaceColor, textColor, accentBlue)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceHeaderBlock(
    sensor: LiveSensorSpec,
    currentVal: Float,
    currentVolt: Float,
    primaryText: Color,
    secondaryText: Color,
    accent: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "${sensor.englishName}  |  ${sensor.arabicName}",
            color = primaryText,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
        Text(
            text = "المفروض: ${sensor.expectedReadingText}  •  الڤولت القياسي: ${sensor.expectedVoltageText}",
            color = accent,
            fontSize = 12.sp
        )
        Text(
            text = "القراءة الحالية: ${"%.1f".format(currentVal)} ${sensor.unitSymbol}  |  الڤولت الحالي: ${"%.2f".format(currentVolt)} V",
            color = secondaryText,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun WhiteGraphSensorCard(
    sensor: LiveSensorSpec,
    currentVal: Float,
    currentVolt: Float,
    points: List<Float>,
    accentBlue: Color
) {
    val graphInk = Color(0xFF0F172A)
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ReferenceHeaderBlock(
                sensor = sensor,
                currentVal = currentVal,
                currentVolt = currentVolt,
                primaryText = graphInk,
                secondaryText = Color(0xFF334155),
                accent = accentBlue
            )

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .background(Color.White)
            ) {
                val stepX = if (size.width <= 1f) 0f else size.width / 6f
                val stepY = size.height / 4f
                for (i in 0..6) {
                    drawLine(Color(0xFFE2E8F0), Offset(i * stepX, 0f), Offset(i * stepX, size.height), 1f)
                }
                for (j in 0..4) {
                    drawLine(Color(0xFFE2E8F0), Offset(0f, j * stepY), Offset(size.width, j * stepY), 1f)
                }

                if (points.size > 1) {
                    val span = (sensor.maxValue - sensor.minValue).coerceAtLeast(1f)
                    val path = Path()
                    points.forEachIndexed { idx, v ->
                        val x = (idx.toFloat() / (points.size - 1).coerceAtLeast(1)) * size.width
                        val norm = ((v - sensor.minValue) / span).coerceIn(0f, 1f)
                        val y = size.height - (norm * size.height)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path = path, color = accentBlue, style = Stroke(width = 3f, cap = StrokeCap.Round))
                }
            }
        }
    }
}

@Composable
private fun CircularGaugeSensorCard(
    sensor: LiveSensorSpec,
    currentVal: Float,
    currentVolt: Float,
    surfaceColor: Color,
    textColor: Color,
    accentBlue: Color
) {
    Surface(
        color = surfaceColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, textColor.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ReferenceHeaderBlock(
                sensor = sensor,
                currentVal = currentVal,
                currentVolt = currentVolt,
                primaryText = textColor,
                secondaryText = textColor.copy(alpha = 0.75f),
                accent = accentBlue
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(120.dp)) {
                    val startAngle = 140f
                    val sweepAngle = 260f
                    val arcSize = Size(size.width - 16f, size.height - 16f)
                    val topLeft = Offset(8f, 8f)

                    drawArc(
                        color = Color.Gray.copy(alpha = 0.25f),
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 10f, cap = StrokeCap.Round)
                    )

                    val span = (sensor.maxValue - sensor.minValue).coerceAtLeast(1f)
                    val ratio = ((currentVal - sensor.minValue) / span).coerceIn(0f, 1f)

                    drawArc(
                        color = accentBlue,
                        startAngle = startAngle,
                        sweepAngle = sweepAngle * ratio,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 10f, cap = StrokeCap.Round)
                    )

                    val angleRad = Math.toRadians((startAngle + sweepAngle * ratio).toDouble())
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val needleTip = Offset(
                        center.x + (size.width * 0.36f * cos(angleRad)).toFloat(),
                        center.y + (size.height * 0.36f * sin(angleRad)).toFloat()
                    )
                    drawLine(Color(0xFFEF4444), center, needleTip, strokeWidth = 4f, cap = StrokeCap.Round)
                }

                Text(
                    text = "${"%.1f".format(currentVal)} ${sensor.unitSymbol}",
                    color = textColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@Composable
private fun DigitalReadoutSensorCard(
    sensor: LiveSensorSpec,
    currentVal: Float,
    currentVolt: Float,
    surfaceColor: Color,
    textColor: Color,
    accentBlue: Color
) {
    Surface(
        color = surfaceColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, textColor.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ReferenceHeaderBlock(
                sensor = sensor,
                currentVal = currentVal,
                currentVolt = currentVolt,
                primaryText = textColor,
                secondaryText = textColor.copy(alpha = 0.75f),
                accent = accentBlue
            )
            Text(
                text = "${"%.1f".format(currentVal)} ${sensor.unitSymbol}",
                color = accentBlue,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun parseSensorNumericValue(raw: String): Float? {
    val clean = raw.uppercase().replace(Regex("[^0-9A-F]"), " ")
    val bytes = clean.split(Regex("\\s+")).mapNotNull { it.takeIf { t -> t.length == 2 }?.toIntOrNull(16) }
    if (bytes.size < 3) return null
    val pid = bytes[1]
    val a = bytes[2]
    val b = bytes.getOrElse(3) { 0 }
    return when (pid) {
        0x0C -> ((a * 256) + b) / 4f
        0x0D -> a.toFloat()
        0x05, 0x46 -> (a - 40).toFloat()
        0x10 -> ((a * 256) + b) / 100f
        0x11 -> (a * 100f) / 255f
        0x42 -> ((a * 256) + b) / 1000f
        else -> a.toFloat()
    }
}
