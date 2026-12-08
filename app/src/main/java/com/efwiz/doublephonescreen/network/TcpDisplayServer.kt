package com.efwiz.doublephonescreen.network

import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException

class TcpDisplayServer(
    private val onClientChanged: (Boolean) -> Unit,
    private val onInput: (RemoteInput) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var clientSocket: Socket? = null
    @Volatile private var output: DataOutputStream? = null

    val isConnected: Boolean
        get() = clientSocket?.isConnected == true && clientSocket?.isClosed == false

    fun start() {
        scope.launch {
            try {
                ServerSocket().use { listener ->
                    listener.reuseAddress = true
                    listener.bind(java.net.InetSocketAddress(FrameProtocol.PORT))
                    serverSocket = listener
                    while (isActive) {
                        val socket = listener.accept()
                        socket.tcpNoDelay = true
                        socket.keepAlive = true

                        runCatching { clientSocket?.close() }
                        clientSocket = socket
                        output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                        onClientChanged(true)

                        try {
                            readClient(socket)
                        } catch (_: Exception) {
                            // A client disconnect simply returns the server to waiting state.
                        } finally {
                            if (clientSocket === socket) {
                                clientSocket = null
                                output = null
                                onClientChanged(false)
                            }
                            runCatching { socket.close() }
                        }
                    }
                }
            } catch (_: SocketException) {
                // Expected when the activity closes the listening socket.
            } catch (_: Exception) {
                onClientChanged(false)
            }
        }
    }

    suspend fun sendFrame(bitmap: Bitmap) = withContext(Dispatchers.IO) {
        try {
            val stream = output ?: return@withContext
            val bytes = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 70, bytes)
            val payload = bytes.toByteArray()
            if (payload.isEmpty() || payload.size > FrameProtocol.MAX_FRAME_BYTES) {
                return@withContext
            }
            writeMutex.withLock {
                if (output === stream) {
                    stream.writeByte(FrameProtocol.TYPE_FRAME)
                    stream.writeInt(payload.size)
                    stream.write(payload)
                    stream.flush()
                }
            }
        } catch (_: Exception) {
            // The read loop will observe a broken socket and reset connection state.
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    suspend fun sendCursor(visible: Boolean, x: Float, y: Float) = withContext(Dispatchers.IO) {
        val stream = output ?: return@withContext
        runCatching {
            writeMutex.withLock {
                if (output === stream) {
                    stream.writeByte(FrameProtocol.TYPE_CURSOR)
                    stream.writeBoolean(visible)
                    stream.writeFloat(x.coerceIn(0f, 1f))
                    stream.writeFloat(y.coerceIn(0f, 1f))
                    stream.flush()
                }
            }
        }
    }

    private fun readClient(socket: Socket) {
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        while (!socket.isClosed && isConnected) {
            when (input.readUnsignedByte()) {
                FrameProtocol.TYPE_TOUCH -> {
                    val action = input.readInt()
                    val x = input.readFloat()
                    val y = input.readFloat()
                    val meta = input.readInt()
                    onInput(RemoteInput.Touch(action, x, y, meta))
                }
                FrameProtocol.TYPE_KEY -> {
                    val keyCode = input.readInt()
                    val action = input.readInt()
                    val meta = input.readInt()
                    val repeat = input.readInt()
                    onInput(RemoteInput.Key(keyCode, action, meta, repeat))
                }
                FrameProtocol.TYPE_POINTER -> {
                    val action = input.readInt()
                    val x = input.readFloat()
                    val y = input.readFloat()
                    val buttons = input.readInt()
                    val meta = input.readInt()
                    val actionButton = input.readInt()
                    val horizontal = input.readFloat()
                    val vertical = input.readFloat()
                    onInput(RemoteInput.Pointer(action, x, y, buttons, meta, actionButton, horizontal, vertical))
                }
                else -> throw IllegalStateException("Unknown control packet")
            }
        }
    }

    fun close() {
        runCatching { clientSocket?.close() }
        runCatching { serverSocket?.close() }
        scope.cancel()
    }
}
