package com.cu.cunaco.ui.screens.counters

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.cu.cunaco.R
import com.cu.cunaco.navigation.NavRoutes
import com.cu.cunaco.ui.components.PhdLayoutMenu
import com.cu.cunaco.ui.theme.primaryYellow
import com.cu.cunaco.ui.theme.secondaryAqua
import com.cu.cunaco.viewmodel.ContractionCounterViewModel

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun ContractionCounterScreen(
    viewModel: ContractionCounterViewModel,
    navController: NavController,
    openDrawer: () -> Unit
) {
    PhdLayoutMenu(
        title = stringResource(R.string.contractions_waiting_counter_title),
        navController = navController,
        openDrawer = openDrawer
    ) { _ ->
        CounterContractionComponent(navController, viewModel)
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun CounterContractionComponent(
    navController: NavController,
    viewModel: ContractionCounterViewModel
) {
    val counter by viewModel.counter.collectAsState()
    val isRunning by viewModel.isRunning.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(R.drawable.icono_app_contraction),
            contentDescription = stringResource(R.string.contractions_waiting_image_description),
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
        )

        Spacer(Modifier.height(32.dp))

        Text(
            text = formatTime(counter),
            style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (isRunning) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface
        )

        Text(
            text = stringResource(
                if (isRunning) R.string.contractions_waiting_running
                else R.string.contractions_waiting_stopped
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = if (isRunning) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(32.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(
                onClick = { viewModel.startCounter() },
                enabled = !isRunning,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primaryYellow),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 6.dp,
                    pressedElevation = 2.dp
                )
            ) {
                Text(stringResource(R.string.contractions_waiting_button_start))
            }

            Button(
                onClick = { viewModel.stopCounter() },
                enabled = isRunning,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = secondaryAqua),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 6.dp,
                    pressedElevation = 2.dp
                )
            ) {
                Text(stringResource(R.string.contractions_waiting_button_stop))
            }
        }

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = { navController.navigate(NavRoutes.CONTRACTION_COUNTER_REPORTS) },
            colors = ButtonDefaults.buttonColors(containerColor = primaryYellow),
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .height(44.dp)
        ) {
            Text(
                text = stringResource(R.string.contractions_waiting_button_reports),
                fontSize = 14.sp
            )
        }
    }
}

private fun formatTime(totalSeconds: Int): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return if (hours > 0) {
        "%02d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
