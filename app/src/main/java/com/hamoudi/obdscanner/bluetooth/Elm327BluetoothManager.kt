package com.hamoudi.obdscanner.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    private val cmdMutex = Mutex()
    private var currentHeader: String = ""
    private var canProtocol: Boolean = true
    private val logLines = mutableListOf<String>()

    private fun log(line: String) {
        synchronized(logLines) {
            logLines.add(line)
            while (logLines.size > 14) logLines.removeAt(0)
        }
    }

    fun debugText(): String = synchronized(logLines) { logLines.joinToString("\n") }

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
    private fun openSocket(device: BluetoothDevice): BluetoothSocket {
        var first: BluetoothSocket? = null
        try {
            val s = device.createRfcommSocketToServiceRecord(sppUuid)
            first = s
            s.connect()
            return s
        } catch (e: IOException) {
            try { first?.close() } catch (_: Exception) {}
            val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            val s2 = m.invoke(device, 1) as BluetoothSocket
            s2.connect()
            return s2
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connectToDevice(device: BluetoothDevice): Boolean = withContext(Dispatchers.IO) {
        disconnect()
        try {
            val adapter = getBluetoothAdapter() ?: return@withContext false
            adapter.cancelDiscovery()
            val rfcomm = openSocket(device)
            socket = rfcomm
            input = rfcomm.inputStream
            output = rfcomm.outputStream
            currentHeader = ""
            sendCommand("ATZ", timeoutMs = 4000)
            sendCommand("ATE0")
            sendCommand("ATL0")
            sendCommand("ATH0")
            sendCommand("ATS1")
            true
        } catch (e: Exception) {
            log("connect error: ${e.javaClass.simpleName}")
            disconnect()
            false
        }
    }

    suspend fun initEcuProtocol(atSpCode: String): Boolean = withContext(Dispatchers.IO) {
        if (!isConnected()) return@withContext false
        val spCmd = if (atSpCode.startsWith("ATSP", ignoreCase = true)) atSpCode else "ATSP$atSpCode"
        sendCommand(spCmd)
        val probe = sendCommand("0100", timeoutMs = 12000)
        val ok = Regex("41\\s*00").containsMatchIn(probe.uppercase())
        if (ok) detectProtocol()
        ok
    }

    private suspend fun detectProtocol() {
        val dpn = sendCommand("ATDPN").uppercase().replace(Regex("[^0-9A-F]"), "")
        val digit = dpn.removePrefix("A").firstOrNull()
        canProtocol = digit != null && digit in '6'..'9'
        currentHeader = ""
    }

    private suspend fun selectHeader(headerHex: String) {
        if (!canProtocol) return
        if (currentHeader == headerHex) return
        val r = sendCommand("ATSH$headerHex")
        if (r.uppercase().contains("OK")) currentHeader = headerHex
    }

    suspend fun readVinFromEcu(): String = withContext(Dispatchers.IO) {
        if (!isConnected()) return@withContext ""
        selectHeader("7E0")
        val raw = sendCommand("0902", timeoutMs = 6000)
        val vinBytes = mutableListOf<Int>()
        for (msg in splitMessages(raw)) {
            val idx = msg.indexOf(0x49)
            if (idx >= 0 && msg.size > idx + 3 && msg[idx + 1] == 0x02) {
                vinBytes.addAll(msg.drop(idx + 3))
            }
        }
        val vin = vinBytes
            .filter { (it in 0x30..0x39) || (it in 0x41..0x5A) }
            .map { it.toChar() }
            .joinToString("")
        if (vin.length >= 17) vin.takeLast(17) else vin
    }

    suspend fun scanDtcsForHeader(headerHex: String): List<String> = withContext(Dispatchers.IO) {
        if (!isConnected()) return@withContext emptyList()
        selectHeader(headerHex)
        val raw03 = sendCommand("03", timeoutMs = 6000)
        val raw07 = sendCommand("07", timeoutMs = 6000)
        (parseDtcResponse(raw03, 0x43) + parseDtcResponse(raw07, 0x47)).distinct()
    }

    suspend fun clearDtcsForHeader(headerHex: String): Boolean = withContext(Dispatchers.IO) {
        if (!isConnected()) return@withContext false
        selectHeader(headerHex)
        val resp = sendCommand("04", timeoutMs = 6000)
        resp.contains("44")
    }

    suspend fun readLiveSensorRaw(headerHex: String, pidCommand: String): String =
        withContext(Dispatchers.IO) {
            if (!isConnected()) return@withContext ""
            selectHeader(headerHex)
            sendCommand(pidCommand, timeoutMs = 2500)
        }

    @Suppress("UNUSED_PARAMETER")
    suspend fun sendCommand(cmd: String, waitMs: Long = 0, timeoutMs: Long = 3000): String =
        withContext(Dispatchers.IO) {
            cmdMutex.withLock {
                val out = output ?: return@withLock ""
                val inp = input ?: return@withLock ""
                try {
                    while (inp.available() > 0) inp.read()
                    out.write("$cmd\r".toByteArray(Charsets.US_ASCII))
                    out.flush()
                    val sb = StringBuilder()
                    val buffer = ByteArray(256)
                    val start = System.currentTimeMillis()
                    while (System.currentTimeMillis() - start < timeoutMs) {
                        if (inp.available() > 0) {
                            val read = inp.read(buffer)
                            if (read > 0) {
                                sb.append(String(buffer, 0, read, Charsets.US_ASCII))
                                if (sb.contains('>')) break
                            }
                        } else {
                            delay(30)
                        }
                    }
                    val result = sb.toString().replace(">", "").trim()
                    log("> $cmd\n< " + result.replace("\r", " ").replace("\n", " "))
                    result
                } catch (e: IOException) {
                    log("> $cmd\n< ERROR ${e.javaClass.simpleName}")
                    ""
                }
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
            currentHeader = ""
        }
    }

    private fun splitMessages(raw: String): List<List<Int>> {
        val messages = mutableListOf<MutableList<Int>>()
        for (line in raw.uppercase().split('\r', '\n')) {
            var l = line.trim()
            if (l.isEmpty()) continue
            if (l.any { !((it in '0'..'9') || (it in 'A'..'F') || it == ' ' || it == ':') }) continue
            var continuation = false
            val m = Regex("^([0-9A-F]):\\s*(.*)$").find(l)
            if (m != null) {
                continuation = m.groupValues[1] != "0"
                l = m.groupValues[2]
            } else if (l.length == 3 && !l.contains(' ')) {
                continue
            }
            val bytes = l.split(' ').filter { it.length == 2 }.mapNotNull { it.toIntOrNull(16) }
            if (bytes.isEmpty()) continue
            if (continuation && messages.isNotEmpty()) {
                messages.last().addAll(bytes)
            } else {
                messages.add(bytes.toMutableList())
            }
        }
        return messages
    }

    private fun parseDtcResponse(raw: String, modeByte: Int): List<String> {
        val codes = LinkedHashSet<String>()
        for (msg in splitMessages(raw)) {
            if (msg.isEmpty() || msg[0] != modeByte) continue
            var data = msg.drop(1)
            if (canProtocol && data.isNotEmpty()) data = data.drop(1)
            var i = 0
            while (i + 1 < data.size) {
                val a = data[i]
                val b = data[i + 1]
                i += 2
                if (a == 0 && b == 0) continue
                val prefix = when ((a shr 6) and 0x03) {
                    0 -> 'P'
                    1 -> 'C'
                    2 -> 'B'
                    else -> 'U'
                }
                val d2 = (a shr 4) and 0x03
                val d3 = (a and 0x0F).toString(16).uppercase()
                val d45 = String.format("%02X", b)
                codes.add("$prefix$d2$d3$d45")
            }
        }
        return codes.toList()
    }
}
