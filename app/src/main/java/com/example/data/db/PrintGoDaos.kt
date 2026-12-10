package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedPrinterDao {
    @Query("SELECT * FROM saved_printers ORDER BY isDefault DESC, lastConnectedAt DESC")
    fun observeAllPrinters(): Flow<List<SavedPrinterEntity>>

    @Query("SELECT * FROM saved_printers WHERE isDefault = 1 LIMIT 1")
    fun observeDefaultPrinter(): Flow<SavedPrinterEntity?>

    @Query("SELECT * FROM saved_printers WHERE id = :id LIMIT 1")
    suspend fun getPrinterById(id: Long): SavedPrinterEntity?

    @Query("SELECT * FROM saved_printers WHERE host = :host AND port = :port LIMIT 1")
    suspend fun findWifiPrinter(host: String, port: Int): SavedPrinterEntity?

    @Query("SELECT * FROM saved_printers WHERE usbVendorId = :vid AND usbProductId = :pid LIMIT 1")
    suspend fun findUsbPrinter(vid: Int, pid: Int): SavedPrinterEntity?

    @Query("SELECT * FROM saved_printers WHERE connectionType = 'SYSTEM' LIMIT 1")
    suspend fun findSystemPrinter(): SavedPrinterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrinter(printer: SavedPrinterEntity): Long

    @Update
    suspend fun updatePrinter(printer: SavedPrinterEntity)

    @Query("UPDATE saved_printers SET isDefault = 0")
    suspend fun clearDefaultFlags()

    @Query("UPDATE saved_printers SET isDefault = 1, lastConnectedAt = :timestamp WHERE id = :id")
    suspend fun markDefault(id: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE saved_printers SET lastStatus = :status, lastConnectedAt = :timestamp WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, timestamp: Long = System.currentTimeMillis())

    @Delete
    suspend fun deletePrinter(printer: SavedPrinterEntity)
}

@Dao
interface PrintHistoryDao {
    @Query("SELECT * FROM print_history ORDER BY timestamp DESC")
    fun observeAllHistory(): Flow<List<PrintHistoryEntity>>

    @Query("SELECT * FROM print_history ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentHistory(limit: Int): Flow<List<PrintHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: PrintHistoryEntity): Long

    @Query("DELETE FROM print_history WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query("DELETE FROM print_history")
    suspend fun clearAllHistory()
}
