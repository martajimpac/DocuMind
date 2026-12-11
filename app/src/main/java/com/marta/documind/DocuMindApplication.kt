package com.marta.documind

import android.app.Application
import com.marta.documind.di.BackendConfig
import com.marta.documind.di.SupabaseConfig
import com.marta.documind.di.initKoin
import org.koin.android.ext.koin.androidContext

class DocuMindApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin(
            config = SupabaseConfig(url = BuildConfig.SUPABASE_URL, publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY),
            backend = BackendConfig(url = BuildConfig.BACKEND_URL),
        ) {
            androidContext(this@DocuMindApplication)
        }
    }
}
