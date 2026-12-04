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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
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
        val zone = ZoneId.systemDefault()
        val locale = Locale.getDefault()
        val today = LocalDate.now(zone)
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val formatter = DateTimeFormatter.ofPattern("EEE dd", locale)

        _weekDays.value = (0L..6L).map { offset ->
            val date = monday.plusDays(offset)
            LactationWeekDay(
                name = date.format(formatter).replaceFirstChar { it.titlecase(locale) },
                date = date,
                isSelected = date == today,
                lactationCount = 0
            )
        }
        _selectedDate.value = Calendar.getInstance()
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
        val countByDate = entries.associate { it.date to it.items.size }

        _weekDays.value = _weekDays.value.map { weekDay ->
            weekDay.copy(lactationCount = countByDate[weekDay.date] ?: 0)
        }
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
