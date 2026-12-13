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
