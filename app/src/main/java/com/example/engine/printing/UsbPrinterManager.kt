package com.example.engine.printing

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class DetectedUsbPrinter(
    val device: UsbDevice,
    val displayName: String,
    val vendorId: Int,
    val productId: Int,
    val devicePath: String,
    val isPrinterClass: Boolean,
    val hasPermission: Boolean
)

/**
 * Direct USB OTG Printer Manager using Android UsbManager.
 * Supports USB Printer Class (0x07), runtime USB permission flow, and chunked bulk OUT streaming.
 */
class UsbPrinterManager(private val context: Context) {

    companion object {
        const val ACTION_USB_PERMISSION = "com.example.PRINT_GO_USB_PERMISSION"
    }

    private val usbManager: UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val _usbPrinters = MutableStateFlow<List<DetectedUsbPrinter>>(emptyList())
    val usbPrinters: StateFlow<List<DetectedUsbPrinter>> = _usbPrinters.asStateFlow()

    private val _permissionMessage = MutableStateFlow<String?>(null)
    val permissionMessage: StateFlow<String?> = _permissionMessage.asStateFlow()

    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }
                    _permissionMessage.value = if (granted) {
                        "USB permission granted for ${device?.productName ?: "USB Printer"}"
                    } else {
                        "USB permission denied by user"
                    }
                    scanUsbDevices(includeAllDevices = true)
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    scanUsbDevices(includeAllDevices = false)
                }
            }
        }
    }

    fun registerReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            context,
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }

    fun unregisterReceiver() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(usbReceiver) }
        receiverRegistered = false
    }

    fun scanUsbDevices(includeAllDevices: Boolean = false): List<DetectedUsbPrinter> {
        val manager = usbManager ?: return emptyList()
        val found = manager.deviceList.values.mapNotNull { device ->
            val isPrinter = isUsbPrinterDevice(device)
            if (!includeAllDevices && !isPrinter) return@mapNotNull null
            val name = buildString {
                val mfg = device.manufacturerName?.takeIf { it.isNotBlank() }
                val prod = device.productName?.takeIf { it.isNotBlank() }
                if (mfg != null) append(mfg).append(" ")
                append(prod ?: "USB Printer ${device.vendorId.toString(16).uppercase()}")
            }.trim()
            DetectedUsbPrinter(
                device = device,
                displayName = name,
                vendorId = device.vendorId,
                productId = device.productId,
                devicePath = device.deviceName,
                isPrinterClass = isPrinter,
                hasPermission = manager.hasPermission(device)
            )
        }
        _usbPrinters.value = found
        return found
    }

    fun requestUsbPermission(device: UsbDevice) {
        val manager = usbManager ?: return
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getBroadcast(context, device.deviceId, intent, flags)
        manager.requestPermission(device, pendingIntent)
    }

    fun findDevice(vendorId: Int, productId: Int): UsbDevice? {
        return usbManager?.deviceList?.values?.firstOrNull {
            it.vendorId == vendorId && it.productId == productId
        }
    }

    suspend fun sendBytesToUsbPrinter(
        vendorId: Int,
        productId: Int,
        payload: ByteArray,
        isPaused: () -> Boolean,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val manager = usbManager
            ?: return@withContext Result.failure(IllegalStateException("USB Host service unavailable on this device"))
        val device = findDevice(vendorId, productId)
            ?: return@withContext Result.failure(IllegalStateException("USB printer disconnected. Reconnect OTG cable and retry."))

        if (!manager.hasPermission(device)) {
            requestUsbPermission(device)
            return@withContext Result.failure(SecurityException("USB permission required. Approve the USB prompt and tap Retry."))
        }

        val (usbInterface, outEndpoint) = findBulkOutEndpoint(device)
            ?: return@withContext Result.failure(IllegalStateException("No USB bulk OUT printing endpoint found on ${device.productName ?: "device"}"))

        val connection = manager.openDevice(device)
            ?: return@withContext Result.failure(IllegalStateException("Could not open USB device connection"))

        try {
            if (!connection.claimInterface(usbInterface, true)) {
                return@withContext Result.failure(IllegalStateException("Failed to claim USB printer interface"))
            }
            val chunkSize = outEndpoint.maxPacketSize.coerceIn(512, 16384)
            var offset = 0
            val total = payload.size.coerceAtLeast(1)

            while (offset < payload.size) {
                while (isPaused() && !isCancelled()) {
                    delay(120)
                }
                if (isCancelled()) {
                    return@withContext Result.failure(IllegalStateException("Cancelled by user"))
                }
                val len = minOf(chunkSize, payload.size - offset)
                val chunk = payload.copyOfRange(offset, offset + len)
                val sent = connection.bulkTransfer(outEndpoint, chunk, len, 5000)
                if (sent < 0) {
                    return@withContext Result.failure(IllegalStateException("USB bulk transfer failed at byte $offset"))
                }
                offset += sent.coerceAtLeast(len)
                onProgress((offset.toFloat() / total.toFloat()).coerceIn(0f, 1f))
            }
            Result.success(Unit)
        } finally {
            runCatching { connection.releaseInterface(usbInterface) }
            runCatching { connection.close() }
        }
    }

    private fun isUsbPrinterDevice(device: UsbDevice): Boolean {
        if (device.deviceClass == UsbConstants.USB_CLASS_PRINTER) return true
        for (i in 0 until device.interfaceCount) {
            if (device.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                return true
            }
        }
        return false
    }

    private fun findBulkOutEndpoint(device: UsbDevice): Pair<UsbInterface, UsbEndpoint>? {
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            for (e in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    ep.direction == UsbConstants.USB_DIR_OUT
                ) {
                    return iface to ep
                }
            }
        }
        return null
    }
}
