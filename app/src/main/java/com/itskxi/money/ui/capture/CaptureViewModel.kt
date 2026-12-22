package com.itskxi.money.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.capture.CaptureEntity
import com.itskxi.money.data.capture.CaptureRepository
import com.itskxi.money.domain.PaymentApp
import com.itskxi.money.domain.maskDigits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** One captured notification. */
data class CaptureUi(
    val id: String,
    val app: PaymentApp,
    val title: String,
    val text: String,
    val postedAt: LocalDateTime,
) {
    /** App, title and text with every digit turned into 9; the owner edits out names before sharing. */
    val sample: String
        get() = maskDigits(listOf("[${app.label}]", title, text).filter { it.isNotEmpty() }.joinToString("\n"))
}

/** Everything the Payment notifications screen shows. */
data class CaptureUiState(
    /** True until the first data arrives; show nothing (not the empty state) meanwhile. */
    val loading: Boolean = true,
    /** The owner allowed notification access in the phone's settings. */
    val allowed: Boolean = false,
    /** Newest first. */
    val captures: List<CaptureUi> = emptyList(),
)

/** State and actions behind the Payment notifications screen, opened from the Me tab. */
class CaptureViewModel(private val captures: CaptureRepository) : ViewModel() {

    private val allowed = MutableStateFlow(false)

    init {
        viewModelScope.launch { captures.deleteOld() }
    }

    val state: StateFlow<CaptureUiState> = combine(captures.observe(), allowed) { rows, allowed ->
        CaptureUiState(loading = false, allowed = allowed, captures = rows.mapNotNull { it.toUi() })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CaptureUiState())

    /** The route checks the permission each time the screen comes to the front. */
    fun setAllowed(allowed: Boolean) {
        this.allowed.value = allowed
    }

    fun delete(id: String) {
        viewModelScope.launch { captures.delete(id) }
    }

    fun clear() {
        viewModelScope.launch { captures.clear() }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                CaptureViewModel(app.container.captureRepository)
            }
        }
    }
}

private fun CaptureEntity.toUi(): CaptureUi? =
    PaymentApp.of(packageName)?.let { CaptureUi(id, it, title, text, postedAt) }
