package com.example.ui.util

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.InvoiceWithItems
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID

enum class ThermalPaperWidth(val charsPerLine: Int, val labelArabic: String) {
    MM_58(32, "58 ملم (صغير)"),
    MM_80(48, "80 ملم (قياسي)");

    companion object {
        fun fromChars(chars: Int): ThermalPaperWidth = if (chars >= 44) MM_80 else MM_58
    }
}

data class PairedPrinterInfo(
    val name: String,
    val address: String
)

data class PrinterPreferences(
    val defaultAddress: String = "",
    val defaultName: String = "",
    val paperWidth: ThermalPaperWidth = ThermalPaperWidth.MM_58
)

/**
 * Pure-JVM ESC/POS byte generator + real Android Bluetooth Classic SPP thermal printer client.
 */
object BluetoothThermalPrinter {

    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private const val PREFS_NAME = "almasnaa_thermal_printer_prefs"
    private const val KEY_ADDR = "default_printer_address"
    private const val KEY_NAME = "default_printer_name"
    private const val KEY_WIDTH = "paper_width_chars"

    // Standard ESC/POS command sequences
    private val CMD_INIT = byteArrayOf(0x1B, 0x40)
    private val CMD_ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
    private val CMD_ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)
    private val CMD_BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)
    private val CMD_BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)
    private val CMD_DOUBLE_HEIGHT_ON = byteArrayOf(0x1D, 0x21, 0x01)
    private val CMD_NORMAL_SIZE = byteArrayOf(0x1D, 0x21, 0x00)
    private val CMD_FEED_AND_CUT = byteArrayOf(0x0A, 0x0A, 0x0A, 0x1D, 0x56, 0x42, 0x00)

    fun loadPreferences(context: Context): PrinterPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return PrinterPreferences(
            defaultAddress = prefs.getString(KEY_ADDR, "").orEmpty(),
            defaultName = prefs.getString(KEY_NAME, "").orEmpty(),
            paperWidth = ThermalPaperWidth.fromChars(prefs.getInt(KEY_WIDTH, ThermalPaperWidth.MM_58.charsPerLine))
        )
    }

    fun savePreferences(context: Context, prefs: PrinterPreferences) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ADDR, prefs.defaultAddress)
            .putString(KEY_NAME, prefs.defaultName)
            .putInt(KEY_WIDTH, prefs.paperWidth.charsPerLine)
            .apply()
    }

    fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        emptyArray()
    }

    fun hasConnectPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun getAdapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    fun isBluetoothSupported(context: Context): Boolean = getAdapter(context) != null

    fun isBluetoothEnabled(context: Context): Boolean = getAdapter(context)?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun listPairedPrinters(context: Context): Result<List<PairedPrinterInfo>> = runCatching {
        if (!hasConnectPermission(context)) {
            error("يرجى منح صلاحية البلوتوث أولاً للوصول إلى الطابعات المقترنة.")
        }
        val adapter = getAdapter(context) ?: error("هذا الجهاز لا يدعم البلوتوث.")
        if (!adapter.isEnabled) {
            error("يرجى تفعيل البلوتوث من إعدادات الجهاز أولاً.")
        }
        val bonded: Set<BluetoothDevice> = adapter.bondedDevices.orEmpty()
        bonded.map { device ->
            PairedPrinterInfo(
                name = device.name?.takeIf { it.isNotBlank() } ?: "طابعة بلوتوث (${device.address})",
                address = device.address
            )
        }.sortedBy { it.name }
    }

    /**
     * Builds pure ESC/POS bytes for a thermal receipt. Kept free of Android framework calls
     * so unit tests can assert header, totals, line formatting, and ESC/POS init/cut opcodes.
     */
    fun buildEscPosReceiptBytes(
        invoiceWithItems: InvoiceWithItems,
        shopName: String,
        paperWidth: ThermalPaperWidth = ThermalPaperWidth.MM_58
    ): ByteArray {
        val width = paperWidth.charsPerLine
        val divider = "-".repeat(width)
        val inv = invoiceWithItems.invoice
        val out = ByteArrayOutputStream()

        fun writeLine(text: String) {
            out.write(text.toByteArray(Charsets.UTF_8))
            out.write('\n'.code)
        }

        fun pairLine(left: String, right: String): String {
            val spaces = (width - left.length - right.length).coerceAtLeast(1)
            return left + " ".repeat(spaces) + right
        }

        out.write(CMD_INIT)
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        out.write(CMD_DOUBLE_HEIGHT_ON)
        writeLine(shopName.ifBlank { "Almasnaa Store" })
        out.write(CMD_NORMAL_SIZE)
        out.write(CMD_BOLD_OFF)
        writeLine("Invoice: ${inv.invoiceNumber}")
        writeLine(FormatUtils.formatDateTime(inv.createdAt))
        writeLine(divider)

        out.write(CMD_ALIGN_LEFT)
        if (inv.customerName.isNotBlank()) {
            writeLine("Customer: ${inv.customerName}")
        }
        if (inv.cashierName.isNotBlank()) {
            writeLine("Cashier: ${inv.cashierName}")
        }
        val payLabel = if (inv.paymentMethod == "DEBT" || inv.paymentMethod == "CREDIT") "CREDIT/DEBT" else "CASH"
        writeLine("Payment: $payLabel")
        writeLine(divider)

        invoiceWithItems.items.forEach { item ->
            writeLine(item.productName)
            writeLine(
                pairLine(
                    "  ${item.quantity} x ${FormatUtils.formatNumber(item.unitRetailPrice)}",
                    FormatUtils.formatNumber(item.lineTotal)
                )
            )
        }

        writeLine(divider)
        if (inv.discount > 0.0) {
            writeLine(pairLine("Subtotal:", FormatUtils.formatCurrency(inv.subtotal)))
            writeLine(pairLine("Discount:", "-${FormatUtils.formatCurrency(inv.discount)}"))
        }
        out.write(CMD_BOLD_ON)
        writeLine(pairLine("TOTAL:", FormatUtils.formatCurrency(inv.totalAmount)))
        out.write(CMD_BOLD_OFF)

        FormatUtils.formatSecondaryEquivalentOrNull(inv.totalAmount)?.let { eq ->
            writeLine(pairLine("Equivalent:", eq))
        }

        if (inv.debtAmount > 0.0) {
            writeLine(pairLine("Paid:", FormatUtils.formatCurrency(inv.cashPaidAmount)))
            writeLine(pairLine("Remaining Debt:", FormatUtils.formatCurrency(inv.debtAmount)))
        }

        out.write(CMD_ALIGN_CENTER)
        writeLine(divider)
        writeLine("Thank you for your business!")
        out.write(CMD_FEED_AND_CUT)
        return out.toByteArray()
    }

    fun buildEscPosTestPageBytes(
        shopName: String,
        paperWidth: ThermalPaperWidth = ThermalPaperWidth.MM_58
    ): ByteArray {
        val divider = "-".repeat(paperWidth.charsPerLine)
        val out = ByteArrayOutputStream()
        fun line(t: String) {
            out.write(t.toByteArray(Charsets.UTF_8))
            out.write('\n'.code)
        }
        out.write(CMD_INIT)
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        line(shopName.ifBlank { "Almasnaa Store" })
        out.write(CMD_BOLD_OFF)
        line(divider)
        line("Thermal Printer Test OK")
        line("Paper: ${paperWidth.charsPerLine} chars/line")
        line(FormatUtils.formatDateTime(System.currentTimeMillis()))
        line(divider)
        out.write(CMD_FEED_AND_CUT)
        return out.toByteArray()
    }

    /**
     * Connects over Bluetooth Classic SPP RFCOMM and writes ESC/POS bytes.
     * Must be invoked on Dispatchers.IO.
     */
    @SuppressLint("MissingPermission")
    fun sendBytesToPrinter(
        context: Context,
        printerAddress: String,
        payload: ByteArray
    ): Result<Unit> = runCatching {
        if (!hasConnectPermission(context)) {
            error("صلاحية البلوتوث مطلوبة للطباعة.")
        }
        val adapter = getAdapter(context) ?: error("الجهاز لا يدعم البلوتوث.")
        if (!adapter.isEnabled) {
            error("يرجى تفعيل البلوتوث أولاً.")
        }
        val device = runCatching { adapter.getRemoteDevice(printerAddress) }
            .getOrElse { throw IOException("عنوان الطابعة غير صالح.") }

        var socket: BluetoothSocket? = null
        try {
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            runCatching { adapter.cancelDiscovery() }
            socket.connect()
            val stream = socket.outputStream
            stream.write(payload)
            stream.flush()
        } finally {
            runCatching { socket?.close() }
        }
    }
}
