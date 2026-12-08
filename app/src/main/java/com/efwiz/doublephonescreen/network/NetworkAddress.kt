package com.efwiz.doublephonescreen.network

import java.net.Inet4Address
import java.net.NetworkInterface

object NetworkAddress {

    fun currentIpv4(): String? {
        val addresses = mutableListOf<String>()
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        while (interfaces.hasMoreElements()) {
            val network = interfaces.nextElement()
            if (!runCatching { network.isUp && !network.isLoopback }.getOrDefault(false)) continue
            val entries = network.inetAddresses
            while (entries.hasMoreElements()) {
                val address = entries.nextElement()
                if (address is Inet4Address && !address.isLoopbackAddress) {
                    addresses += address.hostAddress ?: continue
                }
            }
        }
        return addresses.firstOrNull { it.startsWith("192.168.42.") }
            ?: addresses.firstOrNull { it.startsWith("192.168.43.") }
            ?: addresses.firstOrNull { it.startsWith("192.168.") }
            ?: addresses.firstOrNull()
    }

    fun scanPrefixes(): List<String> {
        val prefixes = linkedSetOf<String>()
        currentIpv4()?.let { address ->
            val parts = address.split(".")
            if (parts.size == 4) prefixes += parts.take(3).joinToString(".")
        }
        // Common Android tethering and home-router subnets.
        prefixes += listOf("192.168.42", "192.168.43", "192.168.0", "192.168.1")
        return prefixes.toList()
    }
}
