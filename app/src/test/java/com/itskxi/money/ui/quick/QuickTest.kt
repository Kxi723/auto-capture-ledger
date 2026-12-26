package com.itskxi.money.ui.quick

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.itskxi.money.R
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.domain.budgetProgress
import com.itskxi.money.ui.budgets.BudgetUi
import com.itskxi.money.ui.budgets.MonthBudgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w384dp-h832dp-xxhdpi")
class QuickTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val december = YearMonth.of(2026, 12)

    @Test
    fun intentsCarryTheKindOfEntry() {
        for (type in listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)) {
            assertEquals(type, QuickAdd.typeOf(QuickAdd.intent(context, type)))
        }
        assertNull(QuickAdd.typeOf(Intent(Intent.ACTION_MAIN)))
        assertNull(QuickAdd.typeOf(null))
        // Never one the add sheet cannot make.
        assertEquals(TransactionType.EXPENSE, QuickAdd.typeOf(QuickAdd.intent(context, TransactionType.LEND)))
    }

    private fun widget(limit: Long?, spent: Long, hide: Boolean = false, name: String): View {
        val budget = limit?.let { BudgetUi(null, "", "bills", budgetProgress(it, spent, december, LocalDate.of(2026, 12, 20))) }
        val parent = FrameLayout(context)
        val view = MoneyWidget.views(context, MonthBudgets(december, spent, budget), hide).apply(context, parent)
        val density = context.resources.displayMetrics.density
        val width = View.MeasureSpec.makeMeasureSpec((230 * density).toInt(), View.MeasureSpec.EXACTLY)
        val height = View.MeasureSpec.makeMeasureSpec((64 * density).toInt(), View.MeasureSpec.EXACTLY)
        view.measure(width, height)
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        // Drawn here, because a view outside a window cannot be captured itself.
        val picture = createBitmap(view.measuredWidth, view.measuredHeight)
        view.draw(Canvas(picture))
        picture.captureRoboImage("build/outputs/roborazzi/$name.png")
        return view
    }

    private fun View.text(id: Int) = findViewById<TextView>(id).text.toString()

    @Test
    fun widgetShowsTheMonth() {
        val budget = widget(200_000, 124_050, name = "widget-budget")
        assertEquals("December, RM 759.50 left", budget.text(R.id.widget_label))
        assertEquals("RM 1,240.50", budget.text(R.id.widget_amount))
        assertEquals(620, budget.findViewById<ProgressBar>(R.id.widget_bar).progress)
        assertEquals("December, RM 40.50 over", widget(120_000, 124_050, name = "widget-over").text(R.id.widget_label))
        val plain = widget(null, 124_050, name = "widget-plain")
        assertEquals("Spent in December" to View.GONE, plain.text(R.id.widget_label) to plain.findViewById<View>(R.id.widget_bar).visibility)
        val hidden = widget(200_000, 124_050, hide = true, name = "widget-hidden")
        assertEquals("RM ***" to "December, RM *** left", hidden.text(R.id.widget_amount) to hidden.text(R.id.widget_label))
    }
}
