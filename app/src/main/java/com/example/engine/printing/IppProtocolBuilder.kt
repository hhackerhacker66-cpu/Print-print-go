package com.example.engine.printing

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets

/**
 * RFC 8011 compliant IPP (Internet Printing Protocol) 2.0 binary packet builder
 * and PJL wrapper for direct Wi-Fi / LAN printer communication without third-party apps.
 */
object IppProtocolBuilder {
    private const val IPP_VERSION_MAJOR = 2
    private const val IPP_VERSION_MINOR = 0

    const val OP_PRINT_JOB: Short = 0x0002
    const val OP_GET_PRINTER_ATTRIBUTES: Short = 0x000B

    private const val TAG_OPERATION_ATTRIBUTES = 0x01
    private const val TAG_JOB_ATTRIBUTES = 0x02
    private const val TAG_END_OF_ATTRIBUTES = 0x03

    private const val TAG_INTEGER = 0x21
    private const val TAG_NAME_WITHOUT_LANG = 0x42
    private const val TAG_KEYWORD = 0x44
    private const val TAG_URI = 0x45
    private const val TAG_CHARSET = 0x47
    private const val TAG_NATURAL_LANGUAGE = 0x48
    private const val TAG_MIME_MEDIA_TYPE = 0x49

    fun buildGetPrinterAttributesRequest(
        printerUri: String,
        requestId: Int = 1
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)
        dos.writeByte(IPP_VERSION_MAJOR)
        dos.writeByte(IPP_VERSION_MINOR)
        dos.writeShort(OP_GET_PRINTER_ATTRIBUTES.toInt())
        dos.writeInt(requestId)

        dos.writeByte(TAG_OPERATION_ATTRIBUTES)
        writeStringAttr(dos, TAG_CHARSET, "attributes-charset", "utf-8")
        writeStringAttr(dos, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en")
        writeStringAttr(dos, TAG_URI, "printer-uri", printerUri)
        writeStringAttr(dos, TAG_KEYWORD, "requested-attributes", "printer-state")
        writeStringAttr(dos, TAG_KEYWORD, "", "printer-state-reasons")
        writeStringAttr(dos, TAG_KEYWORD, "", "printer-make-and-model")
        writeStringAttr(dos, TAG_KEYWORD, "", "document-format-supported")

        dos.writeByte(TAG_END_OF_ATTRIBUTES)
        dos.flush()
        return baos.toByteArray()
    }

    fun buildPrintJobHeader(
        printerUri: String,
        jobName: String,
        documentFormat: String = "application/pdf",
        copies: Int = 1,
        grayscale: Boolean = false,
        requestId: Int = 2
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)
        dos.writeByte(IPP_VERSION_MAJOR)
        dos.writeByte(IPP_VERSION_MINOR)
        dos.writeShort(OP_PRINT_JOB.toInt())
        dos.writeInt(requestId)

        dos.writeByte(TAG_OPERATION_ATTRIBUTES)
        writeStringAttr(dos, TAG_CHARSET, "attributes-charset", "utf-8")
        writeStringAttr(dos, TAG_NATURAL_LANGUAGE, "attributes-natural-language", "en")
        writeStringAttr(dos, TAG_URI, "printer-uri", printerUri)
        writeStringAttr(dos, TAG_NAME_WITHOUT_LANG, "requesting-user-name", "PrintGo")
        writeStringAttr(dos, TAG_NAME_WITHOUT_LANG, "job-name", jobName.take(120))
        writeStringAttr(dos, TAG_MIME_MEDIA_TYPE, "document-format", documentFormat)

        dos.writeByte(TAG_JOB_ATTRIBUTES)
        writeIntAttr(dos, "copies", copies.coerceIn(1, 50))
        writeStringAttr(
            dos,
            TAG_KEYWORD,
            "print-color-mode",
            if (grayscale) "monochrome" else "color"
        )

        dos.writeByte(TAG_END_OF_ATTRIBUTES)
        dos.flush()
        return baos.toByteArray()
    }

    fun buildPjlPdfPrefix(jobName: String, copies: Int, grayscale: Boolean): ByteArray {
        val safeName = jobName.replace("\"", "").take(64)
        val colorDirective = if (grayscale) "@PJL SET RENDERMODE=GRAYSCALE\r\n" else ""
        val pjl = buildString {
            append("\u001B%-12345X@PJL JOB NAME=\"$safeName\"\r\n")
            append("@PJL SET COPIES=${copies.coerceIn(1, 50)}\r\n")
            append(colorDirective)
            append("@PJL ENTER LANGUAGE=PDF\r\n")
        }
        return pjl.toByteArray(StandardCharsets.US_ASCII)
    }

    fun buildPjlSuffix(): ByteArray {
        return "\u001B%-12345X@PJL EOJ\r\n\u001B%-12345X".toByteArray(StandardCharsets.US_ASCII)
    }

    data class IppResponseSummary(
        val statusCode: Int,
        val isSuccess: Boolean,
        val statusLabel: String
    )

    fun parseIppResponse(bytes: ByteArray): IppResponseSummary {
        if (bytes.size < 8) {
            return IppResponseSummary(-1, false, "Incomplete IPP response")
        }
        val statusCode = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
        val isSuccess = statusCode in 0x0000..0x00FF
        val label = when (statusCode) {
            0x0000 -> "Ready (IPP OK)"
            0x0001 -> "Ready (OK, attributes ignored)"
            0x0002 -> "Ready (OK, conflicting attributes)"
            0x040A -> "Format unsupported by printer"
            0x040B -> "Printer busy"
            0x0500 -> "Printer internal error"
            0x0507 -> "Printer busy / warming up"
            else -> if (isSuccess) "Ready (IPP 0x${statusCode.toString(16)})"
            else "IPP error 0x${statusCode.toString(16)}"
        }
        return IppResponseSummary(statusCode, isSuccess, label)
    }

    private fun writeStringAttr(
        dos: DataOutputStream,
        valueTag: Int,
        name: String,
        value: String
    ) {
        val nameBytes = name.toByteArray(StandardCharsets.UTF_8)
        val valueBytes = value.toByteArray(StandardCharsets.UTF_8)
        dos.writeByte(valueTag)
        dos.writeShort(nameBytes.size)
        dos.write(nameBytes)
        dos.writeShort(valueBytes.size)
        dos.write(valueBytes)
    }

    private fun writeIntAttr(
        dos: DataOutputStream,
        name: String,
        value: Int
    ) {
        val nameBytes = name.toByteArray(StandardCharsets.UTF_8)
        dos.writeByte(TAG_INTEGER)
        dos.writeShort(nameBytes.size)
        dos.write(nameBytes)
        dos.writeShort(4)
        dos.writeInt(value)
    }
}
