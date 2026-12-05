package com.yas.cunaco.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.yas.cunaco.R
import com.yas.cunaco.model.CounterType
import com.yas.cunaco.repository.BabyPreferencesRepository
import com.ys.cunaco.services.CounterNotification
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LactationViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: BabyPreferencesRepository
) : ViewModel() {

    private companion object {
        const val TAG = "LactationViewModel"
        const val PREFS = "counter_prefs"
        // New keys, so they don't collide with the old "counter" / "counter_running"
        const val KEY_START_TIME = "lactation_start_time_ms"
        const val KEY_LACTATION_TYPE = "selected_lactation_type"
    }

    private fun showNotification(startTimeMs: Long) {
        CounterNotification.show(
            context = context,
            startTimeMs = startTimeMs,
            notificationId = CounterNotification.ID_LACTATION,
            title = context.getString(R.string.lactation_counter_running)
        )
    }

    private val auth = FirebaseAuth.getInstance()
    private val sharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Start timestamp in epoch millis; null = not running. Persisted, so it survives
    // the app being closed or the process being killed.
    private val _startTimeMs = MutableStateFlow<Long?>(
        sharedPreferences.getLong(KEY_START_TIME, 0L).takeIf { it > 0L }
    )

    // Duration of the last finished session (shown while stopped)
    private val _lastDurationSeconds = MutableStateFlow(0)

    val isRunning: StateFlow<Boolean> = _startTimeMs
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, _startTimeMs.value != null)

    // The ticker only runs while the UI is collecting (screen visible)
    val counter: StateFlow<Int> = _startTimeMs
        .flatMapLatest { start ->
            if (start == null) {
                _lastDurationSeconds
            } else {
                flow {
                    while (true) {
                        val elapsedMs = (System.currentTimeMillis() - start).coerceAtLeast(0L)
                        emit((elapsedMs / 1000).toInt())
                        delay(1000L - (elapsedMs % 1000L)) // stay aligned to the second
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _selectedLactationType = MutableStateFlow(
        sharedPreferences.getString(KEY_LACTATION_TYPE, "Leche materna") ?: "Leche materna"
    )
    val selectedLactationType: StateFlow<String> = _selectedLactationType

    private val _selectedBaby = MutableStateFlow<String?>(null)
    val selectedBaby: StateFlow<String?> = _selectedBaby.asStateFlow()

    init {
        observeSelectedBabyFromDataStore()
        // The notification survives if the app was killed while running; make sure it matches
        _startTimeMs.value?.let { showNotification(it) }
    }

    private fun observeSelectedBabyFromDataStore() {
        viewModelScope.launch {
            preferencesRepository.selectedBabyIdFlow.collect { savedBabyId ->
                if (savedBabyId != null) {
                    _selectedBaby.value = savedBabyId.toString()
                } else {
                    Log.d(TAG, "Saved baby ID not found in list")
                }
            }
        }
    }

    fun setLactationType(type: String) {
        _selectedLactationType.value = type
        sharedPreferences.edit().putString(KEY_LACTATION_TYPE, type).apply()
    }

    // Same signature as before, so the screen doesn't need changes
    fun startCounter(type: CounterType) {
        if (_startTimeMs.value != null) return // already running

        val now = System.currentTimeMillis()
        sharedPreferences.edit().putLong(KEY_START_TIME, now).apply()
        _lastDurationSeconds.value = 0
        _startTimeMs.value = now

        showNotification(now)
    }

    fun stopCounter(babyId: String?) {
        val start = _startTimeMs.value ?: return

        // Duration comes from timestamps, not from whatever the UI was last showing
        val seconds = ((System.currentTimeMillis() - start) / 1000).toInt().coerceAtLeast(0)

        _lastDurationSeconds.value = seconds
        _startTimeMs.value = null
        sharedPreferences.edit().remove(KEY_START_TIME).apply()

        CounterNotification.cancel(context, CounterNotification.ID_LACTATION)
        saveCounterTime(seconds, babyId)
    }

    private fun saveCounterTime(counterSeconds: Int, babyId: String?) {
        val formattedTime = formatTime(counterSeconds)
        val timestamp = Timestamp.now()

        val lactationType = when (_selectedLactationType.value) {
            "Leche de fórmula" -> "formula"
            else -> "materna"
        }

        val userId = auth.currentUser?.uid ?: return
        val db = FirebaseFirestore.getInstance()

        if (babyId != null) {
            val selectedBaby = selectedBaby.value

            val lactationData = hashMapOf(
                "time" to formattedTime,
                "seconds" to counterSeconds,
                "timestamp" to timestamp,
                "lactancy_type" to lactationType
            )

            db.collection("users")
                .document(userId)
                .collection("babies")
                .document(selectedBaby.toString())
                .collection("lactation_counter_time")
                .add(lactationData)
                .addOnSuccessListener {
                    Log.d(TAG, "Lactation counter saved successfully with type: $lactationType")
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Error saving lactation counter", e)
                }
        } else {
            Log.e(TAG, "BabyId is null, cannot save lactation data")
        }
    }

    private fun formatTime(seconds: Int): String {
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val remainingSeconds = seconds % 60

        return when {
            hours > 0 -> String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, remainingSeconds)
            minutes > 0 -> String.format(Locale.US, "%02d:%02d", minutes, remainingSeconds)
            else -> String.format(Locale.US, "00:%02d", seconds)
        }
    }
}
