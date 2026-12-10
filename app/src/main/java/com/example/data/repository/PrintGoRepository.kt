package com.example.data.repository

import com.example.data.db.PrintHistoryDao
import com.example.data.db.PrintHistoryEntity
import com.example.data.db.PrinterConnectionType
import com.example.data.db.PrinterProtocol
import com.example.data.db.SavedPrinterDao
import com.example.data.db.SavedPrinterEntity
import kotlinx.coroutines.flow.Flow

class PrintGoRepository(
    private val printerDao: SavedPrinterDao,
    private val historyDao: PrintHistoryDao
) {
    val savedPrinters: Flow<List<SavedPrinterEntity>> = printerDao.observeAllPrinters()
    val defaultPrinter: Flow<SavedPrinterEntity?> = printerDao.observeDefaultPrinter()
    val allHistory: Flow<List<PrintHistoryEntity>> = historyDao.observeAllHistory()
    val recentHistory: Flow<List<PrintHistoryEntity>> = historyDao.observeRecentHistory(5)

    suspend fun saveAndSelectPrinter(printer: SavedPrinterEntity): SavedPrinterEntity {
        val existing = when (printer.typeEnum) {
            PrinterConnectionType.WIFI -> printerDao.findWifiPrinter(printer.host, printer.port)
            PrinterConnectionType.USB -> printerDao.findUsbPrinter(printer.usbVendorId, printer.usbProductId)
            PrinterConnectionType.SYSTEM -> printerDao.findSystemPrinter()
        }
        printerDao.clearDefaultFlags()
        val id = if (existing != null) {
            val updated = existing.copy(
                name = printer.name,
                protocol = printer.protocol,
                ippPath = printer.ippPath,
                usbDeviceName = printer.usbDeviceName,
                isDefault = true,
                lastStatus = printer.lastStatus,
                lastConnectedAt = System.currentTimeMillis()
            )
            printerDao.updatePrinter(updated)
            updated.id
        } else {
            printerDao.insertPrinter(
                printer.copy(isDefault = true, lastConnectedAt = System.currentTimeMillis())
            )
        }
        return printerDao.getPrinterById(id) ?: printer.copy(id = id, isDefault = true)
    }

    suspend fun selectDefaultPrinter(printerId: Long) {
        printerDao.clearDefaultFlags()
        printerDao.markDefault(printerId)
    }

    suspend fun updatePrinterStatus(printerId: Long, status: String) {
        printerDao.updateStatus(printerId, status)
    }

    suspend fun deletePrinter(printer: SavedPrinterEntity) {
        printerDao.deletePrinter(printer)
    }

    suspend fun ensureSystemPrinterFallback(): SavedPrinterEntity {
        val system = SavedPrinterEntity(
            name = "Android Native Print Driver",
            connectionType = PrinterConnectionType.SYSTEM.name,
            protocol = PrinterProtocol.ANDROID_PRINT.name,
            isDefault = true,
            lastStatus = "Ready (OS Print Spooler)"
        )
        return saveAndSelectPrinter(system)
    }

    suspend fun recordPrintJob(entry: PrintHistoryEntity): Long {
        return historyDao.insertHistory(entry)
    }

    suspend fun deleteHistoryItem(id: Long) {
        historyDao.deleteHistoryById(id)
    }

    suspend fun clearAllHistory() {
        historyDao.clearAllHistory()
    }
}
