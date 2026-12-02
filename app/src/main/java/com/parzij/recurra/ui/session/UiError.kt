package com.parzij.recurra.ui.session

import com.parzij.recurra.domain.model.RepositoryError
import com.parzij.recurra.domain.model.RepositoryException
import kotlinx.coroutines.CancellationException

sealed interface UiError {
    data class Repository(val reason: RepositoryError) : UiError
    data object FinancialOverflow : UiError
    data object Unexpected : UiError
}

internal fun Throwable.toUiError(): UiError = when (this) {
    is CancellationException -> throw this
    is RepositoryException -> UiError.Repository(reason)
    is ArithmeticException -> UiError.FinancialOverflow
    else -> UiError.Unexpected
}
