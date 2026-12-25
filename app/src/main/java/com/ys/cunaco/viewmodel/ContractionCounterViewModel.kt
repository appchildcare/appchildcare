package com.cu.cunaco.viewmodel

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cu.cunaco.R
import com.cu.cunaco.services.CounterNotification
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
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
    @ApplicationContext private val context: Context
) : ViewModel() {

    private companion object {
        const val TAG = "ContractionCounterViewModel"
        const val PREFS = "counter_prefs"
        const val KEY_START_TIME = "contraction_start_time_ms"
    }

    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val sharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Inicio de la contracción en curso; null = detenido
    private val _startTimeMs = MutableStateFlow<Long?>(
        sharedPreferences.getLong(KEY_START_TIME, 0L).takeIf { it > 0L }
    )

    private val _lastDurationSeconds = MutableStateFlow(0)

    val isRunning: StateFlow<Boolean> = _startTimeMs
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, _startTimeMs.value != null)

    val counter: StateFlow<Int> = _startTimeMs
        .flatMapLatest { start ->
            if (start == null) {
                _lastDurationSeconds
            } else {
                flow {
                    while (true) {
                        val elapsedMs = (System.currentTimeMillis() - start).coerceAtLeast(0L)
                        emit((elapsedMs / 1000).toInt())
                        delay(1000L - (elapsedMs % 1000L))
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _contractionEntries = MutableStateFlow<List<ContractionEntry>>(emptyList())

    private val _isLoadingReport = MutableStateFlow(false)
    val isLoadingReport: StateFlow<Boolean> = _isLoadingReport.asStateFlow()

    private val _firestoreIntervals = MutableStateFlow<List<ContractionInterval>>(emptyList())
    val firestoreIntervals: StateFlow<List<ContractionInterval>> = _firestoreIntervals.asStateFlow()

    @RequiresApi(Build.VERSION_CODES.O)
    val contractionIntervals: StateFlow<List<ContractionInterval>> =
        _contractionEntries.map { groupIntoIntervals(it) }
            .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        _startTimeMs.value?.let { showNotification(it) }
    }

    private fun contractionsRef(userId: String) =
        firestore.collection("users")
            .document(userId)
            .collection("contraction_counter_time")

    private fun showNotification(startTimeMs: Long) {
        CounterNotification.show(
            context = context,
            startTimeMs = startTimeMs,
            notificationId = CounterNotification.ID_CONTRACTION,
            title = context.getString(R.string.contraction_counter_running)
        )
    }

    fun startCounter() {
        if (_startTimeMs.value != null) return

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
        val durationSeconds = ((endMs - startMs) / 1000).coerceAtLeast(0L)

        val zone = ZoneId.systemDefault()
        val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(startMs), zone)
        val end = LocalDateTime.ofInstant(Instant.ofEpochMilli(endMs), zone)

        _lastDurationSeconds.value = durationSeconds.toInt()
        _startTimeMs.value = null
        sharedPreferences.edit().remove(KEY_START_TIME).apply()
        CounterNotification.cancel(context, CounterNotification.ID_CONTRACTION)

        _contractionEntries.value += ContractionEntry(start, end, durationSeconds)
        saveCounterTime(durationSeconds, startMs, endMs)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun groupIntoIntervals(entries: List<ContractionEntry>): List<ContractionInterval> {
        val groups = mutableListOf<MutableList<ContractionEntry>>()

        // Cada ventana dura 60 minutos desde su primera contracción
        for (entry in entries.sortedBy { it.start }) {
            val group = groups.lastOrNull()
            if (group != null && entry.start < group.first().start.plusMinutes(60)) {
                group.add(entry)
            } else {
                groups.add(mutableListOf(entry))
            }
        }

        return groups.map { group ->
            val windowStart = group.first().start
            ContractionInterval(windowStart, windowStart.plusMinutes(60), group.size, group)
        }
    }

    private fun saveCounterTime(durationSeconds: Long, startMs: Long, endMs: Long) {
        val userId = auth.currentUser?.uid ?: run {
            Log.e(TAG, "No se guardó: no hay sesión")
            return
        }

        val data = hashMapOf<String, Any>(
            "time" to formatTime(durationSeconds),
            "startTime" to startMs,
            "endTime" to endMs,
            "timestamp" to Timestamp.now()
        )

        contractionsRef(userId)
            .add(data)
            .addOnSuccessListener { Log.d(TAG, "Saved successfully") }
            .addOnFailureListener { Log.e(TAG, "Error saving", it) }
    }

    // Llamar desde la pantalla de reportes
    @RequiresApi(Build.VERSION_CODES.O)
    fun loadContractionReport() {
        val userId = auth.currentUser?.uid ?: return
        _isLoadingReport.value = true

        contractionsRef(userId)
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
            val startRaw = doc.get("startTime")
            val endRaw = doc.get("endTime")
            val zone = ZoneId.systemDefault()

            when {
                // Formato nuevo: milisegundos
                startRaw is Number && endRaw is Number -> {
                    val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(startRaw.toLong()), zone)
                    val end = LocalDateTime.ofInstant(Instant.ofEpochMilli(endRaw.toLong()), zone)
                    ContractionEntry(start, end, Duration.between(start, end).seconds)
                }

                // Formato antiguo: "HH:mm" + timestamp para la fecha
                startRaw is String && endRaw is String -> {
                    val timestamp = doc.getTimestamp("timestamp") ?: return null
                    val date = Instant.ofEpochMilli(timestamp.toDate().time).atZone(zone).toLocalDate()

                    val formatter = DateTimeFormatter.ofPattern("HH:mm")
                    val startTime = LocalTime.parse(startRaw, formatter)
                    val endTime = LocalTime.parse(endRaw, formatter)

                    val start = LocalDateTime.of(date, startTime)
                    val endDate = if (endTime.isBefore(startTime)) date.plusDays(1) else date
                    val end = LocalDateTime.of(endDate, endTime)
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
        val minutes = (durationSeconds / 60).toInt()
        val seconds = (durationSeconds % 60).toInt()

        return if (minutes >= 1) {
            context.resources.getQuantityString(
                R.plurals.contractions_waiting_minutes, minutes, minutes
            )
        } else {
            context.resources.getQuantityString(
                R.plurals.contractions_waiting_seconds, seconds, seconds
            )
        }
    }
}
