package com.example.data.prefs

import androidx.compose.runtime.staticCompositionLocalOf

data class UiStrings(
    val dashboard: String,
    val printers: String,
    val history: String,
    val settings: String,
    val printDocuments: String,
    val printPhotos: String,
    val photoEditor: String,
    val passportPhotos: String,
    val idCardMaker: String,
    val qrPrinting: String,
    val pdfTools: String,
    val connectPrinter: String,
    val printHistory: String,
    val quickStudio: String,
    val recentJobs: String,
    val connected: String,
    val notConnected: String,
    val printNow: String,
    val footerCredit: String
)

fun stringsForLanguage(language: AppLanguage): UiStrings = when (language) {
    AppLanguage.ENGLISH -> UiStrings(
        dashboard = "Home",
        printers = "Printers",
        history = "History",
        settings = "Settings",
        printDocuments = "Print Documents",
        printPhotos = "Print Photos",
        photoEditor = "Photo Editor",
        passportPhotos = "Passport Photos",
        idCardMaker = "ID Card Maker",
        qrPrinting = "QR Printing",
        pdfTools = "PDF Tools",
        connectPrinter = "Connect Printer",
        printHistory = "Print History",
        quickStudio = "Print Studio Tools",
        recentJobs = "Recent Print Jobs",
        connected = "Connected",
        notConnected = "No Printer Connected",
        printNow = "Print Now",
        footerCredit = "Made by KOLETI MANIDEEP"
    )
    AppLanguage.HINDI -> UiStrings(
        dashboard = "होम",
        printers = "प्रिंटर",
        history = "इतिहास",
        settings = "सेटिंग्स",
        printDocuments = "दस्तावेज़ प्रिंट करें",
        printPhotos = "फ़ोटो प्रिंट करें",
        photoEditor = "फ़ोटो एडिटर",
        passportPhotos = "पासपोर्ट फ़ोटो",
        idCardMaker = "आईडी कार्ड मेकर",
        qrPrinting = "QR प्रिंटिंग",
        pdfTools = "PDF टूल्स",
        connectPrinter = "प्रिंटर जोड़ें",
        printHistory = "प्रिंट इतिहास",
        quickStudio = "प्रिंट स्टूडियो टूल्स",
        recentJobs = "हाल के प्रिंट कार्य",
        connected = "कनेक्टेड",
        notConnected = "कोई प्रिंटर नहीं जुड़ा",
        printNow = "अभी प्रिंट करें",
        footerCredit = "Made by KOLETI MANIDEEP"
    )
    AppLanguage.TELUGU -> UiStrings(
        dashboard = "హోమ్",
        printers = "ప్రింటర్లు",
        history = "చరిత్ర",
        settings = "సెట్టింగ్స్",
        printDocuments = "డాక్యుమెంట్ ప్రింట్",
        printPhotos = "ఫోటో ప్రింట్",
        photoEditor = "ఫోటో ఎడిటర్",
        passportPhotos = "పాస్‌పోర్ట్ ఫోటోలు",
        idCardMaker = "ఐడి కార్డ్ మేకర్",
        qrPrinting = "QR ప్రింటింగ్",
        pdfTools = "PDF టూల్స్",
        connectPrinter = "ప్రింటర్ కనెక్ట్",
        printHistory = "ప్రింట్ చరిత్ర",
        quickStudio = "ప్రింట్ స్టూడియో టూల్స్",
        recentJobs = "ఇటీవలి ప్రింట్లు",
        connected = "కనెక్ట్ అయింది",
        notConnected = "ప్రింటర్ కనెక్ట్ కాలేదు",
        printNow = "ఇప్పుడే ప్రింట్ చేయి",
        footerCredit = "Made by KOLETI MANIDEEP"
    )
    AppLanguage.TAMIL -> UiStrings(
        dashboard = "முகப்பு",
        printers = "பிரிண்டர்கள்",
        history = "வரலாறு",
        settings = "அமைப்புகள்",
        printDocuments = "ஆவணங்கள் அச்சிடு",
        printPhotos = "புகைப்படங்கள் அச்சிடு",
        photoEditor = "புகைப்பட திருத்தி",
        passportPhotos = "பாஸ்போர்ட் புகைப்படம்",
        idCardMaker = "அடையாள அட்டை",
        qrPrinting = "QR அச்சிடுதல்",
        pdfTools = "PDF கருவிகள்",
        connectPrinter = "பிரிண்டர் இணை",
        printHistory = "அச்சு வரலாறு",
        quickStudio = "அச்சு ஸ்டுடியோ கருவிகள்",
        recentJobs = "சமீபத்திய அச்சுகள்",
        connected = "இணைக்கப்பட்டது",
        notConnected = "பிரிண்டர் இணைக்கப்படவில்லை",
        printNow = "இப்போது அச்சிடு",
        footerCredit = "Made by KOLETI MANIDEEP"
    )
}

val LocalUiStrings = staticCompositionLocalOf { stringsForLanguage(AppLanguage.ENGLISH) }
