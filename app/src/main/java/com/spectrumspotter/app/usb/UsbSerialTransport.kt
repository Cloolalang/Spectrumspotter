package com.spectrumspotter.app.usb

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.spectrumspotter.app.debug.DebugLog
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class UsbSerialTransport(
    private val usbManager: UsbManager,
    private val device: UsbDevice,
) : RfeTransport {
    override val label: String =
        device.productName ?: "RF Explorer CP2102"

    private val running = AtomicBoolean(false)
    private var port: UsbSerialPort? = null
    private var reader: Thread? = null

    override fun open(onBytes: (ByteArray) -> Unit, onClosed: (String?) -> Unit) {
        DebugLog.log(
            "USB open ${device.deviceName} vid=%04X pid=%04X".format(device.vendorId, device.productId),
        )
        val driver = UsbSerialProber.getDefaultProber().probeDevice(device)
            ?: throw IOException("No USB serial driver found for this device")
        val connection = usbManager.openDevice(device)
            ?: throw IOException("Could not open the USB device. Grant USB permission and try again.")
        val serialPort = driver.ports.first()
        serialPort.open(connection)
        serialPort.setParameters(BAUD_RATE, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
        serialPort.dtr = true
        serialPort.rts = true
        DebugLog.log("USB serial open at $BAUD_RATE baud, ports=${driver.ports.size}")
        port = serialPort
        running.set(true)
        reader = Thread({
            val buffer = ByteArray(4096)
            try {
                while (running.get()) {
                    val read = serialPort.read(buffer, READ_TIMEOUT_MS)
                    if (read > 0) {
                        val chunk = buffer.copyOf(read)
                        DebugLog.log("USB rx ${DebugLog.hex(chunk)}")
                        onBytes(chunk)
                    }
                }
                onClosed(null)
            } catch (error: Exception) {
                if (running.get()) {
                    DebugLog.log("USB read failed: ${error.message}")
                    onClosed(error.message ?: "USB read failed")
                } else {
                    onClosed(null)
                }
            }
        }, "rfe-usb-reader").also { it.start() }
    }

    override fun write(data: ByteArray) {
        val serialPort = port ?: throw IOException("USB serial port is not open")
        DebugLog.log("USB tx ${DebugLog.commandText(data)}")
        serialPort.write(data, WRITE_TIMEOUT_MS)
    }

    override fun close() {
        DebugLog.log("USB close")
        running.set(false)
        try {
            port?.close()
        } catch (_: Exception) {
        }
        port = null
        reader = null
    }

    companion object {
        const val VENDOR_ID = 0x10C4
        const val PRODUCT_ID = 0xEA60
        const val BAUD_RATE = 500_000
        private const val READ_TIMEOUT_MS = 200
        private const val WRITE_TIMEOUT_MS = 500

        fun findDevice(usbManager: UsbManager): UsbDevice? {
            return usbManager.deviceList.values.firstOrNull { device ->
                device.vendorId == VENDOR_ID && device.productId == PRODUCT_ID
            } ?: UsbSerialProber.getDefaultProber()
                .findAllDrivers(usbManager)
                .firstOrNull()
                ?.device
        }
    }
}
