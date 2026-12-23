package com.cobods.gl

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Local, per-site learning store for repeatable browser workflows.
 *
 * This component deliberately records semantic selectors and page URLs, never
 * passwords, cookies, form values, or arbitrary page text. Playback is exposed
 * as a sequence for a browser automation adapter to execute and verify.
 */
class BrowserLearningPlugin(context: Context) {
    data class Step(
        val kind: String,
        val url: String,
        val selector: String = "",
        val label: String = "",
        val createdAt: Long = System.currentTimeMillis()
    )

    data class Workflow(
        val id: String,
        val name: String,
        val origin: String,
        val steps: List<Step>,
        val updatedAt: Long
    )

    private val prefs = context.applicationContext
        .getSharedPreferences("gl_browser_learning", Context.MODE_PRIVATE)

    @Synchronized
    fun startLearning(name: String, startUrl: String): String {
        val id = UUID.randomUUID().toString()
        val origin = originOf(startUrl)
        if (origin.isBlank()) return ""
        val active = JSONObject()
            .put("id", id)
            .put("name", name.trim().ifBlank { "机场流程" })
            .put("origin", origin)
            .put("steps", JSONArray())
            .put("startedAt", System.currentTimeMillis())
        prefs.edit().putString(KEY_ACTIVE, active.toString()).apply()
        return id
    }

    /** Records only navigation and selector metadata; sensitive values are excluded. */
    @Synchronized
    fun record(kind: String, url: String, selector: String = "", label: String = ""): Boolean {
        val raw = prefs.getString(KEY_ACTIVE, null) ?: return false
        val active = try { JSONObject(raw) } catch (_: Exception) { return false }
        val origin = active.optString("origin")
        if (origin.isBlank() || originOf(url) != origin) return false
        val safeKind = kind.trim().lowercase()
        if (safeKind !in ALLOWED_KINDS) return false
        val step = JSONObject()
            .put("kind", safeKind)
            .put("url", url.take(2048))
            .put("selector", selector.take(512))
            .put("label", label.take(120))
            .put("createdAt", System.currentTimeMillis())
        active.optJSONArray("steps")?.put(step)
        prefs.edit().putString(KEY_ACTIVE, active.toString()).apply()
        return true
    }

    @Synchronized
    fun stopLearning(): Workflow? {
        val raw = prefs.getString(KEY_ACTIVE, null) ?: return null
        val active = try { JSONObject(raw) } catch (_: Exception) { return null }
        prefs.edit().remove(KEY_ACTIVE).apply()
        val steps = parseSteps(active.optJSONArray("steps") ?: JSONArray())
        if (steps.isEmpty()) return null
        val workflow = Workflow(
            active.optString("id"),
            active.optString("name"),
            active.optString("origin"),
            steps,
            System.currentTimeMillis()
        )
        val all = readWorkflows().filterNot { it.id == workflow.id || it.origin == workflow.origin }
            .toMutableList()
        all.add(workflow)
        writeWorkflows(all.takeLast(MAX_WORKFLOWS))
        return workflow
    }

    @Synchronized
    fun cancelLearning() {
        prefs.edit().remove(KEY_ACTIVE).apply()
    }

    @Synchronized
    fun workflows(): List<Workflow> = readWorkflows()

    @Synchronized
    fun workflowFor(url: String): Workflow? {
        val origin = originOf(url)
        if (origin.isBlank()) return null
        return readWorkflows().lastOrNull { it.origin == origin }
    }

    @Synchronized
    fun deleteWorkflow(id: String) {
        writeWorkflows(readWorkflows().filterNot { it.id == id })
    }

    private fun readWorkflows(): List<Workflow> {
        val array = try { JSONArray(prefs.getString(KEY_WORKFLOWS, "[]")) }
            catch (_: Exception) { JSONArray() }
        val result = mutableListOf<Workflow>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val steps = parseSteps(item.optJSONArray("steps") ?: JSONArray())
            if (item.optString("id").isNotBlank() && steps.isNotEmpty()) {
                result.add(Workflow(item.optString("id"), item.optString("name"),
                    item.optString("origin"), steps, item.optLong("updatedAt")))
            }
        }
        return result
    }

    private fun writeWorkflows(items: List<Workflow>) {
        val array = JSONArray()
        items.forEach { workflow ->
            val steps = JSONArray()
            workflow.steps.forEach { step ->
                steps.put(JSONObject().put("kind", step.kind).put("url", step.url)
                    .put("selector", step.selector).put("label", step.label)
                    .put("createdAt", step.createdAt))
            }
            array.put(JSONObject().put("id", workflow.id).put("name", workflow.name)
                .put("origin", workflow.origin).put("steps", steps)
                .put("updatedAt", workflow.updatedAt))
        }
        prefs.edit().putString(KEY_WORKFLOWS, array.toString()).apply()
    }

    private fun parseSteps(array: JSONArray): List<Step> {
        val result = mutableListOf<Step>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val kind = item.optString("kind")
            val url = item.optString("url")
            if (kind in ALLOWED_KINDS && url.startsWith("https://") || kind in ALLOWED_KINDS && url.startsWith("http://")) {
                result.add(Step(kind, url, item.optString("selector"),
                    item.optString("label"), item.optLong("createdAt")))
            }
        }
        return result
    }

    private fun originOf(url: String): String {
        return try {
            val parsed = java.net.URI(url)
            val scheme = parsed.scheme?.lowercase() ?: return ""
            val host = parsed.host?.lowercase() ?: return ""
            if (scheme != "http" && scheme != "https") "" else "$scheme://$host"
        } catch (_: Exception) { "" }
    }

    companion object {
        private const val KEY_ACTIVE = "active_workflow"
        private const val KEY_WORKFLOWS = "workflows"
        private const val MAX_WORKFLOWS = 100
        private val ALLOWED_KINDS = setOf("navigate", "click", "wait", "extract")
    }
}
