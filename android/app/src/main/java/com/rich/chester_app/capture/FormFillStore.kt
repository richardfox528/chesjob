package com.rich.chester_app.capture

import android.content.Context
import androidx.core.content.edit
import com.rich.chester_app.backend.FieldCipher
import com.rich.chester_app.backend.LocalBackendRuntime
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal data class FormFillLogEntry(
    val timestamp: String,
    val packageName: String,
    val formType: FormType,
    val filled: List<Pair<String, String>>,
    val pending: List<String>,
    val cancelled: Boolean,
)

internal class FormFillStore(
    context: Context,
    private val cipherProvider: (() -> FieldCipher)? = null,
) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )
    private val logFile = File(appContext.filesDir, LOG_FILE)
    private val cipher: FieldCipher by lazy {
        cipherProvider?.invoke() ?: LocalBackendRuntime.get(appContext).engine.cipher
    }

    fun usedToday(): Int {
        val today = todayKey()
        if (preferences.getString(KEY_DATE, "") != today) return 0
        return preferences.getInt(KEY_COUNT, 0)
    }

    fun canStartToday(): Boolean = usedToday() < MAX_FORMS_PER_DAY

    fun recordFormUsed() {
        val today = todayKey()
        val previous = if (preferences.getString(KEY_DATE, "") == today) {
            preferences.getInt(KEY_COUNT, 0)
        } else {
            0
        }
        preferences.edit {
            putString(KEY_DATE, today)
            putInt(KEY_COUNT, previous + 1)
        }
    }

    fun clearAll() {
        preferences.edit { clear() }
        try {
            logFile.delete()
            File(appContext.filesDir, "$LOG_FILE.tmp").delete()
        } catch (_: Exception) {
            // Best-effort cleanup; app data may already be gone.
        }
    }

    fun appendLog(entry: FormFillLogEntry) {
        try {
            val array = readLog()
            val filledArray = JSONArray()
            entry.filled.forEach { [label, value] ->
                filledArray.put(
                    JSONObject().put("label", label.take(120)).put("value", value.take(500)),
                )
            }
            val pendingArray = JSONArray()
            entry.pending.forEach { pendingArray.put(it.take(120)) }
            array.put(
                JSONObject()
                    .put("timestamp", entry.timestamp)
                    .put("package", entry.packageName)
                    .put("form_type", entry.formType.name)
                    .put("cancelled", entry.cancelled)
                    .put("filled", filledArray)
                    .put("pending", pendingArray),
            )
            val trimmed = if (array.length() > MAX_LOG_ENTRIES) {
                JSONArray().also { destination ->
                    val start = array.length() - MAX_LOG_ENTRIES
                    for (index in start until array.length()) {
                        destination.put(array.get(index))
                    }
                }
            } else {
                array
            }
            val temporary = File(appContext.filesDir, "$LOG_FILE.tmp")
            temporary.writeText(cipher.encrypt(trimmed.toString()), Charsets.UTF_8)
            if (!temporary.renameTo(logFile)) {
                temporary.copyTo(logFile, overwrite = true)
                temporary.delete()
            }
        } catch (_: Exception) {
            // Logging must never interrupt form filling.
        }
    }

    private fun readLog(): JSONArray {
        if (!logFile.isFile) return JSONArray()
        return try {
            val raw = logFile.readText(Charsets.UTF_8)
            val json = if (cipher.isEncrypted(raw)) cipher.decrypt(raw) else raw
            JSONArray(json)
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun todayKey(): String = LocalDate.now().format(DATE_FORMAT)

    companion object {
        const val MAX_FORMS_PER_DAY = 15
        private const val PREFERENCES_NAME = "form_fill_state"
        private const val KEY_DATE = "fill_date"
        private const val KEY_COUNT = "fill_count"
        private const val LOG_FILE = "form_fill_log.json"
        private const val MAX_LOG_ENTRIES = 100
        private val DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    }
}
