package com.marta.documind.di

import com.marta.documind.data.remote.createHttpEngine
import com.marta.documind.data.repository.BackendDocumentProcessingRepository
import com.marta.documind.data.repository.SupabaseAuthRepository
import com.marta.documind.data.repository.SupabaseNotebookRepository
import com.marta.documind.domain.repository.AuthRepository
import com.marta.documind.domain.repository.DocumentProcessingRepository
import com.marta.documind.domain.repository.NotebookRepository
import com.marta.documind.domain.validation.CredentialsValidator
import com.marta.documind.domain.validation.PdfValidator
import com.marta.documind.navigation.SessionViewModel
import com.marta.documind.ui.screens.forgotpassword.ForgotPasswordViewModel
import com.marta.documind.ui.screens.detail.NotebookDetailViewModel
import com.marta.documind.ui.screens.login.LoginViewModel
import com.marta.documind.ui.screens.notebooks.NotebooksViewModel
import com.marta.documind.ui.screens.register.RegisterViewModel
import com.marta.documind.ui.screens.resetpassword.ResetPasswordViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

// Upload limits (PLAN "Ajuste tras la validación"): 20 MB at about 1 Mbps takes ~160 s.
// SOCKET_TIMEOUT is the longest a single read or write may stall.
private val SOCKET_TIMEOUT = 60.seconds
private val UPLOAD_TIMEOUT = 5.minutes

// Backend calls (pdf-processing PLAN): a Render Free cold start takes 30–60 s.
private val BACKEND_REQUEST_TIMEOUT = 90.seconds

/** Supabase project settings. Each platform passes its own; only the public publishable key, never the service role key. */
data class SupabaseConfig(val url: String, val publishableKey: String)

/** Public URL of the DocuMind FastAPI backend. It holds no secret. */
data class BackendConfig(val url: String)

/** Starts Koin with the shared modules. Platforms add their own setup (for example the Android context) in [platform]. */
fun initKoin(config: SupabaseConfig, backend: BackendConfig, platform: KoinAppDeclaration = {}) {
    startKoin {
        platform()
        modules(appModule(config, backend))
    }
}

fun appModule(config: SupabaseConfig, backend: BackendConfig): Module = module {
    single<SupabaseClient> {
        createSupabaseClient(
            supabaseUrl = config.url,
            supabaseKey = config.publishableKey,
        ) {
            // The default engine stops a read or write that stalls for 10 s, which breaks PDF uploads on
            // slow mobile networks. Other calls keep supabase-kt's 10 s total request timeout.
            httpEngine = createHttpEngine(SOCKET_TIMEOUT)
            install(Auth) { flowType = FlowType.PKCE }
            install(Postgrest)
            install(Storage) { transferTimeout = UPLOAD_TIMEOUT }
        }
    }
    single<AuthRepository> { SupabaseAuthRepository(get<SupabaseClient>().auth) }
    factoryOf(::CredentialsValidator)
    factoryOf(::PdfValidator)
    single<NotebookRepository> {
        val client = get<SupabaseClient>()
        SupabaseNotebookRepository(client.postgrest, client.storage, client.auth, get())
    }
    single<DocumentProcessingRepository> {
        val http = HttpClient(createHttpEngine(SOCKET_TIMEOUT)) {
            install(HttpTimeout) { requestTimeoutMillis = BACKEND_REQUEST_TIMEOUT.inWholeMilliseconds }
        }
        BackendDocumentProcessingRepository(http, backend.url, get<SupabaseClient>().auth)
    }

    viewModelOf(::SessionViewModel)
    viewModelOf(::LoginViewModel)
    viewModelOf(::RegisterViewModel)
    viewModelOf(::ForgotPasswordViewModel)
    viewModelOf(::ResetPasswordViewModel)
    viewModelOf(::NotebooksViewModel)
    viewModelOf(::NotebookDetailViewModel)
}
