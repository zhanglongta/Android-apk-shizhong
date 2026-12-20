package com.example.data

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

data class TimeSyncResult(
    val offsetMs: Long,
    val source: String,
    val syncedAtMillis: Long,
)

/**
 * Pure Kotlin SNTP (UDP 123) time calibration client with HTTP Date header fallback.
 * Zero extra dependencies.
 */
object TimeSyncClient {

    private val NTP_HOSTS = listOf(
        "ntp.aliyun.com" to "阿里云 NTP",
        "pool.ntp.org" to "NTP Pool",
        "time.apple.com" to "Apple NTP",
    )

    private const val OFFSET_1900_TO_1970 = ((365L * 70L) + 17L) * 24L * 60L * 60L
    private const val NTP_PORT = 123
    private const val NTP_PACKET_SIZE = 48
    private const val TIMEOUT_MS = 3500

    suspend fun sync(): Result<TimeSyncResult> = withContext(Dispatchers.IO) {
        // 1. Try SNTP over UDP
        for ((host, label) in NTP_HOSTS) {
            val res = queryNtp(host, label)
            if (res != null) return@withContext Result.success(res)
        }
        // 2. Fallback to HTTPS Date header (works on networks blocking UDP 123)
        val httpHosts = listOf(
            "https://www.baidu.com" to "HTTP 校时",
            "https://www.cloudflare.com" to "HTTP 校时",
        )
        for ((urlStr, label) in httpHosts) {
            val res = queryHttpDate(urlStr, label)
            if (res != null) return@withContext Result.success(res)
        }
        Result.failure(IllegalStateException("无法连接校时服务器"))
    }

    private fun queryNtp(host: String, label: String): TimeSyncResult? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            socket.soTimeout = TIMEOUT_MS
            val address = InetAddress.getByName(host)
            val buffer = ByteArray(NTP_PACKET_SIZE)
            // Mode 3 (Client), Version 3
            buffer[0] = 0x1B

            val requestTime = System.currentTimeMillis()
            val requestTicks = SystemClock.elapsedRealtime()
            writeTimeStamp(buffer, 40, requestTime)

            val request = DatagramPacket(buffer, buffer.size, address, NTP_PORT)
            socket.send(request)

            val response = DatagramPacket(buffer, buffer.size)
            socket.receive(response)
            val responseTicks = SystemClock.elapsedRealtime()
            val responseTime = requestTime + (responseTicks - requestTicks)

            val originateTime = readTimeStamp(buffer, 24)
            val receiveTime = readTimeStamp(buffer, 32)
            val transmitTime = readTimeStamp(buffer, 40)

            val offset = ((receiveTime - originateTime) + (transmitTime - responseTime)) / 2L
            TimeSyncResult(
                offsetMs = offset,
                source = label,
                syncedAtMillis = responseTime,
            )
        } catch (_: Exception) {
            null
        } finally {
            socket?.close()
        }
    }

    private fun queryHttpDate(urlStr: String, label: String): TimeSyncResult? {
        var conn: HttpURLConnection? = null
        return try {
            val start = SystemClock.elapsedRealtime()
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                useCaches = false
            }
            conn.connect()
            val serverDate = conn.date
            if (serverDate <= 0L) return null
            val rtt = SystemClock.elapsedRealtime() - start
            val localNow = System.currentTimeMillis()
            val offset = (serverDate + rtt / 2L) - localNow
            TimeSyncResult(
                offsetMs = offset,
                source = label,
                syncedAtMillis = localNow,
            )
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun read32(buffer: ByteArray, offset: Int): Long {
        val b0 = buffer[offset].toLong() and 0xFF
        val b1 = buffer[offset + 1].toLong() and 0xFF
        val b2 = buffer[offset + 2].toLong() and 0xFF
        val b3 = buffer[offset + 3].toLong() and 0xFF
        return (b0 shl 24) + (b1 shl 16) + (b2 shl 8) + b3
    }

    private fun readTimeStamp(buffer: ByteArray, offset: Int): Long {
        val seconds = read32(buffer, offset)
        val fraction = read32(buffer, offset + 4)
        return ((seconds - OFFSET_1900_TO_1970) * 1000L) + ((fraction * 1000L) / 0x100000000L)
    }

    private fun writeTimeStamp(buffer: ByteArray, offset: Int, timeMs: Long) {
        var seconds = timeMs / 1000L
        val milliseconds = timeMs - seconds * 1000L
        seconds += OFFSET_1900_TO_1970
        var off = offset
        buffer[off++] = (seconds shr 24).toByte()
        buffer[off++] = (seconds shr 16).toByte()
        buffer[off++] = (seconds shr 8).toByte()
        buffer[off++] = seconds.toByte()

        val fraction = (milliseconds * 0x100000000L) / 1000L
        buffer[off++] = (fraction shr 24).toByte()
        buffer[off++] = (fraction shr 16).toByte()
        buffer[off++] = (fraction shr 8).toByte()
        buffer[off] = (Math.random() * 255.0).toInt().toByte()
    }
}
