package ir.mahdi.irannav.theme

/**
 * پالت‌های تم نقشه. هر تم مجموعهٔ کامل رنگ‌های نقشه + رنگ‌های رابط کاربری را نگه می‌دارد
 * تا StyleBuilder استایل MapLibre را کامل از روی آن بسازد.
 */
data class MapTheme(
    val id: String,
    val nameFa: String,
    val subtitleFa: String,
    val isDark: Boolean,
    val background: String,
    val landuse: Map<String, String>,
    val landuseFallback: String,
    val park: Map<String, String>,
    val parkFallback: String,
    val water: String,
    val waterway: String,
    val buildingLow: String,
    val buildingMid: String,
    val buildingHigh: String,
    val buildingOpacity: Double,
    val roadCasing: String,
    val roadFill: Map<String, String>,
    val highwayAccent: String?,
    val rail: String,
    val label: String,
    val labelMinor: String,
    val labelMajor: String,
    val labelHalo: String,
    val place: String,
    val placeSub: String,
    val poiLabel: String,
    val poiHalo: String,
    // UI
    val accent: String,
    val accentSoft: String,
    val danger: String,
    val glass: String,
    val glassBorder: String,
    val uiText: String,
    val uiTextDim: String,
    val uiSurface: String,
    // v3.6.0: سیستم رنگ رابط (پیش‌فرض‌ها برای تم‌های قدیمی)
    /** رنگ متن/آیکن روی رنگ تأکید (دکمهٔ اصلی، آیکن مانور) */
    val onAccent: String = "#1A1622",
    /** سطح کارت‌ها و bottom sheet (مات، بدون شفافیت) */
    val card: String = uiSurface,
    /** خط جداکننده و دستگیرهٔ sheet */
    val divider: String = glassBorder,
    /** ارتفاع سایهٔ کارت‌ها (dp) */
    val elevationDp: Float = 8f,
)

object Themes {

    /**
     * «لاجورد و زر» — تم شبانهٔ پیش‌فرض v3، الهام از کاشی‌کاری گنبدهای اصفهان:
     * زمینهٔ لاجوردیِ تقریباً سیاه، آب فیروزه‌ای، پارک‌های زمردی تیره، بزرگراه‌های زرِ مات
     * با هالهٔ مسی، ساختمان‌های سه‌بعدی نیلی که با ارتفاع به فیروزه‌ای کم‌رنگ می‌رسند.
     * عمداً متفاوت از پالت خاکستری-آبی گوگل‌مپ و سبز-سرمه‌ای نشان.
     */
    val LAPIS_GOLD = MapTheme(
        id = "lapis_gold",
        nameFa = "لاجورد و زر",
        subtitleFa = "شب اصفهانی؛ لاجوردی، فیروزه و طلای مات",
        isDark = true,
        background = "#070B1A",
        landuse = mapOf(
            "residential" to "#0C1226", "commercial" to "#12163A", "retail" to "#161A40",
            "industrial" to "#0E1224", "education" to "#0F1B33", "hospital" to "#1C1430",
            "institutional" to "#10152E", "military" to "#0B0F1E", "construction" to "#0D1121",
            "cemetery" to "#0C1C1E", "farmland" to "#0C1B1C", "green" to "#0B2626",
            "forest" to "#082420", "grass" to "#0B2B28", "park" to "#0A2C29",
            "religious" to "#191634", "water" to "#06283A"
        ),
        landuseFallback = "#0C1226",
        park = mapOf(
            "park" to "#0A2E2A", "garden" to "#0C3430", "forest" to "#082622",
            "grass" to "#0B302B", "pitch" to "#0E3B33", "golf" to "#0D382F",
            "wetland" to "#0A2A33", "cemetery" to "#0C1C1E", "green" to "#0B2A27"
        ),
        parkFallback = "#0A2E2A",
        water = "#06324A",
        waterway = "#137A8C",
        buildingLow = "#18204A",
        buildingMid = "#1F3462",
        buildingHigh = "#2E6B86",
        buildingOpacity = 0.9,
        roadCasing = "#03050D",
        roadFill = mapOf(
            "motorway" to "#C9A25A", "trunk" to "#A8874E", "primary" to "#5B5A86",
            "secondary" to "#44476F", "tertiary" to "#363A5E", "residential" to "#232846",
            "living" to "#20243F", "service" to "#1A1E36", "pedestrian" to "#2C2F52",
            "track" to "#1C2038", "path" to "#1A1D33"
        ),
        highwayAccent = "#E8C27A",
        rail = "#3B4470",
        label = "#F1EBDD",
        labelMinor = "#B9C4E0",
        labelMajor = "#F4D79A",
        labelHalo = "#050814",
        place = "#FBF3E2",
        placeSub = "#8FE3DC",
        poiLabel = "#CFD6EE",
        poiHalo = "#050814",
        accent = "#E3B766",
        accentSoft = "#33E3B766",
        danger = "#F0645A",
        glass = "#E60A1024",
        glassBorder = "#40E3B766",
        uiText = "#F6EFDF",
        uiTextDim = "#A9B3D1",
        uiSurface = "#0D1430"
    )

    /** «شبانهٔ اُپال»: سرمه‌ای-بنفشِ عمیق، سبز-فیروزه‌ای آرام، کهربایی گرم */
    val MIDNIGHT_OPAL = MapTheme(
        id = "midnight_opal",
        nameFa = "شبانهٔ اُپال",
        subtitleFa = "سرمه‌ای عمیق با کهربایی گرم",
        isDark = true,
        background = "#12101A",
        landuse = mapOf(
            "residential" to "#1B1827", "commercial" to "#221C30", "retail" to "#281F36",
            "industrial" to "#1E1D29", "education" to "#1D2331", "hospital" to "#2B1E2E",
            "institutional" to "#1E1B2C", "military" to "#191820", "construction" to "#1A1722",
            "cemetery" to "#16251F", "farmland" to "#17231E", "green" to "#17332D",
            "forest" to "#123028", "grass" to "#153A32", "park" to "#143A33",
            "religious" to "#241E31", "water" to "#112A44"
        ),
        landuseFallback = "#1B1827",
        park = mapOf(
            "park" to "#143A33", "garden" to "#164138", "forest" to "#12332B",
            "grass" to "#153C35", "pitch" to "#164A40", "golf" to "#16463A",
            "wetland" to "#14313A", "cemetery" to "#16251F", "green" to "#17332D"
        ),
        parkFallback = "#143A33",
        water = "#112A44",
        waterway = "#1C3E60",
        buildingLow = "#2C2540",
        buildingMid = "#382E4E",
        buildingHigh = "#493C66",
        buildingOpacity = 0.92,
        roadCasing = "#0B0911",
        roadFill = mapOf(
            "motorway" to "#6D5B92", "trunk" to "#605283", "primary" to "#4E4270",
            "secondary" to "#3F3560", "tertiary" to "#352D50", "residential" to "#2A2440",
            "living" to "#262038", "service" to "#211C31", "pedestrian" to "#3A3152",
            "track" to "#242033", "path" to "#221E2F"
        ),
        highwayAccent = "#D9944E",
        rail = "#443E5C",
        label = "#F3EDE4",
        labelMinor = "#CFC5DE",
        labelMajor = "#FFE4BC",
        labelHalo = "#120E19",
        place = "#F8F1E8",
        placeSub = "#E4D5F5",
        poiLabel = "#DCD3EA",
        poiHalo = "#120E19",
        accent = "#F2AE52",
        accentSoft = "#33F2AE52",
        danger = "#E05A5A",
        glass = "#E61B1828",
        glassBorder = "#33FFFFFF",
        uiText = "#F5EFE6",
        uiTextDim = "#B9B0C9",
        uiSurface = "#1B1828"
    )

    /** «دودی-بنفش و کهربایی» — پالت انتخاب‌شدهٔ اولیهٔ کاربر */
    val SMOKED_AMBER = MapTheme(
        id = "smoked_amber",
        nameFa = "دودی-بنفش و کهربایی",
        subtitleFa = "همان حال‌وهوای اولیه، گرم و دودی",
        isDark = true,
        background = "#17151E",
        landuse = mapOf(
            "residential" to "#1F1B29", "commercial" to "#231E2F", "retail" to "#282134",
            "industrial" to "#201E29", "education" to "#20232D", "hospital" to "#2A1E27",
            "institutional" to "#221E2C", "military" to "#1B1921", "construction" to "#1E1B24",
            "cemetery" to "#1A2924", "farmland" to "#1C2721", "green" to "#1A342E",
            "forest" to "#17312A", "grass" to "#1B3832", "park" to "#1A352F",
            "religious" to "#26202F", "water" to "#15243A"
        ),
        landuseFallback = "#1F1B29",
        park = mapOf(
            "park" to "#1A3430", "garden" to "#1C3B36", "forest" to "#183029",
            "grass" to "#1C3A34", "pitch" to "#1E463D", "golf" to "#1D4339",
            "wetland" to "#182F37", "cemetery" to "#1A2924", "green" to "#1B3730"
        ),
        parkFallback = "#1A3430",
        water = "#15243A",
        waterway = "#1F3A56",
        buildingLow = "#2B2438",
        buildingMid = "#362D47",
        buildingHigh = "#443957",
        buildingOpacity = 0.92,
        roadCasing = "#100D16",
        roadFill = mapOf(
            "motorway" to "#463957", "trunk" to "#403454", "primary" to "#3A3050",
            "secondary" to "#332B46", "tertiary" to "#2E2740", "residential" to "#312940",
            "living" to "#2B2438", "service" to "#262031", "pedestrian" to "#332B44",
            "track" to "#241F30", "path" to "#241F30"
        ),
        highwayAccent = "#C98C47",
        rail = "#3B354D",
        label = "#F3EDE4",
        labelMinor = "#CEC4DB",
        labelMajor = "#FFE2B5",
        labelHalo = "#120E19",
        place = "#F6EFE4",
        placeSub = "#E2D2F0",
        poiLabel = "#D8CFE6",
        poiHalo = "#120E19",
        accent = "#F2AE52",
        accentSoft = "#33F2AE52",
        danger = "#E05A5A",
        glass = "#E61B1826",
        glassBorder = "#33FFFFFF",
        uiText = "#F5EFE6",
        uiTextDim = "#B6ACC4",
        uiSurface = "#1F1B29"
    )

    /** «روزانهٔ مروارید» — تم روشن با کاغذ گرم، بزرگراه‌های ماسه‌ای و پارک‌های سبز تازه */
    val DAWN_PEARL = MapTheme(
        id = "dawn_pearl",
        nameFa = "روزانهٔ مروارید",
        subtitleFa = "روشن، کاغذی و آرام برای روز",
        isDark = false,
        background = "#EFEAE2",
        landuse = mapOf(
            "residential" to "#E9E3D9", "commercial" to "#E6DED8", "retail" to "#ECDCD2",
            "industrial" to "#DFDAD3", "education" to "#DDE4E9", "hospital" to "#F0DCDC",
            "institutional" to "#E5E0E7", "military" to "#E2DED8", "construction" to "#E4DFD6",
            "cemetery" to "#D9E4D6", "farmland" to "#E0E8D5", "green" to "#D3E7D1",
            "forest" to "#C8E2C7", "grass" to "#D6EACF", "park" to "#CEE6CE",
            "religious" to "#E8E0EC", "water" to "#B9D5E6"
        ),
        landuseFallback = "#E9E3D9",
        park = mapOf(
            "park" to "#CDE6CC", "garden" to "#C4E2C4", "forest" to "#BDDCBF",
            "grass" to "#D2E8CB", "pitch" to "#BCE0C0", "golf" to "#C0E2BE",
            "wetland" to "#C6DBDF", "cemetery" to "#D5E2D2", "green" to "#D0E7CE"
        ),
        parkFallback = "#CDE6CC",
        water = "#B6D3E5",
        waterway = "#9DC0D8",
        buildingLow = "#E0D6C9",
        buildingMid = "#D5C9BA",
        buildingHigh = "#C6B6A4",
        buildingOpacity = 0.95,
        roadCasing = "#C4B9A9",
        roadFill = mapOf(
            "motorway" to "#EAB777", "trunk" to "#E6BC85", "primary" to "#F3E2C4",
            "secondary" to "#F8EFE0", "tertiary" to "#FBF6ED", "residential" to "#FFFFFF",
            "living" to "#FCF8F1", "service" to "#F6F0E7", "pedestrian" to "#F1E7D8",
            "track" to "#F4EDE2", "path" to "#F4EEE5"
        ),
        highwayAccent = "#C98C47",
        rail = "#B9AE9E",
        label = "#2A2530",
        labelMinor = "#514859",
        labelMajor = "#4A3520",
        labelHalo = "#FFFFFF",
        place = "#332B42",
        placeSub = "#4B3C62",
        poiLabel = "#4A4358",
        poiHalo = "#FFFFFF",
        accent = "#B0702A",
        accentSoft = "#33B0702A",
        danger = "#C94A4A",
        glass = "#E6FFFFFF",
        glassBorder = "#22000000",
        uiText = "#221E2A",
        uiTextDim = "#6E6579",
        uiSurface = "#FFFFFF"
    )

    /**
     * v3.6.0 «روز روشن» — تم روشن پیش‌فرض: زمینهٔ خاکستری-گرم آرام، خیابان‌های سفید با لبهٔ خاکستری، سلسله‌مراتب
     * واضح (بزرگراه نارنجی، بزرگ‌راه درجه‌یک زرد کم‌رنگ، شریانی کرم)، آبیِ تأکید یک‌دست برای رابط و مسیر.
     */
    val NOON_CLEAR = MapTheme(
        id = "noon_clear",
        nameFa = "روز روشن",
        subtitleFa = "روشن و آرام؛ سلسله‌مراتب واضح راه‌ها (پیش‌فرض)",
        isDark = false,
        background = "#F2F1EE",
        landuse = mapOf(
            "residential" to "#EDEBE7", "commercial" to "#EEE8E6", "retail" to "#F1E6E3",
            "industrial" to "#E7E6E3", "education" to "#E6ECF1", "hospital" to "#F4E4E4",
            "institutional" to "#ECE9EE", "military" to "#E8E6E2", "construction" to "#EAE7E0",
            "cemetery" to "#DDE8DB", "farmland" to "#E8EEDC", "green" to "#D8ECD6",
            "forest" to "#CDE5CC", "grass" to "#DCEED6", "park" to "#D3EBD3",
            "religious" to "#ECE7EF", "water" to "#BFDDF0"
        ),
        landuseFallback = "#EDEBE7",
        park = mapOf(
            "park" to "#CFE8CF", "garden" to "#C8E5C8", "forest" to "#C1DFC3",
            "grass" to "#D6ECCF", "pitch" to "#C2E4C6", "golf" to "#C6E6C3",
            "wetland" to "#CBE1E6", "cemetery" to "#D8E6D5", "green" to "#D3EAD1"
        ),
        parkFallback = "#CFE8CF",
        water = "#AFD6EE",
        waterway = "#8EC3E4",
        buildingLow = "#E2E0DC",
        buildingMid = "#D9D6D1",
        buildingHigh = "#CBC7C1",
        buildingOpacity = 0.95,
        roadCasing = "#BDB8B0",
        roadFill = mapOf(
            "motorway" to "#F2A25C", "trunk" to "#F6BE73", "primary" to "#FADF93",
            "secondary" to "#FFF3C9", "tertiary" to "#FFFFFF", "residential" to "#FFFFFF",
            "living" to "#FBFAF8", "service" to "#F8F7F4", "pedestrian" to "#F1EEE9",
            "track" to "#F3F0EA", "path" to "#F3F1EC"
        ),
        highwayAccent = "#D9823A",
        rail = "#B3AEA6",
        label = "#1F2430",
        labelMinor = "#4A5060",
        labelMajor = "#2B2A33",
        labelHalo = "#FFFFFF",
        place = "#1C2231",
        placeSub = "#3F4A62",
        poiLabel = "#4A5163",
        poiHalo = "#FFFFFF",
        accent = "#1F6FEB",
        accentSoft = "#331F6FEB",
        danger = "#D93A3A",
        glass = "#F2FFFFFF",
        glassBorder = "#1F0B1530",
        uiText = "#141A26",
        uiTextDim = "#5B6475",
        uiSurface = "#FFFFFF",
        onAccent = "#FFFFFF",
        card = "#FFFFFF",
        divider = "#1F0B1530",
        elevationDp = 10f
    )

    /**
     * v3.6.0 «شب رانندگی» — پرکنتراست برای شب: زمینهٔ تقریباً سیاه، راه‌ها از خاکستری روشن تا زرد/کهربایی با
     * روشنایی رو به افزایش بر اساس اهمیت، برچسب‌های سفید با هالهٔ سیاه، تأکید فیروزه‌ای روشن.
     */
    val NIGHT_DRIVE = MapTheme(
        id = "night_drive",
        nameFa = "شب رانندگی",
        subtitleFa = "پرکنتراست برای رانندگی در شب",
        isDark = true,
        background = "#07090D",
        landuse = mapOf(
            "residential" to "#0C0F15", "commercial" to "#10131A", "retail" to "#12141C",
            "industrial" to "#0D1016", "education" to "#0D1319", "hospital" to "#161116",
            "institutional" to "#0F1218", "military" to "#0B0D12", "construction" to "#0D0F14",
            "cemetery" to "#0B1511", "farmland" to "#0C1410", "green" to "#0B1A14",
            "forest" to "#091811", "grass" to "#0B1C15", "park" to "#0A1D16",
            "religious" to "#121118", "water" to "#071A2A"
        ),
        landuseFallback = "#0C0F15",
        park = mapOf(
            "park" to "#0B2019", "garden" to "#0C231B", "forest" to "#0A1C15",
            "grass" to "#0C2119", "pitch" to "#0E281E", "golf" to "#0D261C",
            "wetland" to "#0A1C24", "cemetery" to "#0B1712", "green" to "#0B1F18"
        ),
        parkFallback = "#0B2019",
        water = "#0A2740",
        waterway = "#1C5C86",
        buildingLow = "#151922",
        buildingMid = "#1B202B",
        buildingHigh = "#252C3A",
        buildingOpacity = 0.9,
        roadCasing = "#000000",
        roadFill = mapOf(
            "motorway" to "#FFB020", "trunk" to "#F2C14E", "primary" to "#E8E2C8",
            "secondary" to "#B9BEC9", "tertiary" to "#8D93A0", "residential" to "#5E6472",
            "living" to "#535966", "service" to "#434855", "pedestrian" to "#4A4F5C",
            "track" to "#3C414C", "path" to "#3A3F4A"
        ),
        highwayAccent = "#FFD060",
        rail = "#4A5060",
        label = "#FFFFFF",
        labelMinor = "#D5DAE4",
        labelMajor = "#FFE7A8",
        labelHalo = "#000000",
        place = "#FFFFFF",
        placeSub = "#9FE8FF",
        poiLabel = "#D8DDE8",
        poiHalo = "#000000",
        accent = "#2FD3FF",
        accentSoft = "#332FD3FF",
        danger = "#FF5A4E",
        glass = "#F0101319",
        glassBorder = "#402FD3FF",
        uiText = "#FFFFFF",
        uiTextDim = "#AAB2C2",
        uiSurface = "#12151C",
        onAccent = "#04121A",
        card = "#141821",
        divider = "#33FFFFFF",
        elevationDp = 12f
    )

    val ALL = listOf(NOON_CLEAR, NIGHT_DRIVE, LAPIS_GOLD, MIDNIGHT_OPAL, SMOKED_AMBER, DAWN_PEARL)

    fun byId(id: String?): MapTheme = ALL.firstOrNull { it.id == id } ?: NOON_CLEAR
}
