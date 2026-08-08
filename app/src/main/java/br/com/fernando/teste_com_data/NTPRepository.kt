package br.com.fernando.teste_com_data

import android.os.Build
import androidx.annotation.RequiresApi

class NTPRepository(
    val ntpContractNative: NTPContract,
    val ntpContractCommons: NTPContract,
) {
    @RequiresApi(Build.VERSION_CODES.O)
    suspend fun getCurrentTimeNoLib(): Result<NTPResult> = ntpContractNative.getNTPTime()

    @RequiresApi(Build.VERSION_CODES.O)
    suspend fun getCurrentTimeWithLib(): Result<NTPResult> = ntpContractCommons.getNTPTime()
}