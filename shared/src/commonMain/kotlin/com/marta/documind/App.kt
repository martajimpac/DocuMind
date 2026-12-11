package com.marta.documind

import androidx.compose.runtime.Composable
import com.marta.documind.navigation.AppNavigation
import com.marta.documind.ui.theme.ChatbotTheme

/**
 * Root of the shared UI. Platforms call it after [com.marta.documind.di.initKoin].
 *
 * @param incomingLink the last link that opened the app, such as a password reset link.
 */
@Composable
fun App(incomingLink: String? = null) {
    ChatbotTheme {
        AppNavigation(incomingLink)
    }
}
