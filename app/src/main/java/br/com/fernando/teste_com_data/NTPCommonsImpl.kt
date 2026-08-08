package br.com.fernando.teste_com_data

import android.os.Build
import android.os.SystemClock.elapsedRealtime
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import org.apache.commons.net.ntp.NTPUDPClient
import org.apache.commons.net.ntp.TimeInfo
import java.io.IOException
import java.net.InetAddress
import java.time.Duration
import java.time.Instant
import java.util.Date

class NTPCommonsImpl(val dispatcher: CoroutineDispatcher): NTPContract() {
    @RequiresApi(Build.VERSION_CODES.O)
    override suspend fun getNTPTime(): Result<NTPResult> = firstSuccessful { host -> consultCommons(host) }

    @RequiresApi(Build.VERSION_CODES.O)
    private suspend fun consultCommons(host: String): NTPResult = runInterruptible(dispatcher) {
        val client = NTPUDPClient().apply { setDefaultTimeout(Duration.ofSeconds(TIMEOUT)) }

        try {
            client.open()
            val info = client.getTime(InetAddress.getByName(host))
            // Âncora imediatamente após o retorno — o mais cedo que a lib permite.
            val anchor = elapsedRealtime()

            info.computeDetails()
            validateCommons(info, host)

            val offset = info.offset ?: throw IOException("$host: offset não calculável")
            val delay = info.delay ?: throw IOException("$host: delay não calculável")

            if (delay > MAX_DELAY_MS) {
                throw IOException("$host: RTT ${delay}ms acima do limite de ${MAX_DELAY_MS}ms")
            }

            val msg = info.message
            val time = info.returnTime + offset

            NTPResult(
                ntpType = "commons-net",
                address = host,
                date = FORMATTER.format(Date(time)),
                offset = offset,
                time = time,
                localTime = info.returnTime,
                dateLocalTime = FORMATTER.format(Date(info.returnTime)),
                delay = delay,
                elapsedRealtimeAnchor = anchor,
                stratum = msg.stratum,
                version = msg.version,
                modeName = msg.modeName,
                mode = msg.mode,
                precision = msg.precision,
                type = msg.type,
                referenceId = msg.referenceIdString.orEmpty()
            )
        } finally {
            client.close()
        }
    }

    private fun validateCommons(info: TimeInfo, host: String) {
        val msg = info.message

        if (msg.leapIndicator == LI_ALARM) {
            throw IOException("$host: servidor sinalizou relógio não sincronizado (LI=3)")
        }
        when (msg.stratum) {
            0 -> throw IOException("$host: Kiss-o'-Death — parar de consultar este servidor")
            in 16..255 -> throw IOException("$host: stratum ${msg.stratum} (não sincronizado)")
        }
    }
}