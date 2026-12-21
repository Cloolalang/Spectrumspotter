package com.spectrumspotter.app.usb

interface RfeTransport {
    val label: String
    fun open(onBytes: (ByteArray) -> Unit, onClosed: (String?) -> Unit)
    fun write(data: ByteArray)
    fun close()
}
