package com.itskxi.money.data.capture

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** An app the owner chose to be read. */
data class CaptureApp(val packageName: String, val label: String)

/**
 * The apps whose notifications are read, all of them chosen by the owner. All others are ignored unseen.
 *
 * Until version 1.5.0 two apps were read without asking, see [OldCapture]. Phones that had the app by then keep them; on a new
 * one the list starts empty.
 *
 * @param isUpdate whether this phone had an older version.
 */
class CaptureApps(private val prefs: SharedPreferences, isUpdate: Boolean = true) {
    private val mutable: MutableStateFlow<List<CaptureApp>>

    init {
        if (!prefs.contains(CHOSEN)) {
            // Settings from before, also those that came over from an old phone.
            val had = isUpdate || prefs.all.isNotEmpty()
            val first = if (had) OldCapture.apps else emptyList()
            prefs.edit { putString(CHOSEN, toJson(first + read(ADDED).filter { added -> OldCapture.apps.none { it.packageName == added.packageName } })) }
        }
        mutable = MutableStateFlow(read(CHOSEN))
    }

    /** In the order they were added. */
    val chosen: StateFlow<List<CaptureApp>> = mutable.asStateFlow()

    fun reads(packageName: String): Boolean = of(packageName) != null

    fun of(packageName: String): CaptureApp? = mutable.value.firstOrNull { it.packageName == packageName }

    fun add(app: CaptureApp) {
        if (!reads(app.packageName)) write { it + app }
    }

    fun remove(packageName: String) = write { apps -> apps.filter { it.packageName != packageName } }

    /** Takes over the apps of a backup. */
    fun replace(apps: List<CaptureApp>) = write { apps }

    @Synchronized
    private fun write(change: (List<CaptureApp>) -> List<CaptureApp>) {
        val next = change(mutable.value)
        prefs.edit { putString(CHOSEN, toJson(next)) }
        mutable.value = next
    }

    private fun read(key: String): List<CaptureApp> = try {
        fromJson(prefs.getString(key, null) ?: "[]")
    } catch (_: JSONException) {
        emptyList()
    }

    companion object {
        fun toJson(apps: List<CaptureApp>): String = JSONArray(apps.map { JSONObject().put("package", it.packageName).put("label", it.label) }).toString()

        /** @throws JSONException when it is no list of apps. */
        fun fromJson(text: String): List<CaptureApp> {
            val json = JSONArray(text)
            return (0 until json.length()).map(json::getJSONObject).map { CaptureApp(it.getString("package"), it.getString("label")) }
        }

        private const val CHOSEN = "chosen_apps"

        /** What versions 1.2.0 to 1.4.2 wrote: only the apps beside those two. */
        private const val ADDED = "payment_apps"
    }
}
