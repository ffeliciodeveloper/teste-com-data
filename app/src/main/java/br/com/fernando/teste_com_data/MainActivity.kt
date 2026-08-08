package br.com.fernando.teste_com_data

import android.os.Bundle
import android.util.Log
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import br.com.fernando.teste_com_data.databinding.ActivityMainBinding
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModel()
    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        with(binding) {
            buttonNoLibUsage.setOnClickListener {
                viewModel.getNTPNative()
            }

            buttonWithLibUsage.setOnClickListener {
                viewModel.getNTPCommons()
            }

            observeViewModel()
        }
    }

    override fun onDestroy() {
        viewModel.cancel()
        super.onDestroy()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    when (state) {
                        is NtpUiState.Idle -> {
                            binding.tvResult.text = "Estado inicial"
                        }
                        is NtpUiState.Loading -> {
                            binding.tvResult.text = "Carregando..."
                        }
                        is NtpUiState.Success -> {
                            val ntpResult = state.ntpResult
                            Log.d("MainActivity", "NTP Result: $ntpResult")
                            "HOST: ${ntpResult.address}\nTYPE: ${ntpResult.ntpType}\nREAL_DATE: ${ntpResult.date}\nLOCAL_TIME: ${ntpResult.dateLocalTime}\nREFERENCE_ID: ${ntpResult.referenceId}".also { binding.tvResult.text = it }
                        }
                        is NtpUiState.Error -> {
                            binding.tvResult.text = state.message
                        }
                    }
                }
            }
        }
    }
}