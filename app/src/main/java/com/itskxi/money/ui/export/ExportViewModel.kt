package com.itskxi.money.ui.export

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.itskxi.money.MoneyApplication
import com.itskxi.money.data.FxRates
import com.itskxi.money.data.db.MoneyDatabase
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.data.export.exportRows
import com.itskxi.money.data.export.writeCsv
import com.itskxi.money.data.export.writeXlsx
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

enum class ExportFormat(val extension: String, val mimeType: String) {
    Excel("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    Csv("csv", "text/csv"),
}

enum class ExportPeriod { ThisMonth, LastMonth, ThisYear, Everything }

/** Everything the Export sheet shows. */
data class ExportUiState(
    val format: ExportFormat = ExportFormat.Excel,
    val period: ExportPeriod = ExportPeriod.ThisMonth,
    /** Entries in the chosen period; null while counting. */
    val entries: Int? = null,
    /** A file is being written. */
    val busy: Boolean = false,
) {
    val canExport: Boolean get() = !busy && (entries ?: 0) > 0
}

private data class ExportChoice(
    val format: ExportFormat = ExportFormat.Excel,
    val period: ExportPeriod = ExportPeriod.ThisMonth,
    val busy: Boolean = false,
)

/** State and actions behind the Export sheet. */
class ExportViewModel(
    private val database: MoneyDatabase,
    private val fxRates: FxRates,
    private val clock: Clock,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val choice = MutableStateFlow(ExportChoice())

    val state: StateFlow<ExportUiState> = combine(choice, database.transactionDao().observeAllActive()) { c, entries ->
        ExportUiState(c.format, c.period, entries.count { it.isIn(c.period) }, c.busy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExportUiState())

    fun setFormat(format: ExportFormat) = choice.update { it.copy(format = format) }

    fun setPeriod(period: ExportPeriod) = choice.update { it.copy(period = period) }

    /** Suggested name, e.g. "money-2026-12.xlsx". */
    fun fileName(): String {
        val today = LocalDate.now(clock)
        val period = when (choice.value.period) {
            ExportPeriod.ThisMonth -> YearMonth.from(today).toString()
            ExportPeriod.LastMonth -> YearMonth.from(today).minusMonths(1).toString()
            ExportPeriod.ThisYear -> today.year.toString()
            ExportPeriod.Everything -> "all-$today"
        }
        return "money-$period.${choice.value.format.extension}"
    }

    /** Writes the chosen entries to [out] and closes it; [onDone] gets false when that failed. */
    fun export(out: OutputStream, onDone: (ok: Boolean) -> Unit) {
        val chosen = choice.value
        if (chosen.busy) return
        choice.update { it.copy(busy = true) }
        viewModelScope.launch {
            val ok = try {
                withContext(dispatcher) { out.use { write(chosen, it) } }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            } finally {
                choice.update { it.copy(busy = false) }
            }
            onDone(ok)
        }
    }

    private suspend fun write(chosen: ExportChoice, out: OutputStream) {
        val all = database.backupDao()
        val rows = exportRows(
            entries = database.transactionDao().allActive().filter { it.isIn(chosen.period) },
            accounts = all.accounts(),
            categories = all.categories(),
            persons = all.persons(),
            latestRate = fxRates.state.value.rateMicros,
        )
        when (chosen.format) {
            ExportFormat.Excel -> writeXlsx(rows, out)
            ExportFormat.Csv -> writeCsv(rows, out)
        }
    }

    private fun TransactionEntity.isIn(period: ExportPeriod): Boolean {
        val today = LocalDate.now(clock)
        return when (period) {
            ExportPeriod.ThisMonth -> YearMonth.from(occurredAt) == YearMonth.from(today)
            ExportPeriod.LastMonth -> YearMonth.from(occurredAt) == YearMonth.from(today).minusMonths(1)
            ExportPeriod.ThisYear -> occurredAt.year == today.year
            ExportPeriod.Everything -> true
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MoneyApplication
                with(app.container) { ExportViewModel(database, fxRates, clock) }
            }
        }
    }
}
