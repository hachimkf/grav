package com.grav.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var store: ReadingStore
    private var readings by mutableStateOf<List<Reading>>(emptyList())
    private var loading by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var profile by mutableStateOf(UserProfile())
    private var saving by mutableStateOf(false)
    private var openScaleRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = ReadingStore(this)
        val preferences = getSharedPreferences("profile", MODE_PRIVATE)
        profile = UserProfile(
            name = preferences.getString("name", "").orEmpty(),
            goalKg = preferences.getString("goal", null)?.toDoubleOrNull(),
            heightCm = preferences.getString("height_cm", null)?.toDoubleOrNull(),
            birthYear = preferences.getString("birth_year", null)?.toIntOrNull(),
            sex = BiologicalSex.fromKey(preferences.getString("sex", null)),
        )
        reload()
        WeighInReminder.schedule(this)
        handleIntent(intent)
        setContent {
            GravApp(
                readings = readings,
                loading = loading,
                saving = saving,
                error = error,
                profile = profile,
                openScaleRequest = openScaleRequest,
                onDismissError = { error = null },
                onAdd = { kg, date, source, impedance, onInserted ->
                    mutate(
                        operation = { store.add(Reading(timestamp = date, kg = kg, source = source, impedance = impedance)) },
                        onResult = { id -> onInserted?.invoke(id) }
                    )
                },
                onAttachImpedance = { id, impedance ->
                    mutate(operation = { store.updateImpedance(id, impedance) })
                },
                onDelete = { id -> mutate(operation = { store.delete(id) }) },
                onProfile = { updated ->
                    lifecycleScope.launch {
                        val success = withContext(Dispatchers.IO) {
                            preferences.edit()
                                .putString("name", updated.name)
                                .putString("goal", updated.goalKg?.toString())
                                .putString("height_cm", updated.heightCm?.toString())
                                .putString("birth_year", updated.birthYear?.toString())
                                .putString("sex", updated.sex?.key)
                                .commit()
                        }
                        if (success) profile = updated
                        else error = "Could not save your profile. Try again."
                    }
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(WeighInReminder.EXTRA_OPEN_SCALE, false) == true) {
            intent.removeExtra(WeighInReminder.EXTRA_OPEN_SCALE)
            openScaleRequest++
        }
    }

    private fun reload() {
        lifecycleScope.launch {
            try {
                readings = withContext(Dispatchers.IO) { store.all() }
            } catch (_: Exception) {
                error = "Could not read your saved weights. Close and reopen GRAV to retry."
            } finally {
                loading = false
            }
        }
    }

    private fun <T> mutate(operation: () -> T, onResult: ((T) -> Unit)? = null) {
        if (saving) return
        saving = true
        lifecycleScope.launch {
            try {
                val (res, all) = withContext(Dispatchers.IO) {
                    val r = operation()
                    r to store.all()
                }
                readings = all
                onResult?.invoke(res)
            } catch (_: Exception) {
                error = "Your change could not be saved. Please try again."
            } finally {
                saving = false
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        store.close()
    }
}
