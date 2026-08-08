package br.com.fernando.teste_com_data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class MainViewModel(val ntpRepository: NTPRepository): ViewModel() {
    private val _state = MutableStateFlow<NtpUiState>(NtpUiState.Idle)
    val state: StateFlow<NtpUiState> = _state

    private var job: Job? = null

    fun getNTPCommons() {
        if (job?.isActive == true) return // clique repetido não empilha requisição

        job = viewModelScope.launch {
            _state.value = NtpUiState.Loading
            ntpRepository.getCurrentTimeWithLib()
                .onSuccess { ntpResult ->
                    _state.value = NtpUiState.Success(ntpResult)
                }
                .onFailure { error ->
                    _state.value = NtpUiState.Error(error.message ?: "Falha na consulta NTP")
                }
        }.also { j ->
            j.invokeOnCompletion { cause ->
                if (cause is CancellationException && _state.value is NtpUiState.Loading) {
                    _state.value = NtpUiState.Idle
                }
            }
        }
    }

    fun getNTPNative() {
        if (job?.isActive == true) return // clique repetido não empilha requisição

        job = viewModelScope.launch {
            _state.value = NtpUiState.Loading
            ntpRepository.getCurrentTimeNoLib()
                .onSuccess { ntpResult ->
                    _state.value = NtpUiState.Success(ntpResult)
                }
                .onFailure { error ->
                    _state.value = NtpUiState.Error(error.message ?: "Falha na consulta NTP")
                }
        }.also { j ->
            j.invokeOnCompletion { cause ->
                if (cause is CancellationException && _state.value is NtpUiState.Loading) {
                    _state.value = NtpUiState.Idle
                }
            }
        }
    }

    fun cancel() {
        if (job?.isActive == true) {
            job?.cancel()
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (job?.isActive == true) {
            job?.cancel()
        }
    }
}