package br.com.fernando.teste_com_data

import android.os.Build
import android.os.SystemClock.elapsedRealtime
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.Date
import kotlin.random.Random

class NTPNativeImpl(val dispatcher: CoroutineDispatcher): NTPContract() {
    @RequiresApi(Build.VERSION_CODES.O)
    override suspend fun getNTPTime(): Result<NTPResult> = firstSuccessful { host -> consultNative(host) }

    @RequiresApi(Build.VERSION_CODES.O)
    private suspend fun consultNative(host: String): NTPResult = withContext(dispatcher) {
        val address = InetAddress.getByName(host)
        val socket = DatagramSocket()

        // DatagramSocket.receive() NÃO responde a Thread.interrupt() — só fechar o
        // socket desbloqueia. Por isso aqui não se usa runInterruptible.
        val cancelHandle = coroutineContext.job.invokeOnCompletion { socket.closeQuietly() }

        try {
            socket.soTimeout = TIMEOUT.toInt() * 1000

            val buffer = ByteArray(PACKET_SIZE)
            buffer[0] = ((LI_NO_WARNING shl 6) or (NTP_VERSION shl 3) or MODE_CLIENT).toByte()

            val requestTicks = elapsedRealtime()
            val requestTime = System.currentTimeMillis()                    // T1
            writeTimeStamp(buffer, INDEX_TRANSMIT, requestTime)

            socket.send(DatagramPacket(buffer, buffer.size, address, NTP_PORT))
            socket.receive(DatagramPacket(buffer, buffer.size))

            // Âncora capturada no instante EXATO da chegada, antes de parsear.
            val responseTicks = elapsedRealtime()
            val returnTime = requestTime + (responseTicks - requestTicks)   // T4

            val leap = (buffer[0].toInt() shr 6) and 0x3
            val version = (buffer[0].toInt() shr 3) and 0x7
            val mode = buffer[0].toInt() and 0x7
            val stratum = buffer[1].toInt() and 0xFF
            val precision = buffer[3].toInt()   // signo preservado de propósito

            val originateTime = readTimeStamp(buffer, INDEX_ORIGINATE)      // eco de T1
            val receiveTime = readTimeStamp(buffer, INDEX_RECEIVE)          // T2
            val transmitTime = readTimeStamp(buffer, INDEX_TRANSMIT)        // T3

            validateNative(host, leap, mode, stratum, transmitTime, originateTime, requestTime)

            val delay = (responseTicks - requestTicks) - (transmitTime - receiveTime)
            val offset = ((receiveTime - originateTime) + (transmitTime - returnTime)) / 2

            if (delay > MAX_DELAY_MS) {
                throw IOException("$host: RTT ${delay}ms acima do limite de ${MAX_DELAY_MS}ms")
            }

            val time = returnTime + offset

            NTPResult(
                ntpType = "native",
                address = host,
                date = FORMATTER.format(Date(time)),
                offset = offset,
                time = time,
                localTime = returnTime,
                dateLocalTime = FORMATTER.format(Date(returnTime)),
                delay = delay,
                elapsedRealtimeAnchor = responseTicks,
                stratum = stratum,
                version = version,
                modeName = MODE_NAMES.getOrElse(mode) { "Unknown" },
                mode = mode,
                precision = precision,
                type = PACKET_TYPE,
                referenceId = readReferenceId(buffer, stratum)
            )
        } finally {
            cancelHandle.dispose()
            socket.closeQuietly()
        }
    }

    private fun validateNative(
        host: String,
        leap: Int,
        mode: Int,
        stratum: Int,
        transmitTime: Long,
        originateTime: Long,
        requestTime: Long,
    ) {
        if (leap == LI_ALARM) {
            throw IOException("$host: servidor sinalizou relógio não sincronizado (LI=3)")
        }
        if (mode != MODE_SERVER && mode != MODE_BROADCAST) {
            throw IOException("$host: mode $mode inesperado em resposta")
        }
        when (stratum) {
            0 -> throw IOException("$host: Kiss-o'-Death — parar de consultar este servidor")
            in 16..255 -> throw IOException("$host: stratum $stratum (não sincronizado)")
        }
        if (transmitTime == 0L) {
            throw IOException("$host: transmit timestamp zerado")
        }
        // Nonce barato: SNTP não é autenticado, o eco de T1 filtra resposta forjada.
        if (originateTime != requestTime) {
            throw IOException("$host: originate ($originateTime) != request ($requestTime)")
        }
    }

    private fun read32(buffer: ByteArray, offset: Int): Long {
        val b0 = buffer[offset].toLong() and 0xFF
        val b1 = buffer[offset + 1].toLong() and 0xFF
        val b2 = buffer[offset + 2].toLong() and 0xFF
        val b3 = buffer[offset + 3].toLong() and 0xFF
        return (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
    }

    private fun readTimeStamp(buffer: ByteArray, offset: Int): Long {
        val seconds = read32(buffer, offset)
        val fraction = read32(buffer, offset + 4)
        if (seconds == 0L && fraction == 0L) return 0L
        return ((seconds - OFFSET_1900_TO_1970) * 1000L) + ((fraction * 1000L) / 0x100000000L)
    }

    private fun writeTimeStamp(buffer: ByteArray, offset: Int, time: Long) {
        var idx = offset
        var seconds = time / 1000L
        val milliseconds = time - seconds * 1000L
        seconds += OFFSET_1900_TO_1970

        buffer[idx++] = (seconds shr 24).toByte()
        buffer[idx++] = (seconds shr 16).toByte()
        buffer[idx++] = (seconds shr 8).toByte()
        buffer[idx++] = seconds.toByte()

        val fraction = milliseconds * 0x100000000L / 1000L
        buffer[idx++] = (fraction shr 24).toByte()
        buffer[idx++] = (fraction shr 16).toByte()
        buffer[idx++] = (fraction shr 8).toByte()
        // Byte final aleatório (RFC 4330 §3), abaixo da resolução de ms.
        buffer[idx] = Random.nextInt(256).toByte()
    }

    private fun readReferenceId(buffer: ByteArray, stratum: Int): String {
        val raw = buffer.copyOfRange(INDEX_REFERENCE_ID, INDEX_REFERENCE_ID + 4)
        return if (stratum <= 1) {
            // Relógio de referência: "GPS", "PPS", "DCF", "GOES"...
            String(raw, Charsets.US_ASCII).trim { it <= ' ' }
        } else {
            // RFC 5905: IPv4 do upstream, ou prefixo do MD5 se o upstream for IPv6.
            raw.joinToString(".") { (it.toInt() and 0xFF).toString() }
        }
    }

    private fun DatagramSocket.closeQuietly() {
        runCatching { close() }
    }

    companion object {
        private const val NTP_PORT = 123
        private const val PACKET_SIZE = 48

        private const val LI_NO_WARNING = 0
        private const val NTP_VERSION = 3
        private const val MODE_CLIENT = 3
        private const val MODE_SERVER = 4
        private const val MODE_BROADCAST = 5

        private const val INDEX_REFERENCE_ID = 12
        private const val INDEX_ORIGINATE = 24
        private const val INDEX_RECEIVE = 32
        private const val INDEX_TRANSMIT = 40

        private const val OFFSET_1900_TO_1970 = 2_208_988_800L

        private const val PACKET_TYPE = "NTP"

        private val MODE_NAMES = arrayOf(
            "Reserved", "Symmetric Active", "Symmetric Passive", "Client",
            "Server", "Broadcast", "Control", "Private"
        )
    }
}