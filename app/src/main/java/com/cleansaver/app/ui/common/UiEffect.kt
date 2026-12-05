package com.cleansaver.app.ui.common

/**
 * One-shot UI side effects emitted via SharedFlow from ViewModels so transient
 * events (such as snackbars) never leak into persistent UiState or replay on rotation.
 */
sealed interface UiEffect {
    data class ShowSnackbar(val message: String) : UiEffect
}
