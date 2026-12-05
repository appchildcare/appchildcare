package com.yas.cunaco.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.yas.cunaco.R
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
class CounterViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: BabyPreferencesRepository
) : ViewModel() {

    private companion object {
        const val TAG = "CounterViewModel"
        const val PREFS = "counter_prefs"
        const val KEY_START_TIME = "nap_start_time_ms" // new key, separate from lactation
    }

    private val auth = FirebaseAuth.getInstance()
    private val sharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Start timestamp in epoch millis; null = not running. Persisted across app/process death.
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

    private val _selectedBaby = MutableStateFlow<String?>(null)
    val selectedBaby: StateFlow<String?> = _selectedBaby.asStateFlow()

    init {
        observeSelectedBabyFromDataStore()
        // Re-post the notification if the app was killed while the timer was running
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

    private fun showNotification(startTimeMs: Long) {
        CounterNotification.show(
            context = context,
            startTimeMs = startTimeMs,
            notificationId = CounterNotification.ID_NAP,
            title = context.getString(R.string.nap_counter_running) // use your own string
        )
    }

    fun startCounter() {
        if (_startTimeMs.value != null) return // already running

        val now = System.currentTimeMillis()
        sharedPreferences.edit().putLong(KEY_START_TIME, now).apply()
        _lastDurationSeconds.value = 0
        _startTimeMs.value = now

        showNotification(now)
    }

    // Same signature as before, so the screen doesn't need changes
    fun stopCounter(babyId: String?) {
        val start = _startTimeMs.value ?: return

        // Duration comes from timestamps, not from whatever the UI was last showing
        val seconds = ((System.currentTimeMillis() - start) / 1000).toInt().coerceAtLeast(0)

        _lastDurationSeconds.value = seconds
        _startTimeMs.value = null
        sharedPreferences.edit().remove(KEY_START_TIME).apply()

        CounterNotification.cancel(context, CounterNotification.ID_NAP)
        saveCounterTime(seconds)
    }

    private fun saveCounterTime(counterSeconds: Int) {
        val userId = auth.currentUser?.uid ?: return
        val babyId = selectedBaby.value

        if (babyId == null) {
            Log.e(TAG, "BabyId is null, cannot save nap data")
            return
        }

        val napData = hashMapOf(
            "time" to formatTime(counterSeconds),
            "seconds" to counterSeconds,
            "timestamp" to Timestamp.now()
        )

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(userId)
            .collection("babies")
            .document(babyId)
            .collection("nap_counter_time")
            .add(napData)
            .addOnSuccessListener { Log.d(TAG, "Nap counter saved successfully") }
            .addOnFailureListener { e -> Log.e(TAG, "Error saving nap counter", e) }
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
