package com.example.temporaptor.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat

object UsbSerialLink {
    enum class State(val label: String) {
        NO_DEVICE("Sin cable USB"),
        WAITING_PERMISSION("Esperando permiso USB"),
        DENIED("Permiso USB denegado"),
        CONNECTED("Conectado por USB (CH340)"),
        ERROR("Error en el puerto USB")
    }

    private const val ACTION_USB_PERMISSION = "com.example.temporaptor.USB_PERMISSION"
    private const val VENDOR_QINHENG = 0x1A86
    private val SUPPORTED_PRODUCTS = setOf(0x7523, 0x5523, 0x7522)
    private const val BAUD_RATE = 115200
    private const val USB_TIMEOUT_MS = 300
    private const val PERMISSION_RETRY_MS = 30_000L

    @Volatile
    var state: State = State.NO_DEVICE
        private set

    private var appContext: Context? = null
    private var usbManager: UsbManager? = null
    private var device: UsbDevice? = null
    private var connection: UsbDeviceConnection? = null
    private var usbInterface: UsbInterface? = null
    private var endpointIn: UsbEndpoint? = null
    private var endpointOut: UsbEndpoint? = null
    private var lastPermissionRequest = 0L
    private val pending = StringBuilder()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    state = if (granted) State.NO_DEVICE else State.DENIED
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> synchronized(this@UsbSerialLink) { close() }
            }
        }
    }

    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        usbManager = ctx.getSystemService(Context.USB_SERVICE) as? UsbManager
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun isDevicePresent(): Boolean = findDevice() != null

    private fun findDevice(): UsbDevice? =
        usbManager?.deviceList?.values?.firstOrNull {
            it.vendorId == VENDOR_QINHENG && it.productId in SUPPORTED_PRODUCTS
        }

    @Synchronized
    fun request(line: String, timeoutMs: Long = 1500): String? {
        if (!ensureOpen()) return null
        val conn = connection ?: return null
        val out = endpointOut ?: return null
        val bytes = (line.trim() + "\n").toByteArray(Charsets.US_ASCII)
        if (conn.bulkTransfer(out, bytes, bytes.size, USB_TIMEOUT_MS) < 0) {
            close()
            state = State.ERROR
            return null
        }
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val l = readLine(deadline) ?: break
            val start = l.indexOf('{')
            if (!l.startsWith("#") && start >= 0) return l.substring(start)
        }
        return null
    }

    private fun readLine(deadline: Long): String? {
        val conn = connection ?: return null
        val input = endpointIn ?: return null
        val buf = ByteArray(input.maxPacketSize.coerceAtLeast(64))
        while (System.currentTimeMillis() < deadline) {
            val nl = pending.indexOf("\n")
            if (nl >= 0) {
                val line = pending.substring(0, nl).trimEnd('\r')
                pending.delete(0, nl + 1)
                return line
            }
            val n = conn.bulkTransfer(input, buf, buf.size, USB_TIMEOUT_MS)
            if (n > 0) {
                pending.append(String(buf, 0, n, Charsets.UTF_8))
                if (pending.length > 8192) pending.setLength(0)
            }
        }
        return null
    }

    private fun ensureOpen(): Boolean {
        val manager = usbManager ?: return false
        val found = findDevice()
        if (found == null) {
            close()
            if (state != State.DENIED) state = State.NO_DEVICE
            return false
        }
        if (connection != null && device?.deviceId == found.deviceId) return true
        close()

        if (!manager.hasPermission(found)) {
            val now = System.currentTimeMillis()
            if (now - lastPermissionRequest > PERMISSION_RETRY_MS) {
                lastPermissionRequest = now
                val ctx = appContext ?: return false
                val intent = Intent(ACTION_USB_PERMISSION).setPackage(ctx.packageName)
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                manager.requestPermission(found, PendingIntent.getBroadcast(ctx, 0, intent, flags))
            }
            state = State.WAITING_PERMISSION
            return false
        }

        return try {
            openCh340(manager, found)
        } catch (_: Exception) {
            close()
            state = State.ERROR
            false
        }
    }

    private fun openCh340(manager: UsbManager, dev: UsbDevice): Boolean {
        val conn = manager.openDevice(dev) ?: run { state = State.ERROR; return false }
        val intf = dev.getInterface(0)
        if (!conn.claimInterface(intf, true)) {
            conn.close(); state = State.ERROR; return false
        }
        var inEp: UsbEndpoint? = null
        var outEp: UsbEndpoint? = null
        for (i in 0 until intf.endpointCount) {
            val ep = intf.getEndpoint(i)
            if (ep.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
            if (ep.direction == UsbConstants.USB_DIR_IN) inEp = ep else outEp = ep
        }
        if (inEp == null || outEp == null) {
            conn.releaseInterface(intf); conn.close(); state = State.ERROR; return false
        }
        connection = conn
        usbInterface = intf
        endpointIn = inEp
        endpointOut = outEp
        device = dev

        controlIn(0x5F, 0, 0)
        check(controlOut(0xA1, 0, 0) >= 0)
        setBaudRate(BAUD_RATE)
        controlIn(0x95, 0x2518, 0)
        check(controlOut(0x9A, 0x2518, 0xC3) >= 0)
        controlIn(0x95, 0x0706, 0)
        check(controlOut(0xA1, 0x501F, 0xD90A) >= 0)
        setBaudRate(BAUD_RATE)
        controlOut(0xA4, 0xFF, 0)

        pending.setLength(0)
        val buf = ByteArray(inEp.maxPacketSize.coerceAtLeast(64))
        for (i in 0 until 20) {
            if (conn.bulkTransfer(inEp, buf, buf.size, 50) <= 0) break
        }
        pending.setLength(0)

        state = State.CONNECTED
        return true
    }

    private fun setBaudRate(baud: Int) {
        var factor = 1532620800L / baud
        var divisor = 3L
        while (factor > 0xFFF0 && divisor > 0) {
            factor = factor shr 3
            divisor--
        }
        factor = 0x10000 - factor
        divisor = divisor or 0x0080
        val v1 = ((factor and 0xFF00) or divisor).toInt()
        val v2 = (factor and 0xFF).toInt()
        check(controlOut(0x9A, 0x1312, v1) >= 0)
        check(controlOut(0x9A, 0x0F2C, v2) >= 0)
    }

    private fun controlOut(request: Int, value: Int, index: Int): Int =
        connection?.controlTransfer(
            UsbConstants.USB_TYPE_VENDOR or UsbConstants.USB_DIR_OUT,
            request, value, index, null, 0, USB_TIMEOUT_MS
        ) ?: -1

    private fun controlIn(request: Int, value: Int, index: Int): Int {
        val buf = ByteArray(2)
        return connection?.controlTransfer(
            UsbConstants.USB_TYPE_VENDOR or UsbConstants.USB_DIR_IN,
            request, value, index, buf, buf.size, USB_TIMEOUT_MS
        ) ?: -1
    }

    private fun close() {
        try {
            usbInterface?.let { connection?.releaseInterface(it) }
            connection?.close()
        } catch (_: Exception) {
        }
        connection = null
        usbInterface = null
        endpointIn = null
        endpointOut = null
        device = null
        pending.setLength(0)
        if (state == State.CONNECTED || state == State.ERROR) state = State.NO_DEVICE
    }
}
