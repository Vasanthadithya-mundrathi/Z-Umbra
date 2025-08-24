package com.umbra.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.ConcurrentHashMap

class LocalProxy(private val port: Int = 1080) {
    private var serverSocket: ServerSocket? = null
    private val running = AtomicBoolean(false)
    private var job: Job? = null
    
    // Track active client connections
    private val activeConnections = ConcurrentHashMap<String, Socket>()
    private val _connectedClients = MutableStateFlow(0)
    val connectedClients: StateFlow<Int> = _connectedClients
    
    // Statistics
    private var totalConnections = 0

    fun start() {
        if (running.getAndSet(true)) return
        job = CoroutineScope(Dispatchers.IO).launch {
            try {
                serverSocket = ServerSocket(port)
                while (isActive && running.get()) {
                    val client = serverSocket!!.accept()
                    totalConnections++
                    launch { handleClient(client) }
                }
            } catch (_: Throwable) {
            } finally {
                try { serverSocket?.close() } catch (_: Throwable) {}
            }
        }
    }

    suspend fun stop() {
        running.set(false)
        try { serverSocket?.close() } catch (_: Throwable) {}
        
        // Close all active connections
        activeConnections.values.forEach { client ->
            try { client.close() } catch (_: Throwable) {}
        }
        activeConnections.clear()
        _connectedClients.value = 0
        
        job?.cancelAndJoin()
    }
    
    fun getStats(): ProxyStats {
        return ProxyStats(
            activeConnections = _connectedClients.value,
            totalConnections = totalConnections,
            isRunning = running.get()
        )
    }

    private fun handleClient(client: Socket) {
        val clientId = "${client.inetAddress.hostAddress}:${client.port}"
        
        try {
            // Register client connection
            activeConnections[clientId] = client
            _connectedClients.value = activeConnections.size
            
            val input = client.getInputStream()
            val output = client.getOutputStream()

            // SOCKS5 handshake
            if (!negotiateSocks5(input, output)) return

            // Parse CONNECT request
            val target = parseConnect(input, output) ?: return

            val remote = Socket()
            remote.connect(InetSocketAddress(target.first, target.second), 8000)

            // Reply success
            output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            output.flush()

            pipe(client, remote)
        } catch (_: Throwable) {
        } finally {
            // Unregister client connection
            activeConnections.remove(clientId)
            _connectedClients.value = activeConnections.size
            
            try { client.close() } catch (_: Throwable) {}
        }
    }

    private fun negotiateSocks5(input: InputStream, output: OutputStream): Boolean {
        val ver = input.read()
        if (ver != 0x05) return false
        val nMethods = input.read()
        val methods = ByteArray(nMethods)
        var read = 0
        while (read < nMethods) {
            val n = input.read(methods, read, nMethods - read)
            if (n <= 0) return false
            read += n
        }
        // Reply: no auth
        output.write(byteArrayOf(0x05, 0x00))
        output.flush()
        return true
    }

    private fun parseConnect(input: InputStream, output: OutputStream): Pair<String, Int>? {
        val header = ByteArray(4)
        var read = input.read(header)
        if (read != 4) return null
        // VER=5, CMD=1 (CONNECT), RSV=0, ATYP
        if (header[1].toInt() != 0x01) {
            output.write(byteArrayOf(0x05, 0x07)) // Command not supported
            output.flush()
            return null
        }
        val atyp = header[3].toInt()
        val host = when (atyp) {
            0x01 -> { // IPv4
                val addr = ByteArray(4)
                input.readFully(addr)
                "${addr[0].toInt() and 0xff}.${addr[1].toInt() and 0xff}.${addr[2].toInt() and 0xff}.${addr[3].toInt() and 0xff}"
            }
            0x03 -> { // Domain
                val len = input.read()
                val dom = ByteArray(len)
                input.readFully(dom)
                String(dom)
            }
            0x04 -> {
                val addr = ByteArray(16)
                input.readFully(addr)
                // minimal ipv6 to string
                val sb = StringBuilder()
                for (i in 0 until 16 step 2) {
                    val part = ((addr[i].toInt() and 0xff) shl 8) or (addr[i+1].toInt() and 0xff)
                    sb.append(part.toString(16))
                    if (i < 14) sb.append(":")
                }
                sb.toString()
            }
            else -> return null
        }
        val portBytes = ByteArray(2)
        input.readFully(portBytes)
        val port = ((portBytes[0].toInt() and 0xff) shl 8) or (portBytes[1].toInt() and 0xff)
        return host to port
    }

    private fun pipe(a: Socket, b: Socket) {
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch { streamCopy(a.getInputStream(), b.getOutputStream()) }
        scope.launch { streamCopy(b.getInputStream(), a.getOutputStream()) }
    }

    private fun streamCopy(input: InputStream, output: OutputStream) {
        val buf = ByteArray(16 * 1024)
        try {
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
                output.flush()
            }
        } catch (_: Throwable) {
        } finally {
            try { output.flush() } catch (_: Throwable) {}
            try { output.close() } catch (_: Throwable) {}
            try { input.close() } catch (_: Throwable) {}
        }
    }

    private fun InputStream.readFully(dst: ByteArray) {
        var off = 0
        while (off < dst.size) {
            val n = this.read(dst, off, dst.size - off)
            if (n <= 0) throw java.io.EOFException()
            off += n
        }
    }
}

data class ProxyStats(
    val activeConnections: Int,
    val totalConnections: Int,
    val isRunning: Boolean
)

