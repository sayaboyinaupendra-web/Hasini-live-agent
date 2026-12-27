package com.example.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class NoteExpenseType(val code: String, val label: String) {
    EXPENSE("expense", "Expense"),
    NOTE("note", "Note");

    companion object {
        fun fromCode(raw: String?): NoteExpenseType =
            if (raw.equals("expense", ignoreCase = true)) EXPENSE else NOTE
    }
}

data class NoteExpenseItem(
    val id: String = UUID.randomUUID().toString(),
    val type: NoteExpenseType,
    val amount: Double = 0.0,
    val category: String = "General",
    val description: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Local-only smart Notes & Expense logger backed by private SharedPreferences JSON.
 * Keeps zero schema-migration overhead and supports instant offline totals + CSV export.
 */
class SmartNotesExpensesStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val _items = MutableStateFlow(loadAll())
    val items: StateFlow<List<NoteExpenseItem>> = _items.asStateFlow()

    fun getAll(): List<NoteExpenseItem> = _items.value

    fun addExpense(amount: Double, category: String, description: String): NoteExpenseItem? {
        if (amount <= 0.0) return null
        val cleanDesc = description.trim().ifBlank { category.ifBlank { "Expense" } }
        val cleanCat = category.trim().ifBlank { inferCategory(cleanDesc) }
        val entry = NoteExpenseItem(
            type = NoteExpenseType.EXPENSE,
            amount = amount,
            category = cleanCat,
            description = cleanDesc,
            timestampMs = System.currentTimeMillis()
        )
        persist(listOf(entry) + _items.value)
        return entry
    }

    fun addNote(description: String, category: String = "Note"): NoteExpenseItem? {
        val cleanDesc = description.trim()
        if (cleanDesc.isBlank()) return null
        val entry = NoteExpenseItem(
            type = NoteExpenseType.NOTE,
            amount = 0.0,
            category = category.trim().ifBlank { "Note" },
            description = cleanDesc,
            timestampMs = System.currentTimeMillis()
        )
        persist(listOf(entry) + _items.value)
        return entry
    }

    fun remove(id: String) {
        persist(_items.value.filterNot { it.id == id })
    }

    fun clearAll() {
        persist(emptyList())
    }

    fun replaceAll(newItems: List<NoteExpenseItem>) {
        persist(newItems)
    }

    fun todayExpensesTotal(): Double {
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return _items.value
            .filter { it.type == NoteExpenseType.EXPENSE && it.timestampMs >= start }
            .sumOf { it.amount }
    }

    fun yesterdayExpensesTotal(): Double {
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yesterdayStart = Calendar.getInstance().apply {
            timeInMillis = todayStart
            add(Calendar.DAY_OF_YEAR, -1)
        }.timeInMillis
        return _items.value
            .filter {
                it.type == NoteExpenseType.EXPENSE &&
                    it.timestampMs in yesterdayStart until todayStart
            }
            .sumOf { it.amount }
    }

    fun todayNotes(limit: Int = 5): List<NoteExpenseItem> {
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return _items.value
            .filter { it.type == NoteExpenseType.NOTE && it.timestampMs >= start }
            .take(limit)
    }

    fun monthExpensesTotal(): Double {
        val start = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return _items.value
            .filter { it.type == NoteExpenseType.EXPENSE && it.timestampMs >= start }
            .sumOf { it.amount }
    }

    fun recentNotes(limit: Int = 5): List<NoteExpenseItem> =
        _items.value.filter { it.type == NoteExpenseType.NOTE }.take(limit)

    fun buildCsvContent(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("Timestamp,Type,Category,Amount,Description")
        for (item in _items.value) {
            val timeStr = fmt.format(Date(item.timestampMs))
            val amountStr = if (item.type == NoteExpenseType.EXPENSE) {
                String.format(Locale.US, "%.2f", item.amount)
            } else {
                ""
            }
            sb.append(csvCell(timeStr)).append(',')
                .append(csvCell(item.type.label)).append(',')
                .append(csvCell(item.category)).append(',')
                .append(csvCell(amountStr)).append(',')
                .append(csvCell(item.description))
                .appendLine()
        }
        return sb.toString()
    }

    fun buildExportCsvIntent(context: Context): Intent {
        val csv = buildCsvContent()
        return try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val file = File(dir, "voiceagent_notes_expenses_$stamp.csv")
            file.writeText(csv, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "VoiceAgent Notes & Expenses")
                putExtra(Intent.EXTRA_TEXT, csv)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "VoiceAgent Notes & Expenses (CSV)")
                putExtra(Intent.EXTRA_TEXT, csv)
            }
        }
    }

    private fun csvCell(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun loadAll(): List<NoteExpenseItem> {
        val raw = prefs.getString(KEY_ITEMS_JSON, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val desc = obj.optString("description", "").trim()
                    if (desc.isBlank()) continue
                    add(
                        NoteExpenseItem(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            type = NoteExpenseType.fromCode(obj.optString("type")),
                            amount = obj.optDouble("amount", 0.0),
                            category = obj.optString("category", "General"),
                            description = desc,
                            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<NoteExpenseItem>) {
        val trimmed = list.take(MAX_ITEMS)
        _items.value = trimmed
        ioScope.launch {
            val arr = JSONArray()
            for (item in trimmed) {
                arr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("type", item.type.code)
                        .put("amount", item.amount)
                        .put("category", item.category)
                        .put("description", item.description)
                        .put("timestampMs", item.timestampMs)
                )
            }
            prefs.edit().putString(KEY_ITEMS_JSON, arr.toString()).commit()
        }
    }

    companion object {
        private const val PREFS_NAME = "voiceagent_notes_expenses"
        private const val KEY_ITEMS_JSON = "items_json"
        private const val MAX_ITEMS = 300

        @Volatile
        private var instance: SmartNotesExpensesStore? = null

        fun getInstance(context: Context): SmartNotesExpensesStore {
            return instance ?: synchronized(this) {
                instance ?: SmartNotesExpensesStore(context.applicationContext).also { instance = it }
            }
        }

        fun inferCategory(raw: String): String {
            val lower = raw.lowercase(Locale.ROOT)
            return when {
                containsAny(lower, "petrol", "diesel", "fuel", "gas", "cab", "auto", "uber", "ola", "bus", "train", "ticket", "travel", "పెట్రోల్", "ఆటో") -> "Transport"
                containsAny(lower, "food", "lunch", "dinner", "breakfast", "tea", "coffee", "tiffin", "milk", "snack", "biryani", "grocery", "groceries", "vegetables", "fruit", "భోజనం", "టీ", "కూరగాయలు", "పాలు") -> "Food"
                containsAny(lower, "bill", "electricity", "current", "power", "water", "recharge", "wifi", "internet", "rent", "emi", "కరెంట్", "బిల్లు", "రీఛార్జ్", "అద్దె") -> "Bills"
                containsAny(lower, "medicine", "tablet", "doctor", "hospital", "pharmacy", "medical", "మందులు", "డాక్టర్") -> "Health"
                containsAny(lower, "shop", "shirt", "clothes", "amazon", "flipkart", "order", "gift", "షాపింగ్") -> "Shopping"
                else -> "General"
            }
        }

        private fun containsAny(text: String, vararg tokens: String): Boolean =
            tokens.any { text.contains(it) }
    }
}
