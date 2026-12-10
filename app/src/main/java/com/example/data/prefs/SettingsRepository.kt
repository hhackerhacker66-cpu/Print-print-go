package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

private val Context.printGoDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "print_go_settings"
)

data class StorageStats(
    val cacheBytes: Long,
    val exportsBytes: Long,
    val exportedFileCount: Int
) {
    val totalBytes: Long get() = cacheBytes + exportsBytes
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val PAPER_SIZE = stringPreferencesKey("paper_size")
        val PRINT_QUALITY = stringPreferencesKey("print_quality")
        val COLOR_MODE = stringPreferencesKey("color_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val WIFI_AUTO_DISCOVERY = booleanPreferencesKey("wifi_auto_discovery")
        val WIFI_DEFAULT_PORT = intPreferencesKey("wifi_default_port")
        val PREFER_IPP = booleanPreferencesKey("prefer_ipp")
        val USB_AUTO_DETECT = booleanPreferencesKey("usb_auto_detect")
        val AUTO_FALLBACK_SYSTEM = booleanPreferencesKey("auto_fallback_system")
        val COPIES = intPreferencesKey("copies")
    }

    val settingsFlow: Flow<PrintSettings> = context.printGoDataStore.data.map { prefs ->
        PrintSettings(
            themeStyle = prefs[Keys.THEME_STYLE]?.let {
                runCatching { AppThemeStyle.valueOf(it) }.getOrNull()
            } ?: AppThemeStyle.MODERN_BLUE,
            darkMode = prefs[Keys.DARK_MODE] ?: false,
            paperSize = prefs[Keys.PAPER_SIZE]?.let {
                runCatching { PaperSize.valueOf(it) }.getOrNull()
            } ?: PaperSize.A4,
            printQuality = prefs[Keys.PRINT_QUALITY]?.let {
                runCatching { PrintQuality.valueOf(it) }.getOrNull()
            } ?: PrintQuality.STANDARD,
            colorMode = prefs[Keys.COLOR_MODE]?.let {
                runCatching { ColorMode.valueOf(it) }.getOrNull()
            } ?: ColorMode.COLOR,
            language = prefs[Keys.LANGUAGE]?.let {
                runCatching { AppLanguage.valueOf(it) }.getOrNull()
            } ?: AppLanguage.ENGLISH,
            wifiAutoDiscovery = prefs[Keys.WIFI_AUTO_DISCOVERY] ?: true,
            wifiDefaultPort = prefs[Keys.WIFI_DEFAULT_PORT] ?: 9100,
            preferIppProtocol = prefs[Keys.PREFER_IPP] ?: true,
            usbAutoDetect = prefs[Keys.USB_AUTO_DETECT] ?: true,
            autoFallbackToSystemPrint = prefs[Keys.AUTO_FALLBACK_SYSTEM] ?: true,
            copies = (prefs[Keys.COPIES] ?: 1).coerceIn(1, 50)
        )
    }

    suspend fun updateTheme(style: AppThemeStyle) {
        context.printGoDataStore.edit { it[Keys.THEME_STYLE] = style.name }
    }

    suspend fun updateDarkMode(enabled: Boolean) {
        context.printGoDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun updatePaperSize(paperSize: PaperSize) {
        context.printGoDataStore.edit { it[Keys.PAPER_SIZE] = paperSize.name }
    }

    suspend fun updatePrintQuality(quality: PrintQuality) {
        context.printGoDataStore.edit { it[Keys.PRINT_QUALITY] = quality.name }
    }

    suspend fun updateColorMode(mode: ColorMode) {
        context.printGoDataStore.edit { it[Keys.COLOR_MODE] = mode.name }
    }

    suspend fun updateLanguage(language: AppLanguage) {
        context.printGoDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun updateWifiAutoDiscovery(enabled: Boolean) {
        context.printGoDataStore.edit { it[Keys.WIFI_AUTO_DISCOVERY] = enabled }
    }

    suspend fun updateWifiDefaultPort(port: Int) {
        context.printGoDataStore.edit { it[Keys.WIFI_DEFAULT_PORT] = port.coerceIn(1, 65535) }
    }

    suspend fun updatePreferIpp(prefer: Boolean) {
        context.printGoDataStore.edit { it[Keys.PREFER_IPP] = prefer }
    }

    suspend fun updateUsbAutoDetect(enabled: Boolean) {
        context.printGoDataStore.edit { it[Keys.USB_AUTO_DETECT] = enabled }
    }

    suspend fun updateAutoFallbackToSystem(enabled: Boolean) {
        context.printGoDataStore.edit { it[Keys.AUTO_FALLBACK_SYSTEM] = enabled }
    }

    suspend fun updateCopies(copies: Int) {
        context.printGoDataStore.edit { it[Keys.COPIES] = copies.coerceIn(1, 50) }
    }

    fun getExportsDir(): File = File(context.filesDir, "exports").apply { mkdirs() }
    fun getPrintCacheDir(): File = File(context.cacheDir, "print_cache").apply { mkdirs() }

    suspend fun calculateStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val cacheBytes = directorySize(getPrintCacheDir())
        val exportsDir = getExportsDir()
        val exportFiles = exportsDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val exportsBytes = exportFiles.sumOf { it.length() }
        StorageStats(
            cacheBytes = cacheBytes,
            exportsBytes = exportsBytes,
            exportedFileCount = exportFiles.size
        )
    }

    suspend fun clearTempCache(): Long = withContext(Dispatchers.IO) {
        val dir = getPrintCacheDir()
        val freed = directorySize(dir)
        dir.listFiles()?.forEach { it.deleteRecursively() }
        freed
    }

    suspend fun clearExports(): Long = withContext(Dispatchers.IO) {
        val dir = getExportsDir()
        val freed = directorySize(dir)
        dir.listFiles()?.forEach { it.deleteRecursively() }
        freed
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
