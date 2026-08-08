package br.com.fernando.teste_com_data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers.IO
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

val appModule = module {
    single<CoroutineDispatcher> { IO }
    single<NTPContract>(named("commons")) { NTPCommonsImpl(get()) }
    single<NTPContract>(named("native")) { NTPNativeImpl(get()) }
    single<NTPRepository> {
        NTPRepository(
            get(named("native")),
            get(named("commons")),
        )
    }
    viewModel<MainViewModel> { MainViewModel(get()) }
}