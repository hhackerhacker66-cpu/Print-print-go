package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PrintJobStatus(val label: String) {
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

@Entity(tableName = "print_history")
data class PrintHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentName: String,
    val documentType: String, // PDF, Photo, Passport, ID Card, QR Code
    val printerName: String,
    val pageCount: Int,
    val status: String,       // PrintJobStatus.name
    val statusDetail: String = "",
    val filePath: String = "",
    val timestamp: Long = System.currentTimeMillis()
) {
    val statusEnum: PrintJobStatus
        get() = runCatching { PrintJobStatus.valueOf(status) }
            .getOrDefault(PrintJobStatus.COMPLETED)
}
