package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Local, restart-safe journal for autonomous tasks. It records intent and step outcomes,
 * but deliberately never resumes an interrupted task automatically: the user must review
 * the last checkpoint and approve any side effect again.
 */
class AgentTaskJournal private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun start(goal: String, languageCode: String): String {
        markAbandonedRunningTasksInterrupted()
        val id = UUID.randomUUID().toString()
        val task = JSONObject()
            .put("id", id)
            .put("goal", goal.take(1200))
            .put("language", languageCode)
            .put("status", "running")
            .put("createdAt", System.currentTimeMillis())
            .put("updatedAt", System.currentTimeMillis())
            .put("steps", JSONArray())
        val all = readTasks()
        all.put(0, task)
        writeTasks(trim(all))
        return id
    }

    @Synchronized
    fun record(taskId: String, step: Int, action: String, detail: String, status: String) {
        updateTask(taskId) { task ->
            val steps = task.optJSONArray("steps") ?: JSONArray()
            steps.put(
                JSONObject()
                    .put("step", step)
                    .put("action", action.take(100))
                    .put("detail", detail.take(500))
                    .put("status", status.take(40))
                    .put("timestamp", System.currentTimeMillis())
            )
            task.put("steps", steps)
        }
    }

    @Synchronized
    fun finish(taskId: String, status: String, summary: String) {
        updateTask(taskId) { task ->
            task.put("status", status)
            task.put("summary", summary.take(1200))
            task.put("updatedAt", System.currentTimeMillis())
        }
    }

    /** Returns saved tasks for a local history/recovery screen. */
    @Synchronized
    fun allTasks(): List<JSONObject> {
        val tasks = readTasks()
        return (0 until tasks.length()).mapNotNull { index ->
            tasks.optJSONObject(index)?.let { JSONObject(it.toString()) }
        }
    }

    @Synchronized
    fun clearAll() {
        prefs.edit().remove(KEY_TASKS).apply()
    }

    /** Returns the latest saved task, including interrupted tasks that need user review. */
    @Synchronized
    fun latestTask(): JSONObject? {
        val tasks = readTasks()
        return if (tasks.length() == 0) null else JSONObject(tasks.optJSONObject(0)?.toString() ?: return null)
    }

    @Synchronized
    fun markAbandonedRunningTasksInterrupted() {
        val tasks = readTasks()
        for (i in 0 until tasks.length()) {
            val task = tasks.optJSONObject(i) ?: continue
            if (task.optString("status") == "running") {
                task.put("status", "interrupted")
                task.put("summary", "App restarted during execution; review before continuing")
                task.put("updatedAt", System.currentTimeMillis())
            }
        }
        writeTasks(tasks)
    }

    private fun updateTask(id: String, change: (JSONObject) -> Unit) {
        val tasks = readTasks()
        for (i in 0 until tasks.length()) {
            val task = tasks.optJSONObject(i) ?: continue
            if (task.optString("id") == id) {
                change(task)
                task.put("updatedAt", System.currentTimeMillis())
                break
            }
        }
        writeTasks(tasks)
    }

    private fun readTasks(): JSONArray = runCatching {
        JSONArray(prefs.getString(KEY_TASKS, "[]"))
    }.getOrDefault(JSONArray())

    private fun trim(source: JSONArray): JSONArray = JSONArray().apply {
        for (i in 0 until minOf(source.length(), MAX_TASKS)) {
            source.optJSONObject(i)?.let { put(it) }
        }
    }

    private fun writeTasks(tasks: JSONArray) {
        prefs.edit().putString(KEY_TASKS, tasks.toString()).apply()
    }

    companion object {
        private const val PREFS = "hasini_agent_task_journal"
        private const val KEY_TASKS = "tasks_json"
        private const val MAX_TASKS = 30

        @Volatile private var instance: AgentTaskJournal? = null

        fun getInstance(context: Context): AgentTaskJournal = instance ?: synchronized(this) {
            instance ?: AgentTaskJournal(context.applicationContext).also { instance = it }
        }
    }
}
