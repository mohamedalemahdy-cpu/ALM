package com.hamoudi.obdscanner.data

enum class AppLanguage(val code: String, val label: String) {
    EGYPTIAN("ar_eg", "العربية (مصري)"),
    MSA("ar_sa", "العربية الفصحى"),
    ENGLISH("en", "English")
}

enum class ThemeModeOption {
    SYSTEM_AUTO,
    FORCE_DARK,
    FORCE_LIGHT
}

enum class FaultSeverity {
    ACTIVE_RED,
    INTERMITTENT_YELLOW,
    WEAK_BROWN
}

data class ControlUnit(
    val id: String,
    val headerHex: String,
    val nameEg: String,
    val nameEn: String
)

data class VehicleProfile(
    val name: String = "",
    val model: String = "",
    val engineCapacity: String = "",
    val transmission: String = "",
    val vin: String = "",
    val decodedInfo: String = "",
    val recommendedProtocol: String = "0",
    val savedAt: String = ""
)

data class DtcDefinition(
    val code: String,
    val severity: FaultSeverity,
    val descEg: String,
    val descMsa: String,
    val descEn: String
)

data class DtcResultItem(
    val unitName: String,
    val code: String,
    val severity: FaultSeverity,
    val description: String,
    val timestamp: String
)

data class BrandProtocolEntry(
    val brand: String,
    val protocols: List<String>,
    val defaultAtSp: String
)

data class HistoryRecord(
    val id: Long,
    val timestamp: String,
    val vehicleSummary: String,
    val faults: List<DtcResultItem>
)

object LocalDiagnosticStore {

    val controlUnits: List<ControlUnit> = listOf(
        ControlUnit("engine", "7E0", "وحدة الموتور", "Engine ECU"),
        ControlUnit("transmission", "7E1", "وحدة الفتيس", "Transmission TCU"),
        ControlUnit("abs", "760", "وحدة الفرامل ABS", "ABS / Brake Control"),
        ControlUnit("airbag", "780", "وحدة الإيرباج", "SRS Airbag"),
        ControlUnit("bcm", "720", "وحدة الجسم والكهرباء", "Body Control Module")
    )

    val brandProtocols: List<BrandProtocolEntry> = listOf(
        BrandProtocolEntry(
            brand = "Toyota / تويوتا",
            protocols = listOf("ISO 15765-4 CAN 11/500", "ISO 14230-4 KWP Fast", "ISO 9141-2"),
            defaultAtSp = "6"
        ),
        BrandProtocolEntry(
            brand = "Hyundai / Kia / هيونداي وكيا",
            protocols = listOf("ISO 14230-4 KWP Fast", "ISO 15765-4 CAN 11/500"),
            defaultAtSp = "5"
        ),
        BrandProtocolEntry(
            brand = "Nissan / نيسان",
            protocols = listOf("ISO 14230-4 KWP Fast", "ISO 15765-4 CAN 11/500"),
            defaultAtSp = "5"
        ),
        BrandProtocolEntry(
            brand = "Chevrolet / شيفروليه",
            protocols = listOf("ISO 15765-4 CAN 11/500", "SAE J1850 VPW"),
            defaultAtSp = "6"
        ),
        BrandProtocolEntry(
            brand = "Volkswagen / Audi / فولكس وأودي",
            protocols = listOf("ISO 15765-4 CAN 11/500", "ISO 14230-4 KWP"),
            defaultAtSp = "6"
        ),
        BrandProtocolEntry(
            brand = "Auto / تلقائي",
            protocols = listOf("Automatic Protocol Detection"),
            defaultAtSp = "0"
        )
    )

    private val dtcCatalog: Map<String, DtcDefinition> = mapOf(
        "P0100" to DtcDefinition(
            code = "P0100",
            severity = FaultSeverity.ACTIVE_RED,
            descEg = "في مشكلة في حساس الهوا (MAF)؛ قراية الهوا مش مظبوطة وده بيأثر على السحب والبنزين.",
            descMsa = "خلل في دائرة استشعار تدفق الهواء الكتلي مما يؤثر على نسبة المزيج.",
            descEn = "Mass or Volume Air Flow Circuit malfunction affecting fuel trim."
        ),
        "P0171" to DtcDefinition(
            code = "P0171",
            severity = FaultSeverity.INTERMITTENT_YELLOW,
            descEg = "الخليط فقير (هوا زيادة أو بنزين قليل) في صف الأسطوانات الأول؛ راجع طرمبة البنزين أو سحب هوا.",
            descMsa = "خليط الوقود والهواء فقير في المصرف الأول وقد يكون متقطعاً.",
            descEn = "System Too Lean Bank 1; check vacuum leaks or fuel pressure."
        ),
        "P0300" to DtcDefinition(
            code = "P0300",
            severity = FaultSeverity.ACTIVE_RED,
            descEg = "في تقطيع أو ميس فاير عشوائي في أكتر من أسطوانة؛ شيك على البوجيهات والكويلات والرشاشات.",
            descMsa = "رصد اختلال اشتعال عشوائي أو متعدد الأسطوانات يتطلب فحصاً مباشراً.",
            descEn = "Random or multiple cylinder misfire detected."
        ),
        "P0420" to DtcDefinition(
            code = "P0420",
            severity = FaultSeverity.WEAK_BROWN,
            descEg = "كفاءة علبة البيئة (الكتلايزر) ضعيفة؛ العطل مش قاطع العربية بس الأداء أقل من الطبيعي.",
            descMsa = "انخفاض كفاءة نظام المحول الحفاز دون تعطيل فوري للمحرك.",
            descEn = "Catalyst System Efficiency Below Threshold Bank 1."
        ),
        "C0200" to DtcDefinition(
            code = "C0200",
            severity = FaultSeverity.INTERMITTENT_YELLOW,
            descEg = "إشارة حساس سرعة العجلة الأمامية اليمنى في الفرامل بتروح وتيجي؛ شيك على الفيشة أو الحساس.",
            descMsa = "إشارة غير مستقرة في حساس سرعة العجلة الأمامية اليمنى لنظام ABS.",
            descEn = "Right Front Wheel Speed Sensor circuit intermittent."
        ),
        "U0100" to DtcDefinition(
            code = "U0100",
            severity = FaultSeverity.WEAK_BROWN,
            descEg = "الاتصال بين الكنترولات ضعيف أو حصل فيه فصل لحظي على شبكة البيانات.",
            descMsa = "فقدان أو ضعف الاتصال مع وحدة التحكم بالمحرك عبر شبكة الاتصال.",
            descEn = "Lost communication with ECM/PCM bus."
        )
    )

    fun resolveDtc(code: String, unitName: String, language: AppLanguage, timestamp: String): DtcResultItem {
        val cleanCode = code.trim().uppercase()
        val def = dtcCatalog[cleanCode] ?: DtcDefinition(
            code = cleanCode,
            severity = FaultSeverity.INTERMITTENT_YELLOW,
            descEg = "كود عطل مسجل في الكنترول ($cleanCode)؛ محتاج فحص فني على الجزء المرتبط بالوحدة.",
            descMsa = "رمز عطل مسجل في وحدة التحكم ($cleanCode) يتطلب فحصاً تشخيصياً.",
            descEn = "Diagnostic trouble code $cleanCode reported by control unit."
        )
        val desc = when (language) {
            AppLanguage.EGYPTIAN -> def.descEg
            AppLanguage.MSA -> def.descMsa
            AppLanguage.ENGLISH -> def.descEn
        }
        return DtcResultItem(
            unitName = unitName,
            code = def.code,
            severity = def.severity,
            description = desc,
            timestamp = timestamp
        )
    }

    fun decodeVinInfo(vinRaw: String, profile: VehicleProfile): String {
        val vin = vinRaw.trim().uppercase().filter { it.isLetterOrDigit() }
        if (vin.length >= 10) {
            val wmi = vin.take(3)
            val yearChar = vin[9]
            val yearApprox = when (yearChar) {
                '6' -> "2006"
                '7' -> "2007"
                '8' -> "2008"
                '9' -> "2009"
                'A' -> "2010"
                'B' -> "2011"
                'C' -> "2012"
                'D' -> "2013"
                'E' -> "2014"
                'F' -> "2015"
                'G' -> "2016"
                'H' -> "2017"
                'J' -> "2018"
                'K' -> "2019"
                'L' -> "2020"
                else -> "غير محدد"
            }
            val maker = when {
                wmi.startsWith("JT") || wmi.startsWith("JTD") || wmi.startsWith("2T1") || wmi.startsWith("4T1") -> "Toyota"
                wmi.startsWith("KM") || wmi.startsWith("KNA") -> "Hyundai / Kia"
                wmi.startsWith("JN") -> "Nissan"
                wmi.startsWith("1G") || wmi.startsWith("KL1") -> "Chevrolet / GM"
                wmi.startsWith("WV") || wmi.startsWith("WAU") -> "Volkswagen / Audi"
                else -> "شركة مصنعة ($wmi)"
            }
            return "VIN: $vin | الشركة: $maker | سنة تقريبية: $yearApprox"
        }

        val parts = listOfNotNull(
            profile.name.takeIf { it.isNotBlank() }?.let { "الاسم: $it" },
            profile.model.takeIf { it.isNotBlank() }?.let { "الموديل: $it" },
            profile.engineCapacity.takeIf { it.isNotBlank() }?.let { "الموتور: $it" },
            profile.transmission.takeIf { it.isNotBlank() }?.let { "الفتيس: $it" }
        )
        return if (parts.isNotEmpty()) {
            "بيانات مستخلصة من الملف: " + parts.joinToString(" - ")
        } else {
            "لم يرسل الكنترول رقم VIN؛ يمكنك تعبئة بيانات العربية وحفظها في سيارتي الآن."
        }
    }

    fun inferProtocolFromVehicle(profile: VehicleProfile): String {
        val text = "${profile.name} ${profile.model} ${profile.decodedInfo}".lowercase()
        return when {
            "toyota" in text || "تويوتا" in text || "corolla" in text || "كورولا" in text -> "6"
            "hyundai" in text || "هيونداي" in text || "kia" in text || "كيا" in text || "nissan" in text || "نيسان" in text -> "5"
            "chevrolet" in text || "شيفروليه" in text || "volkswagen" in text || "فولكس" in text -> "6"
            else -> profile.recommendedProtocol.ifBlank { "0" }
        }
    }
}
enum class LiveDisplayStyle(val titleAr: String) {
    LINE_GRAPH("رسم بياني"),
    CIRCULAR_GAUGE("مقياس دائري"),
    DIGITAL_TABLE("قراءة رقمية")
}

data class LiveSensorSpec(
    val id: String,
    val unitId: String,
    val pidCommand: String,
    val englishName: String,
    val arabicName: String,
    val unitSymbol: String,
    val minValue: Float,
    val maxValue: Float,
    val expectedReadingText: String,
    val expectedVoltageText: String,
    val sampleValue: Float,
    val sampleVoltage: Float
)

// أضف هذه القائمة داخل object LocalDiagnosticStore:
val liveSensors: List<LiveSensorSpec> = listOf(
    // Engine ECU
    LiveSensorSpec("eng_rpm", "engine", "010C", "Engine RPM", "عدد لفات الموتور", "RPM", 0f, 7000f, "700 - 950 RPM (سلانسيه)", "0.5V - 4.5V (إشارة نبضات)", 840f, 2.40f),
    LiveSensorSpec("eng_ect", "engine", "0105", "Coolant Temperature", "حرارة مياه الموتور", "°C", -20f, 130f, "85°C - 98°C (حرارة تشغيل)", "0.6V - 2.2V (حساس حرارة)", 90f, 1.15f),
    LiveSensorSpec("eng_maf", "engine", "0110", "Mass Air Flow (MAF)", "حساس كمية الهوا", "g/s", 0f, 150f, "2.5 - 5.5 g/s (سلانسيه)", "0.9V - 1.4V عند السلانسيه", 3.8f, 1.12f),
    LiveSensorSpec("eng_tps", "engine", "0111", "Throttle Position", "حساس بوابة الخانق", "%", 0f, 100f, "2% - 12% (مقفولة / سلانسيه)", "0.4V - 0.9V مقفول | 4.2V+ كامل", 6f, 0.65f),

    // Transmission TCU
    LiveSensorSpec("tcu_tft", "transmission", "221940", "Transmission Fluid Temp", "حرارة زيت الفتيس", "°C", 0f, 140f, "75°C - 95°C تشغيل طبيعي", "0.8V - 3.0V حسب الحرارة", 82f, 1.45f),
    LiveSensorSpec("tcu_spd", "transmission", "010D", "Output / Vehicle Speed", "سرعة الخرج / العربية", "km/h", 0f, 240f, "0 km/h ثابت | مطابق للعداد", "0V - 5V موجة مربعة", 0f, 0.05f),

    // ABS (4 Wheels)
    LiveSensorSpec("abs_fl", "abs", "220101", "Front Left Wheel Speed", "حساس عجلة أمامي شمال", "km/h", 0f, 220f, "مطابق لباقي العجل بدقة", "1.2V - 3.8V AC/Pulse", 42f, 2.10f),
    LiveSensorSpec("abs_fr", "abs", "220102", "Front Right Wheel Speed", "حساس عجلة أمامي يمين", "km/h", 0f, 220f, "مطابق لباقي العجل بدقة", "1.2V - 3.8V AC/Pulse", 42f, 2.08f),
    LiveSensorSpec("abs_rl", "abs", "220103", "Rear Left Wheel Speed", "حساس عجلة خلفي شمال", "km/h", 0f, 220f, "مطابق لباقي العجل بدقة", "1.2V - 3.8V AC/Pulse", 41f, 2.02f),
    LiveSensorSpec("abs_rr", "abs", "220104", "Rear Right Wheel Speed", "حساس عجلة خلفي يمين", "km/h", 0f, 220f, "مطابق لباقي العجل بدقة", "1.2V - 3.8V AC/Pulse", 42f, 2.09f),

    // Airbag / SRS
    LiveSensorSpec("srs_volt", "airbag", "220201", "SRS Firing Voltage", "جهد دائرة الإيرباج", "V", 0f, 18f, "12.0V - 14.4V مستقر", "12.0V - 14.4V بدون هبوط", 13.6f, 13.6f),
    LiveSensorSpec("srs_ohm", "airbag", "220202", "Driver Airbag Resistance", "مقاومة إيرباج السائق", "Ohm", 0f, 10f, "1.8 - 3.5 Ohm (سليم)", "0.2V - 1.5V فحص دائرة", 2.4f, 0.85f),

    // Body Control Module (BCM)
    LiveSensorSpec("bcm_v", "bcm", "0142", "Control Module Voltage", "فولت البطارية / الكنترول", "V", 8f, 16.5f, "13.5V - 14.5V والموتور داير", "12.4V - 12.7V والموتور مطفي", 13.9f, 13.9f),
    LiveSensorSpec("bcm_amb", "bcm", "0146", "Ambient Air Temperature", "حساس الجو الخارجي", "°C", -20f, 65f, "مطابق لدرجة حرارة الجو", "1.0V - 4.0V حسب الحرارة", 26f, 2.35f)
)
