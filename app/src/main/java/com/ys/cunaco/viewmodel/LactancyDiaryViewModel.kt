package com.ys.cunaco.viewmodel

import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.ys.cunaco.model.Lactation
import com.ys.cunaco.model.LactationEntry
import com.ys.cunaco.model.LactationWeekDay
import com.ys.cunaco.repository.BabyPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@RequiresApi(Build.VERSION_CODES.O)
@HiltViewModel
class LactancyDiaryViewModel @Inject constructor(
    private val preferencesRepository: BabyPreferencesRepository
): ViewModel() {
    private val auth = FirebaseAuth.getInstance()
    private val _lactationEntries = MutableStateFlow<List<LactationEntry>>(emptyList())
    val lactationEntries: StateFlow<List<LactationEntry>> = _lactationEntries

    private val _weekDays = MutableStateFlow<List<LactationWeekDay>>(emptyList())
    val weekDays: StateFlow<List<LactationWeekDay>> = _weekDays.asStateFlow()

    private val _selectedDate = MutableStateFlow(Calendar.getInstance())

    private val spanishLocale = Locale("es", "ES")
    private val dateFormatter = SimpleDateFormat("dd/MM/yyyy", spanishLocale)
    private val dayNameFormatter get() = SimpleDateFormat("EEE dd", Locale.getDefault())

    private val _selectedBaby = MutableStateFlow<String?>(null)
    val selectedBaby: StateFlow<String?> = _selectedBaby.asStateFlow()


    init {
        observeSelectedBabyFromDataStore()
        generateCurrentWeek()
    }

    private fun observeSelectedBabyFromDataStore() {
        viewModelScope.launch {
            preferencesRepository.selectedBabyIdFlow.collect { savedBabyId ->
                if (savedBabyId != null) {
                    _selectedBaby.value = savedBabyId.toString()
                } else {
                    Log.d("LactancyDiaryViewModel", "Saved baby ID not found in list")
                }
            }
        }
    }


    @RequiresApi(Build.VERSION_CODES.O)
    private fun generateCurrentWeek() {
        val calendar = Calendar.getInstance()
        val today = Calendar.getInstance()

        // Set to Monday of current week
        calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)

        val weekDaysList = mutableListOf<LactationWeekDay>()

        repeat(7) { dayIndex ->
            val dayName = dayNameFormatter.format(calendar.time)
                .replaceFirstChar { it.uppercase() }

            val isToday = calendar.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) &&
                    calendar.get(Calendar.YEAR) == today.get(Calendar.YEAR)

            val locale = Locale.getDefault()
            val formatter = SimpleDateFormat("EEE dd", locale)

            weekDaysList.add(
                LactationWeekDay(
                    name = formatter.format(calendar.time).replaceFirstChar { it.titlecase(locale) },
                    date = calendar.toInstant().atZone(ZoneId.systemDefault()).toLocalDate(),
                    isSelected = isToday,
                    lactationCount = 0
                )
            )

            if (isToday) {
                _selectedDate.value = calendar.clone() as Calendar
            }

            calendar.add(Calendar.DAY_OF_MONTH, 1)
        }

        _weekDays.value = weekDaysList
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun fetchLactancyData() {
        val db = FirebaseFirestore.getInstance()
        val userId = auth.currentUser?.uid ?: return
        val selectedBaby = selectedBaby.value ?: return

        db.collection("users")
                .document(userId)
                .collection("babies")
                .document(selectedBaby)
                .collection("lactation_counter_time")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener { result ->
                    val gapByDocId = mutableMapOf<String, Int?>()
                    var prevEndMillis: Long? = null

                    result.documents
                        .sortedBy { it.getTimestamp("timestamp")?.toDate()?.time ?: 0L }
                        .forEach { doc ->
                            val endMillis = doc.getTimestamp("timestamp")?.toDate()?.time ?: return@forEach
                            val startMillis = endMillis - getDurationSeconds(doc) * 1000L

                            gapByDocId[doc.id] = prevEndMillis?.let {
                                ((startMillis - it) / 60000L).toInt().coerceAtLeast(0)
                            }
                            prevEndMillis = endMillis
                        }

                    val locale = Locale.getDefault()
                    val zone = ZoneId.systemDefault()
                    val dayFormatter = SimpleDateFormat("EEEE dd, yyyy", locale)

                    val groupedByDay = result.documents.groupBy {
                        (it.getTimestamp("timestamp")?.toDate() ?: Date())
                            .toInstant().atZone(zone).toLocalDate()
                    }


                    val dayEntries = groupedByDay.map { (date, docs) ->
                        LactationEntry(
                            dayName = dayFormatter.format(Date.from(date.atStartOfDay(zone).toInstant())),
                            date = date,
                            items = docs.map { doc ->
                                val ts = doc.getTimestamp("timestamp")?.toDate()
                                val durationSeconds = getDurationSeconds(doc)

                                // El timestamp es la hora en que se DETUVO el contador; restamos la duración para obtener el inicio
                                val startHour = ts?.let {
                                    val cal = Calendar.getInstance().apply {
                                        timeInMillis = it.time - durationSeconds * 1000L
                                    }
                                    cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f
                                } ?: 0f

                                Lactation(
                                    startHourFraction = startHour,
                                    durationHours = durationSeconds / 3600f,
                                    lactancyType = doc.getString("lactancy_type"),
                                    minutesSincePrevious = gapByDocId[doc.id]
                                )
                            }
                        )
                    }
                    updateWeekDaysWithData(dayEntries)
                    _lactationEntries.value = dayEntries
                }
    }

    private fun updateWeekDaysWithData(entries: List<LactationEntry>) {
        val updatedWeekDays = _weekDays.value.map { weekDay ->
            // Find matching entry for this day
            val matchingEntry = entries.find { entry ->
                // Remove year from entry name for comparison
                val entryDisplayName = entry.dayName
                    .replace(Regex(",?\\s*\\d{4}"), "")
                    .trim()
                    .lowercase()

                val weekDayName = weekDay.name.lowercase()

                // Match by day name and day number
                entryDisplayName == weekDayName
            }

            // Update the count if we found matching data
            weekDay.copy(
                lactationCount = matchingEntry?.items?.size ?: 0
            )
        }

        _weekDays.value = updatedWeekDays
    }

    private fun getDurationSeconds(doc: DocumentSnapshot): Int {
        // Registros nuevos
        doc.getLong("seconds")?.let { return it.toInt() }

        // Registros antiguos: "mm:ss" o "HH:mm:ss"
        val parts = doc.getString("time")?.split(":")?.mapNotNull { it.toIntOrNull() }
            ?: return 0
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            1 -> parts[0]
            else -> 0
        }
    }
}
