package com.yas.cunaco.viewmodel

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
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
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class ContractionEntry(
    val start: LocalDateTime,
    val end: LocalDateTime,
    val durationSeconds: Long
)

data class ContractionInterval(
    val windowStart: LocalDateTime,
    val windowEnd: LocalDateTime,
    val frequency: Int,
    val contractions: List<ContractionEntry>
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ContractionCounterViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: BabyPreferencesRepository
) : ViewModel() {

    private companion object {
        const val TAG = "ContractionCounterViewModel"
        const val PREFS = "counter_prefs"
        const val KEY_START_TIME = "contraction_start_time_ms" // new key, separate from the others
    }

    private val auth = FirebaseAuth.getInstance()
    private val sharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Start of the current contraction in epoch millis; null = not running.
    // Persisted, so it survives the app being closed or the process being killed.
    private val _startTimeMs = MutableStateFlow<Long?>(
        sharedPreferences.getLong(KEY_START_TIME, 0L).takeIf { it > 0L }
    )

    // Duration of the last finished contraction (shown while stopped)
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

    // Tracks all contraction entries in memory for the session
    private val _contractionEntries = MutableStateFlow<List<ContractionEntry>>(emptyList())

    private val _isLoadingReport = MutableStateFlow(false)
    val isLoadingReport: StateFlow<Boolean> = _isLoadingReport.asStateFlow()

    private val _firestoreIntervals = MutableStateFlow<List<ContractionInterval>>(emptyList())
    val firestoreIntervals: StateFlow<List<ContractionInterval>> = _firestoreIntervals.asStateFlow()

    // Grouped intervals (1 hour windows) exposed to the UI
    @RequiresApi(Build.VERSION_CODES.O)
    val contractionIntervals: StateFlow<List<ContractionInterval>> =
        _contractionEntries.map { groupIntoIntervals(it) }
            .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        observeSelectedBabyFromDataStore()
        // Re-post the notification if the app was killed while a contraction was running
        _startTimeMs.value?.let { showNotification(it) }
    }

    private fun observeSelectedBabyFromDataStore() {
        viewModelScope.launch {
            preferencesRepository.selectedBabyIdFlow.collect { savedBabyId ->
                _selectedBaby.value = savedBabyId?.toString()
            }
        }
    }

    private fun showNotification(startTimeMs: Long) {
        CounterNotification.show(
            context = context,
            startTimeMs = startTimeMs,
            notificationId = CounterNotification.ID_CONTRACTION,
            title = context.getString(R.string.contraction_counter_running) // add this string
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

    @RequiresApi(Build.VERSION_CODES.O)
    fun stopCounter() {
        val startMs = _startTimeMs.value ?: return
        val endMs = System.currentTimeMillis()

        // Duration comes from timestamps, not from whatever the UI was last showing
        val durationSeconds = ((endMs - startMs) / 1000).coerceAtLeast(0L)

        val zone = ZoneId.systemDefault()
        val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(startMs), zone)
        val end = LocalDateTime.ofInstant(Instant.ofEpochMilli(endMs), zone)

        _lastDurationSeconds.value = durationSeconds.toInt()
        _startTimeMs.value = null
        sharedPreferences.edit().remove(KEY_START_TIME).apply()
        CounterNotification.cancel(context, CounterNotification.ID_CONTRACTION)

        _contractionEntries.value = _contractionEntries.value +
                ContractionEntry(start, end, durationSeconds)
        saveCounterTime(durationSeconds, start, end)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun groupIntoIntervals(entries: List<ContractionEntry>): List<ContractionInterval> {
        if (entries.isEmpty()) return emptyList()

        val intervals = mutableListOf<ContractionInterval>()
        val sorted = entries.sortedBy { it.start }

        var windowStart = sorted.first().start
        var windowEnd = windowStart.plusMinutes(60)
        var currentGroup = mutableListOf<ContractionEntry>()

        for (entry in sorted) {
            if (entry.start < windowEnd) {
                currentGroup.add(entry)
            } else {
                if (currentGroup.isNotEmpty()) {
                    intervals.add(
                        ContractionInterval(windowStart, windowEnd, currentGroup.size, currentGroup.toList())
                    )
                }
                windowStart = entry.start
                windowEnd = windowStart.plusMinutes(60)
                currentGroup = mutableListOf(entry)
            }
        }

        if (currentGroup.isNotEmpty()) {
            intervals.add(
                ContractionInterval(windowStart, windowEnd, currentGroup.size, currentGroup.toList())
            )
        }

        return intervals
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun saveCounterTime(durationSeconds: Long, start: LocalDateTime, end: LocalDateTime) {
        val userId = auth.currentUser?.uid ?: return
        val babyId = selectedBaby.value ?: return
        val zone = ZoneId.systemDefault()

        val data = hashMapOf<String, Any>(
            "time" to formatTime(durationSeconds),
            "startTime" to start.atZone(zone).toInstant().toEpochMilli(),
            "endTime" to end.atZone(zone).toInstant().toEpochMilli(),
            "timestamp" to Timestamp.now()
        )

        FirebaseFirestore.getInstance()
            .collection("users").document(userId)
            .collection("babies").document(babyId)
            .collection("contraction_counter_time")
            .add(data)
            .addOnSuccessListener { Log.d(TAG, "Saved successfully") }
            .addOnFailureListener { Log.e(TAG, "Error saving", it) }
    }

    // Call this from the report screen
    @RequiresApi(Build.VERSION_CODES.O)
    fun loadContractionReport() {
        val userId = auth.currentUser?.uid ?: return
        val babyId = _selectedBaby.value ?: return

        _isLoadingReport.value = true

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(userId)
            .collection("babies")
            .document(babyId)
            .collection("contraction_counter_time")
            .orderBy("timestamp")
            .get()
            .addOnSuccessListener { snapshot ->
                val entries = snapshot.documents.mapNotNull { parseFirestoreEntry(it) }
                _firestoreIntervals.value = groupIntoIntervals(entries)
                _isLoadingReport.value = false
                Log.d(TAG, "Loaded ${entries.size} entries from Firestore")
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error loading report", e)
                _isLoadingReport.value = false
            }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun parseFirestoreEntry(doc: DocumentSnapshot): ContractionEntry? {
        return try {
            // doc.getLong() throws if the field is a String (old documents), so read the
            // raw value and check its type instead.
            val startRaw = doc.get("startTime")
            val endRaw = doc.get("endTime")
            val zone = ZoneId.systemDefault()

            when {
                // New format: epoch milliseconds
                startRaw is Number && endRaw is Number -> {
                    val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(startRaw.toLong()), zone)
                    val end = LocalDateTime.ofInstant(Instant.ofEpochMilli(endRaw.toLong()), zone)
                    ContractionEntry(start, end, Duration.between(start, end).seconds)
                }

                // Old format: "HH:mm" strings + timestamp for the date
                startRaw is String && endRaw is String -> {
                    val timestamp = doc.getTimestamp("timestamp") ?: return null
                    val date = Instant.ofEpochMilli(timestamp.toDate().time).atZone(zone).toLocalDate()

                    val formatter = DateTimeFormatter.ofPattern("HH:mm")
                    val startTime = LocalTime.parse(startRaw, formatter)
                    val endTime = LocalTime.parse(endRaw, formatter)

                    val start = LocalDateTime.of(date, startTime)
                    // plusDays handles end-of-month correctly (day + 1 could be an invalid date)
                    val end = if (endTime.isBefore(startTime)) {
                        LocalDateTime.of(date.plusDays(1), endTime)
                    } else {
                        LocalDateTime.of(date, endTime)
                    }
                    ContractionEntry(start, end, Duration.between(start, end).seconds)
                }

                else -> null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing document ${doc.id}", e)
            null
        }
    }

    private fun formatTime(durationSeconds: Long): String {
        val minutes = durationSeconds / 60
        val seconds = durationSeconds % 60
        return when {
            minutes >= 1 -> "$minutes minuto${if (minutes != 1L) "s" else ""}"
            else -> "$seconds segundo${if (seconds != 1L) "s" else ""}"
        }
    }
}