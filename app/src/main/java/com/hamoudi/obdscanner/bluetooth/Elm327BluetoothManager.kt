package com.hamoudi.obdscanner.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

class Elm327BluetoothManager(private val context: Context) {

    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    fun getBluetoothAdapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<BluetoothDevice> {
        val adapter = getBluetoothAdapter() ?: return emptyList()
                return try {
            if (adapter.isEnabled) adapter.bondedDevices?.toList() ?: emptyList() else emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connectToDevice(device: BluetoothDevice): Boolean = withContext(Dispatchers.IO) {
        disconnect()
        try {
            val adapter = getBluetoothAdapter() ?: return@withContext false
            adapter.cancelDiscovery()
            val rfcomm = device.createRfcommSocketToServiceRecord(sppUuid)
            rfcomm.connect()
            socket = rfcomm
            input = rfcomm.inputStream
            output = rfcomm.outputStream
            sendCommand("ATZ", waitMs = 700)
            sendCommand("ATE0", waitMs = 250)
            sendCommand("ATL0", waitMs = 250)
            true
        } catch (_: Exception) {
            disconnect()
            false
        }
    }

    suspend fun initEcuProtocol(atSpCode: String): Boolean = withContext(Dispatchers.IO) {
        if (!isConnected()) return@withContext false
        val spCmd = if (atSpCode.startsWith("ATSP", ignoreCase = true)) atSpCode else "ATSP$atSpCode"
        val resp = sendCommand(spCmd, waitMs = 350)
        val probe = sendCommand("0100", waitMs = 500)
        resp.isNotBlank() && !probe.contains("UNABLE TO CONNECT", ignoreCase = true)
    }

    suspend fun readVinFromEcu(): String = withContext(Dispatchers.IO) {
        if (!isConnected()) return@withContext ""
        sendCommand("0902", waitMs = 600)
    }

    suspend fun scanDtcsForHeader(headerHex: String): List<String> = withContext(Dispatchers.IO) {
        if (!isConnected()) return@withContext emptyList()
        sendCommand("ATSH$headerHex", waitMs = 250)
        val raw03 = sendCommand("03", waitMs = 550)
        val raw07 = sendCommand("07", waitMs = 550)
        parseDtcCodes("$raw03\n$raw07")
    }

    suspend fun clearDtcsForHeader(headerHex: String): Boolean = withContext(Dispatchers.IO) {
        if (!isConnected()) return@withContext false
        sendCommand("ATSH$headerHex", waitMs = 250)
        val resp = sendCommand("04", waitMs = 650)
        resp.contains("44", ignoreCase = true) || resp.contains("OK", ignoreCase = true)
    }

    suspend fun sendCommand(cmd: String, waitMs: Long = 350): String = withContext(Dispatchers.IO) {
        val out = output ?: return@withContext ""
        val inp = input ?: return@withContext ""
        try {
            out.write("$cmd\r".toByteArray(Charsets.US_ASCII))
            out.flush()
            delay(waitMs)
            val sb = StringBuilder()
            val buffer = ByteArray(256)
            val start = System.currentTimeMillis()
            while (System.currentTimeMillis() - start < 1500) {
                if (inp.available() > 0) {
                    val read = inp.read(buffer)
                    if (read > 0) {
                        val chunk = String(buffer, 0, read, Charsets.US_ASCII)
                        sb.append(chunk)
                        if (chunk.contains(">")) break
                    }
                } else {
                    delay(40)
                }
            }
            sb.toString().replace(">", "").trim()
        } catch (_: IOException) {
            ""
        }
    }

    fun isConnected(): Boolean = socket?.isConnected == true

    fun disconnect() {
        try {
            input?.close()
            output?.close()
            socket?.close()
        } catch (_: Exception) {
        } finally {
            input = null
            output = null
            socket = null
        }
    }

    private fun parseDtcCodes(raw: String): List<String> {
        val tokens = raw.uppercase()
            .replace(Regex("[^0-9A-F]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length == 2 }

        val codes = LinkedHashSet<String>()
        var i = 0
        while (i < tokens.size - 1) {
            val b1 = tokens[i]
            if (b1 == "43" || b1 == "47") {
                i += 1
                continue
            }
            val firstByte = b1.toIntOrNull(16)
            val secondByte = tokens[i + 1].toIntOrNull(16)
            if (firstByte != null && secondByte != null && (firstByte != 0 || secondByte != 0)) {
                val prefixChar = when ((firstByte ushr 6) and 0x03) {
                    0 -> 'P'
                    1 -> 'C'
                    2 -> 'B'
                    else -> 'U'
                }
                val d2 = ((firstByte ushr 4) and 0x03).toString(16).uppercase()
                val d3 = (firstByte and 0x0F).toString(16).uppercase()
                val d45 = String.format("%02X", secondByte)
                codes.add("$prefixChar$d2$d3$d45")
                i += 2
            } else {
                i += 1
            }
        }
        return codes.toList()
    }

suspend fun readLiveSensorRaw(headerHex: String, pidCommand: String): String =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (!isConnected()) return@withContext ""
        sendCommand("ATSH$headerHex", waitMs = 200)
        sendCommand(pidCommand, waitMs = 400)
    }
}
