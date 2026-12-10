package com.example.data.prefs

enum class AppThemeStyle(val title: String, val subtitle: String) {
    CLASSIC_PROFESSIONAL(
        title = "Classic Professional",
        subtitle = "Graphite slate, crisp paper tones & brass print accents"
    ),
    MODERN_BLUE(
        title = "Modern Blue",
        subtitle = "Precision azure blue & clean studio ice surfaces"
    ),
    PREMIUM_PURPLE(
        title = "Premium Purple",
        subtitle = "Royal amethyst & luminous indigo studio palette"
    )
}

enum class PaperSize(
    val label: String,
    val widthMm: Float,
    val heightMm: Float,
    val widthPoints: Int,
    val heightPoints: Int
) {
    A4("A4 (210 × 297 mm)", 210f, 297f, 595, 842),
    LETTER("US Letter (216 × 279 mm)", 215.9f, 279.4f, 612, 792),
    LEGAL("Legal (216 × 356 mm)", 215.9f, 355.6f, 612, 1008),
    PHOTO_4X6("Photo 4 × 6 in", 101.6f, 152.4f, 288, 432),
    PHOTO_5X7("Photo 5 × 7 in", 127f, 177.8f, 360, 504),
    A5("A5 (148 × 210 mm)", 148f, 210f, 420, 595)
}

enum class PrintQuality(val label: String, val dpi: Int) {
    DRAFT("Draft (150 DPI)", 150),
    STANDARD("Standard (300 DPI)", 300),
    HIGH_PHOTO("High Photo (600 DPI)", 600)
}

enum class ColorMode(val label: String) {
    COLOR("Full Colour"),
    BLACK_AND_WHITE("Black & White / Grayscale")
}

enum class AppLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी (Hindi)"),
    TELUGU("te", "తెలుగు (Telugu)"),
    TAMIL("ta", "தமிழ் (Tamil)")
}

data class PrintSettings(
    val themeStyle: AppThemeStyle = AppThemeStyle.MODERN_BLUE,
    val darkMode: Boolean = false,
    val paperSize: PaperSize = PaperSize.A4,
    val printQuality: PrintQuality = PrintQuality.STANDARD,
    val colorMode: ColorMode = ColorMode.COLOR,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val wifiAutoDiscovery: Boolean = true,
    val wifiDefaultPort: Int = 9100,
    val preferIppProtocol: Boolean = true,
    val usbAutoDetect: Boolean = true,
    val autoFallbackToSystemPrint: Boolean = true,
    val copies: Int = 1
)
