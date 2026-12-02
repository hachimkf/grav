package com.grav.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var store: ReadingStore
    private var readings by mutableStateOf<List<Reading>>(emptyList())
    private var loading by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var goal by mutableStateOf<Double?>(null)
    private var name by mutableStateOf("")
    private var saving by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = ReadingStore(this)
        val preferences = getSharedPreferences("profile", MODE_PRIVATE)
        goal = preferences.getString("goal", null)?.toDoubleOrNull()
        name = preferences.getString("name", "").orEmpty()
        reload()
        setContent {
            GravApp(readings, loading, saving, error, name, goal,
                onDismissError = { error = null },
                onAdd = { kg, date, source -> mutate { store.add(Reading(timestamp = date, kg = kg, source = source)) } },
                onDelete = { id -> mutate { store.delete(id) } },
                onProfile = { newName, newGoal ->
                    lifecycleScope.launch {
                        val success = withContext(Dispatchers.IO) { preferences.edit().putString("name", newName).putString("goal", newGoal?.toString()).commit() }
                        if (success) { name = newName; goal = newGoal } else error = "Could not save your profile. Try again."
                    }
                },
                onDemo = { mutate { store.addDemo() } },
                onClearDemo = { mutate { store.deleteDemo() } },
                onExport = { json -> export(json) })
        }
    }
    private fun reload() { lifecycleScope.launch {
        try { readings = withContext(Dispatchers.IO) { store.all() } }
        catch (_: Exception) { error = "Could not read your saved weights. Close and reopen GRAV to retry." }
        finally { loading = false }
    } }
    private fun mutate(operation: () -> Unit) {
        if (saving) return
        saving = true
        lifecycleScope.launch {
            try { readings = withContext(Dispatchers.IO) { operation(); store.all() } }
            catch (_: Exception) { error = "Your change could not be saved. Please try again." }
            finally { saving = false }
        }
    }
    private fun export(json: Boolean) {
        val snapshot = readings.toList()
        lifecycleScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val directory = java.io.File(cacheDir, "exports").apply { mkdirs() }
                    java.io.File(directory, if (json) "grav-readings.json" else "grav-readings.csv").apply {
                        val content = if (json) org.json.JSONArray().apply {
                            snapshot.forEach { reading -> put(org.json.JSONObject().apply {
                                put("date", java.time.Instant.ofEpochMilli(reading.timestamp).toString())
                                put("weight_kg", reading.kg); put("source", reading.source)
                            }) }
                        }.toString(2) else "date,weight_kg,source\n" + snapshot.joinToString("\n") {
                            "${java.time.Instant.ofEpochMilli(it.timestamp)},${it.kg},${it.source}"
                        }
                        writeText(content)
                    }
                }
                val uri = androidx.core.content.FileProvider.getUriForFile(this@MainActivity, "$packageName.exports", file)
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = if (json) "application/json" else "text/csv"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = android.content.ClipData.newRawUri("GRAV readings", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, "Export readings"))
            } catch (_: Exception) { error = "Could not export your readings. Please try again." }
        }
    }
    override fun onDestroy() { super.onDestroy(); store.close() }
}
