package com.efwiz.doublephonescreen.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket

class TcpDisplayClient(
    private val onConnectionChanged: (Boolean, String?) -> Unit,
    private val onFrame: (Bitmap) -> Unit,
    private val onCursor: (Boolean, Float, Float) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var socket: Socket? = null
    @Volatile private var outgoing: Channel<ByteArray>? = null
    @Volatile private var writerJob: Job? = null

    fun connect(address: String) {
        scope.launch {
            var connection: Socket? = null
            try {
                connection = Socket().apply {
                    tcpNoDelay = true
                    keepAlive = true
                    connect(InetSocketAddress(address, FrameProtocol.PORT), 5_000)
                }
                socket = connection

                val channel = Channel<ByteArray>(Channel.UNLIMITED)
                outgoing = channel
                val output = DataOutputStream(BufferedOutputStream(connection.getOutputStream()))
                writerJob = scope.launch(Dispatchers.IO) {
                    for (packet in channel) {
                        output.write(packet)
                        output.flush()
                    }
                }

                onConnectionChanged(true, null)
                readServer(connection)
            } catch (error: Exception) {
                onConnectionChanged(false, error.message ?: "Не удалось подключиться")
            } finally {
                outgoing?.close()
                writerJob?.cancel()
                runCatching { connection?.close() }
                if (socket === connection) socket = null
                outgoing = null
                writerJob = null
                onConnectionChanged(false, null)
            }
        }
    }

    private fun readServer(connection: Socket) {
        val input = DataInputStream(BufferedInputStream(connection.getInputStream()))
        while (!connection.isClosed && connection.isConnected) {
            when (input.readUnsignedByte()) {
                FrameProtocol.TYPE_FRAME -> {
                    val size = input.readInt()
                    require(size in 1..FrameProtocol.MAX_FRAME_BYTES) { "Invalid frame size" }
                    val bytes = ByteArray(size)
                    input.readFully(bytes)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let(onFrame)
                }
                FrameProtocol.TYPE_CURSOR -> {
                    onCursor(input.readBoolean(), input.readFloat(), input.readFloat())
                }
                else -> throw IllegalStateException("Unknown server packet")
            }
        }
    }

    /**
     * Packets are enqueued synchronously on the UI thread and written by one
     * IO coroutine. This preserves DOWN -> MOVE -> UP order during touch scrolls.
     */
    private fun enqueuePacket(write: (DataOutputStream) -> Unit) {
        val buffer = ByteArrayOutputStream()
        try {
            DataOutputStream(buffer).use(write)
            outgoing?.trySend(buffer.toByteArray())
        } catch (_: Exception) {
            // The connection may be closing while an input event arrives.
        }
    }

    fun sendTouch(action: Int, x: Float, y: Float, metaState: Int = 0) {
        enqueuePacket { output ->
            output.writeByte(FrameProtocol.TYPE_TOUCH)
            output.writeInt(action)
            output.writeFloat(x.coerceIn(0f, 1f))
            output.writeFloat(y.coerceIn(0f, 1f))
            output.writeInt(metaState)
        }
    }

    fun sendKey(keyCode: Int, action: Int, metaState: Int, repeatCount: Int) {
        enqueuePacket { output ->
            output.writeByte(FrameProtocol.TYPE_KEY)
            output.writeInt(keyCode)
            output.writeInt(action)
            output.writeInt(metaState)
            output.writeInt(repeatCount)
        }
    }

    fun sendPointer(
        action: Int,
        x: Float,
        y: Float,
        buttonState: Int,
        metaState: Int,
        actionButton: Int = 0,
        horizontalScroll: Float = 0f,
        verticalScroll: Float = 0f
    ) {
        enqueuePacket { output ->
            output.writeByte(FrameProtocol.TYPE_POINTER)
            output.writeInt(action)
            output.writeFloat(x.coerceIn(0f, 1f))
            output.writeFloat(y.coerceIn(0f, 1f))
            output.writeInt(buttonState)
            output.writeInt(metaState)
            output.writeInt(actionButton)
            output.writeFloat(horizontalScroll)
            output.writeFloat(verticalScroll)
        }
    }

    fun close() {
        outgoing?.close()
        runCatching { socket?.close() }
        scope.cancel()
    }
}
