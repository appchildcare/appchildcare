package com.cu.cunaco.ui.screens.wizard.prebirth

import PregnancyViewModel
import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.compose.ui.res.stringResource
import com.cu.cunaco.R
import com.cu.cunaco.navigation.NavRoutes
import com.cu.cunaco.viewmodel.*
import java.text.SimpleDateFormat
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale


private fun parseIsoDate(value: String?): Date? = value?.let {
    runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(it)
    }.getOrNull()
}

private fun formatDate(date: Date): String =
    DateFormat.getDateInstance(
        DateFormat.LONG,
        Locale.getDefault()
    ).format(date)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoughDateOfBirthScreen(
    navController: NavHostController,
    babyStatusViewModel: BabyStatusViewModel = hiltViewModel(),
    viewModel: RoughDateOfBirthViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val wizardViewModel: WizardViewModel = hiltViewModel()
    val pregnancyViewModel: PregnancyViewModel = viewModel()

    val calendar = remember { Calendar.getInstance() }

    var selectedDate by remember { mutableStateOf(calendar.time) }
    var selectedWeek by remember { mutableStateOf("1") }
    var useEco by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

    val dueDate = parseIsoDate(
        if (useEco) viewModel.calculatedWeekDate
        else viewModel.calculatedDate
    )

    fun showError(message: String) {
        isLoading = false
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun save() {
        val due = dueDate ?: return showError(
            context.getString(R.string.pregnancy_select_date_or_week)
        )

        val lastPeriod = if (useEco) {
            Calendar.getInstance().apply {
                time = due
                add(Calendar.DAY_OF_YEAR, -280)
            }.time
        } else {
            selectedDate
        }

        isLoading = true

        babyStatusViewModel.updateUserRole(
            role = "waiting",
            onSuccess = {
                pregnancyViewModel.savePregnancyTracker(
                    birthProximateDate = due,
                    ecoWeeks = if (useEco) selectedWeek.toInt() else 0,
                    lastMenstruationDate = lastPeriod,
                    onSuccess = {
                        isLoading = false
                        wizardViewModel.setWizardFinished(true)

                        navController.navigate(NavRoutes.WAITING_DASHBOARD) {
                            popUpTo(0) {
                                inclusive = true
                            }
                        }
                    },
                    onError = {
                        showError(
                            context.getString(R.string.pregnancy_save_error)
                        )
                    }
                )
            },
            onError = { showError(it.toString()) }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .paint(
                painter = painterResource(R.drawable.background_sun),
                contentScale = ContentScale.Crop
            )
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {

        Image(
            painter = painterResource(R.drawable.app_child_care_logo),
            contentDescription = stringResource(
                R.string.pregnancy_logo_image_description
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 8.dp)
                .height(190.dp)
        )

        Spacer(Modifier.height(16.dp))

        Text(
            text = stringResource(R.string.pregnancy_calculate_due_date),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                color = Color(0xFF2D2D2D)
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(
                    R.string.pregnancy_last_menstruation_date_prompt
                ),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Color(0xFF5D5D5D)
                ),
                modifier = Modifier.weight(1f)
            )

            Image(
                painter = painterResource(R.drawable.mascota_thinking),
                contentDescription = stringResource(
                    R.string.pregnancy_mascot_description
                ),
                modifier = Modifier
                    .size(140.dp)
                    .padding(start = 1.dp)
            )
        }

        Spacer(Modifier.height(24.dp))

        Button(
            onClick = {
                DatePickerDialog(
                    context,
                    { _, year, month, day ->
                        calendar.set(year, month, day)
                        selectedDate = calendar.time
                        useEco = false
                        viewModel.onDateSelected(selectedDate)
                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH)
                ).apply {
                    datePicker.maxDate = System.currentTimeMillis()
                }.show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent
            ),
            contentPadding = PaddingValues(0.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color(0xFFFF9A3D),
                                Color(0xFFFF4E50)
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.DateRange,
                        contentDescription = stringResource(
                            R.string.pregnancy_open_calendar
                        ),
                        tint = Color.White
                    )

                    Spacer(Modifier.width(8.dp))

                    Text(
                        text = stringResource(
                            R.string.pregnancy_select_date
                        ),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = stringResource(
                R.string.pregnancy_selected_date,
                formatDate(selectedDate)
            ),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = Color(0xFF5D5D5D)
            )
        )

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White.copy(alpha = 0.8f)
            )
        ) {
            Column(Modifier.padding(16.dp)) {

                Text(
                    text = stringResource(
                        R.string.pregnancy_enter_ultrasound_week
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color(0xFF5D5D5D)
                    )
                )

                Spacer(Modifier.height(12.dp))

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedWeek,
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(
                                expanded = expanded
                            )
                        },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = Color(0xFFB794F6),
                            focusedBorderColor = Color(0xFF9F7AEA)
                        )
                    )

                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        (1..40).forEach { week ->
                            DropdownMenuItem(
                                text = { Text("$week") },
                                onClick = {
                                    selectedWeek = "$week"
                                    useEco = true
                                    expanded = false
                                    viewModel.onBirthDateByWeeks(week)
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = stringResource(
                    R.string.pregnancy_approximate_due_date
                ),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF2D2D2D)
                )
            )

            if (useEco) {
                Text(
                    text = stringResource(
                        R.string.pregnancy_selected_week,
                        selectedWeek
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color(0xFF5D5D5D)
                    )
                )
            }

            dueDate?.let {
                Spacer(Modifier.height(4.dp))

                Text(
                    text = formatDate(it),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color(0xFF5D5D5D)
                    )
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        Button(
            onClick = { save() },
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF4CAF50)
            )
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.pregnancy_start_adventure
                    ),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}
