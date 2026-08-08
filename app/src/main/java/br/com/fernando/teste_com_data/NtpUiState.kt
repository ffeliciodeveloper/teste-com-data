package br.com.fernando.teste_com_data

sealed interface NtpUiState {
    data object Idle : NtpUiState
    data object Loading : NtpUiState
    data class Success(val ntpResult: NTPResult) : NtpUiState
    data class Error(val message: String) : NtpUiState
}