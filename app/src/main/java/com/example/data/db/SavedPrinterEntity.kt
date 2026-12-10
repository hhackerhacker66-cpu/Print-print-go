package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PrinterConnectionType(val label: String) {
    WIFI("Wi-Fi Direct / LAN"),
    USB("USB OTG"),
    SYSTEM("Android Print Spooler")
}

enum class PrinterProtocol(val label: String, val defaultPort: Int) {
    IPP("IPP / AirPrint / Mopria", 631),
    RAW_9100("Raw Socket / JetDirect (PCL/PDF)", 9100),
    USB_RAW("USB OTG Direct Printer Class", 0),
    ANDROID_PRINT("Native OS Print Driver", 0)
}

@Entity(tableName = "saved_printers")
data class SavedPrinterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val connectionType: String, // PrinterConnectionType.name
    val protocol: String,       // PrinterProtocol.name
    val host: String = "",
    val port: Int = 9100,
    val ippPath: String = "/ipp/print",
    val usbVendorId: Int = 0,
    val usbProductId: Int = 0,
    val usbDeviceName: String = "",
    val isDefault: Boolean = false,
    val lastStatus: String = "Ready",
    val lastConnectedAt: Long = System.currentTimeMillis()
) {
    val typeEnum: PrinterConnectionType
        get() = runCatching { PrinterConnectionType.valueOf(connectionType) }
            .getOrDefault(PrinterConnectionType.WIFI)

    val protocolEnum: PrinterProtocol
        get() = runCatching { PrinterProtocol.valueOf(protocol) }
            .getOrDefault(PrinterProtocol.RAW_9100)

    val endpointSummary: String
        get() = when (typeEnum) {
            PrinterConnectionType.WIFI -> "$host:$port (${protocolEnum.name})"
            PrinterConnectionType.USB -> "USB VID:${usbVendorId.toString(16).uppercase()} PID:${usbProductId.toString(16).uppercase()}"
            PrinterConnectionType.SYSTEM -> "Built-in Android Print Service"
        }
}
