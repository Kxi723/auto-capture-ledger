package com.itskxi.money.data.capture

import android.content.SharedPreferences
import androidx.core.content.edit
import com.itskxi.money.domain.PaymentApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** An app the owner chose to be read. */
data class CaptureApp(val packageName: String, val label: String)

/** The apps whose notifications are read: the built-in [PaymentApp]s and those the owner added. All others are ignored unseen. */
class CaptureApps(private val prefs: SharedPreferences) {
    private val mutable = MutableStateFlow(read())

    /** Those the owner added, in the order they were added. */
    val added: StateFlow<List<CaptureApp>> = mutable.asStateFlow()

    fun reads(packageName: String): Boolean = PaymentApp.of(packageName) != null || of(packageName) != null

    /** The added app of that name; null for the built-in ones too. */
    fun of(packageName: String): CaptureApp? = mutable.value.firstOrNull { it.packageName == packageName }

    fun add(app: CaptureApp) {
        if (!reads(app.packageName)) write { it + app }
    }

    fun remove(packageName: String) = write { apps -> apps.filter { it.packageName != packageName } }

    @Synchronized
    private fun write(change: (List<CaptureApp>) -> List<CaptureApp>) {
        val next = change(mutable.value)
        prefs.edit { putString(KEY, JSONArray(next.map { JSONObject().put("package", it.packageName).put("label", it.label) }).toString()) }
        mutable.value = next
    }

    private fun read(): List<CaptureApp> = try {
        val json = JSONArray(prefs.getString(KEY, null) ?: "[]")
        (0 until json.length()).map(json::getJSONObject).map { CaptureApp(it.getString("package"), it.getString("label")) }
    } catch (_: JSONException) {
        emptyList()
    }

    private companion object {
        const val KEY = "payment_apps"
    }
}
