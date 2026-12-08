package com.efwiz.doublephonescreen.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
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
    private val writeMutex = Mutex()
    @Volatile private var socket: Socket? = null
    @Volatile private var output: DataOutputStream? = null

    fun connect(address: String) {
        scope.launch {
            try {
                val connection = Socket()
                connection.tcpNoDelay = true
                connection.keepAlive = true
                connection.connect(InetSocketAddress(address, FrameProtocol.PORT), 5_000)
                socket = connection
                output = DataOutputStream(BufferedOutputStream(connection.getOutputStream()))
                onConnectionChanged(true, null)
                readServer(connection)
            } catch (error: Exception) {
                onConnectionChanged(false, error.message ?: "Не удалось подключиться")
            } finally {
                runCatching { socket?.close() }
                socket = null
                output = null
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

    suspend fun sendTouch(action: Int, x: Float, y: Float, metaState: Int = 0) =
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                output?.apply {
                    writeByte(FrameProtocol.TYPE_TOUCH)
                    writeInt(action)
                    writeFloat(x.coerceIn(0f, 1f))
                    writeFloat(y.coerceIn(0f, 1f))
                    writeInt(metaState)
                    flush()
                }
            }
        }

    suspend fun sendKey(keyCode: Int, action: Int, metaState: Int, repeatCount: Int) =
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                output?.apply {
                    writeByte(FrameProtocol.TYPE_KEY)
                    writeInt(keyCode)
                    writeInt(action)
                    writeInt(metaState)
                    writeInt(repeatCount)
                    flush()
                }
            }
        }

    suspend fun sendPointer(
        action: Int,
        x: Float,
        y: Float,
        buttonState: Int,
        metaState: Int,
        horizontalScroll: Float = 0f,
        verticalScroll: Float = 0f
    ) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            output?.apply {
                writeByte(FrameProtocol.TYPE_POINTER)
                writeInt(action)
                writeFloat(x.coerceIn(0f, 1f))
                writeFloat(y.coerceIn(0f, 1f))
                writeInt(buttonState)
                writeInt(metaState)
                writeFloat(horizontalScroll)
                writeFloat(verticalScroll)
                flush()
            }
        }
    }

    fun close() {
        runCatching { socket?.close() }
        scope.cancel()
    }
}
