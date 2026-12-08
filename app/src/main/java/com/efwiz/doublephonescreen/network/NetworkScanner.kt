package com.efwiz.doublephonescreen.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference

object NetworkScanner {

    suspend fun findServer(): String? = withContext(Dispatchers.IO) {
        val discovered = AtomicReference<String?>(null)
        val prefixes = NetworkAddress.scanPrefixes()

        for (prefix in prefixes) {
            coroutineScope {
                val gate = Semaphore(24)
                (2..254).map { host ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            if (discovered.get() != null) return@withPermit
                            val address = "$prefix.$host"
                            try {
                                Socket().use { socket ->
                                    socket.connect(InetSocketAddress(address, FrameProtocol.PORT), 180)
                                    discovered.compareAndSet(null, address)
                                }
                            } catch (_: Exception) {
                                // Most addresses are not hosts; keep scanning the subnet.
                            }
                        }
                    }
                }.awaitAll()
            }
            discovered.get()?.let { return@withContext it }
        }
        null
    }
}
