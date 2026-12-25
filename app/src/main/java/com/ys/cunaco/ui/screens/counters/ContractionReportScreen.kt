package com.cu.cunaco.ui.screens.counters

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.cu.cunaco.R
import com.cu.cunaco.ui.components.PhdLayoutMenu
import com.cu.cunaco.viewmodel.ContractionCounterViewModel
import com.cu.cunaco.viewmodel.ContractionInterval
import java.time.format.DateTimeFormatter

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun ContractionReportScreen(
    viewModel: ContractionCounterViewModel,
    navController: NavController,
    openDrawer: () -> Unit
) {
    LaunchedEffect(Unit) {
        viewModel.loadContractionReport()
    }

    PhdLayoutMenu(
        title = stringResource(R.string.contractions_waiting_report_title),
        navController = navController,
        openDrawer = openDrawer
    ) {
        val intervals by viewModel.firestoreIntervals.collectAsState()
        val isLoading by viewModel.isLoadingReport.collectAsState()
        val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm:ss") }
        val dateFormatter = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.contractions_waiting_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                intervals.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.contractions_waiting_empty),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(32.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(intervals) { interval ->
                            ContractionIntervalCard(interval, timeFormatter, dateFormatter)
                        }
                    }
                }
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun ContractionIntervalCard(
    interval: ContractionInterval,
    timeFormatter: DateTimeFormatter,
    dateFormatter: DateTimeFormatter
) {
    val headerBg = MaterialTheme.colorScheme.primaryContainer
    val rowBg = MaterialTheme.colorScheme.surface
    val altRowBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    val borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = interval.windowStart.format(dateFormatter),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            HorizontalDivider(color = borderColor)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${interval.windowStart.format(timeFormatter)} – " +
                            interval.windowEnd.format(timeFormatter),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.contractions_waiting_frequency,
                        interval.frequency,
                        interval.frequency
                    ),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Color.Gray
                )
            }

            HorizontalDivider(color = borderColor)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                TableHeaderCell(
                    stringResource(R.string.contractions_waiting_start), Modifier.weight(1f)
                )
                TableHeaderCell(
                    stringResource(R.string.contractions_waiting_end), Modifier.weight(1f)
                )
                TableHeaderCell(
                    stringResource(R.string.contractions_waiting_duration), Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = borderColor)

            interval.contractions.forEachIndexed { index, contraction ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (index % 2 == 0) rowBg else altRowBg)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    TableCell(contraction.start.format(timeFormatter), Modifier.weight(1f))
                    TableCell(contraction.end.format(timeFormatter), Modifier.weight(1f))
                    TableCell(formatDuration(contraction.durationSeconds), Modifier.weight(1f))
                }
                if (index < interval.contractions.lastIndex) {
                    HorizontalDivider(color = borderColor)
                }
            }
        }
    }
}

@Composable
private fun TableHeaderCell(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun TableCell(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun formatDuration(durationSeconds: Long): String {
    val minutes = (durationSeconds / 60).toInt()
    val seconds = (durationSeconds % 60).toInt()

    return when {
        minutes == 0 -> pluralStringResource(
            R.plurals.contractions_waiting_seconds, seconds, seconds
        )
        seconds == 0 -> pluralStringResource(
            R.plurals.contractions_waiting_minutes, minutes, minutes
        )
        else -> stringResource(R.string.contractions_waiting_min_sec, minutes, seconds)
    }
}
