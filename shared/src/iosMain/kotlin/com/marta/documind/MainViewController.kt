package com.marta.documind

import androidx.compose.ui.window.ComposeUIViewController
import com.marta.documind.di.BackendConfig
import com.marta.documind.di.SupabaseConfig
import com.marta.documind.di.initKoin
import platform.UIKit.UIViewController

/**
 * iOS entry point for the shared UI. Call it once from the SwiftUI/UIKit app, after reading the
 * Supabase and backend settings from the app configuration. Not built or run yet: it needs macOS with Xcode.
 */
fun MainViewController(config: SupabaseConfig, backend: BackendConfig): UIViewController {
    initKoin(config, backend)
    return ComposeUIViewController { App() }
}
