package com.dispatcharr.android.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner

/**
 * Minimal scoped ViewModel holder. The app uses manual DI (AppContainer), so
 * we skip Hilt and just fetch ViewModels through the standard
 * ViewModelProvider keyed off the current ViewModelStoreOwner.
 */
@Composable
inline fun <reified VM : ViewModel> rememberViewModel(
    crossinline create: () -> VM,
): VM {
    val owner = checkNotNull(LocalViewModelStoreOwner.current)
    return remember(owner) {
        ViewModelProvider(
            owner,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = create() as T
            },
        ).get(VM::class.java)
    }
}
