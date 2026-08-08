package br.com.fernando.teste_com_data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.cancellation.CancellationException

data class NTPResult(
    val ntpType: String,
    val address: String,
    val date: String,
    /** Diferença servidor − device (ms). Positivo = device atrasado. */
    val offset: Long,
    /** Hora do servidor corrigida (returnTime + offset). */
    val time: Long,
    /** Relógio local não corrigido no instante da resposta. */
    val localTime: Long,
    /** Data do relógio local não corrigido no instante da resposta. */
    val dateLocalTime: String,
    /** Round-trip delay (ms). Quanto menor, mais confiável a amostra. */
    val delay: Long,
    /** Âncora monotônica: imune a alteração manual do relógio. */
    val elapsedRealtimeAnchor: Long,
    val stratum: Int,
    val version: Int,
    val modeName: String,
    val mode: Int,
    val precision: Int,
    val type: String,
    val referenceId: String,
)

abstract class NTPContract {
    abstract suspend fun getNTPTime(): Result<NTPResult>

    protected suspend fun firstSuccessful(query: suspend (String) -> NTPResult): Result<NTPResult> {
        var lastFailure: Throwable = IOException("Nenhum host consultado")

        for (host in DEFAULT_HOSTS) {
            currentCoroutineContext().ensureActive()

            try {
                return Result.success(query(host))
            } catch (cancellationException: CancellationException) {
                throw cancellationException
            } catch (e: Throwable) {
                lastFailure = e
            }
        }
        return Result.failure(lastFailure)
    }

    companion object {
        val FORMATTER = SimpleDateFormat(
            "dd/MM/yyyy HH:mm:ss.SSS",
            Locale("pt", "BR")
        ).apply {
            timeZone = TimeZone.getTimeZone("America/Sao_Paulo")
        }

        const val LI_ALARM = 3
        const val TIMEOUT = 10L
        const val MAX_DELAY_MS: Long = 1_500
        val DEFAULT_HOSTS = listOf(
            "br.pool.ntp.org",
            "pool.ntp.org",
            "a.ntp.br",
            "b.ntp.br",
            "c.ntp.br",
        )
    }
}