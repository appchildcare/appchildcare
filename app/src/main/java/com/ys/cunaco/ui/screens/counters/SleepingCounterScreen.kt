package com.yas.cunaco.ui.screens.counters

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.compose.ui.res.stringResource
import com.yas.cunaco.R
import com.yas.cunaco.model.CounterType
import com.yas.cunaco.navigation.NavRoutes
import com.yas.cunaco.ui.components.PhdLayoutMenu
import com.yas.cunaco.ui.theme.primaryYellow
import com.yas.cunaco.ui.theme.secondaryAqua
import com.yas.cunaco.viewmodel.CounterViewModel
import java.util.Locale

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun SleepingCounterScreen(babyId: String?, navController: NavController,
                          viewModel: CounterViewModel = hiltViewModel(),
                          openDrawer: () -> Unit) {
    PhdLayoutMenu(
        title = stringResource(R.string.sleep_counter_title),
        navController = navController,
        openDrawer = openDrawer
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            CounterComponent(babyId, CounterType.SLEEP, navController, viewModel)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun CounterComponent(babyId: String?,
                     type: CounterType,
                     navController: NavController,
                     viewModel: CounterViewModel = androidx.lifecycle.viewmodel.compose.viewModel()) {
    val counter by viewModel.counter.collectAsState()
    val isRunning by viewModel.isRunning.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.icono_app_sueno),
            contentDescription = stringResource(R.string.sleep_counter_image_description),
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
        )

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = formatTime(counter),
            style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )

        Text(
            text = stringResource(
                if (isRunning) R.string.sleep_counter_running else R.string.sleep_counter_stopped
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Button(
                onClick = { viewModel.startCounter() },
                enabled = !isRunning,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryYellow
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 6.dp,
                    pressedElevation = 2.dp
                )
            ) {
                Text(stringResource(R.string.sleep_counter_start))
            }

            Button(
                onClick = { viewModel.stopCounter(babyId) },
                enabled = isRunning,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = secondaryAqua
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 6.dp,
                    pressedElevation = 2.dp
                )
            ) {
                Text(stringResource(R.string.sleep_counter_stop))
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { navController.navigate(NavRoutes.BORN_SNAP_COUNTER_REPORTS) },
            colors = ButtonDefaults.buttonColors(
                containerColor = primaryYellow,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .height(44.dp),
        ) {
            Text(stringResource(R.string.sleep_counter_view_reports), fontSize = 14.sp)
        }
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