package com.cu.cunaco.ui.screens.wizard

import BabyStatusViewModelFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.compose.ui.res.stringResource
import com.cu.cunaco.R
import com.cu.cunaco.navigation.NavRoutes
import com.cu.cunaco.ui.theme.primaryTeal
import com.cu.cunaco.ui.theme.primaryYellow
import com.cu.cunaco.viewmodel.BabyStatusViewModel
import com.ys.cunaco.util.CrashLogger

private const val SCREEN = "BabyStatusScreen"

@Composable
fun BabyStatusScreen(navController: NavHostController) {
    val context = LocalContext.current
    val babyStatusViewModel: BabyStatusViewModel =
        viewModel(factory = BabyStatusViewModelFactory())

    var isLoadingWaiting by remember { mutableStateOf(false) }
    var isLoadingBorn by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .paint(
                painter = painterResource(R.drawable.background_baby_happiness),
                contentScale = ContentScale.Crop
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Image(
            painter = painterResource(id = R.drawable.app_child_care_logo),
            contentDescription = stringResource(
                R.string.baby_status_logo_description
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp, 4.dp)
                .height(180.dp)
        )

        Image(
            painter = painterResource(id = R.drawable.mascota_juntos),
            contentDescription = stringResource(
                R.string.baby_status_mascot_description
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp, 4.dp)
                .height(280.dp)
        )

        Button(
            onClick = {
                isLoadingWaiting = true
                CrashLogger.log(SCREEN, "BabyStatus: guardando role (botón waiting)")
                babyStatusViewModel.updateUserRole(
                    role = "waiting",
                    onSuccess = {
                        isLoadingWaiting = false
                        CrashLogger.log(SCREEN, "BabyStatus: Navegando a ROUGHBIRTH")
                        navController.navigate(NavRoutes.ROUGHBIRTH) {
                            popUpTo(NavRoutes.BABY_STATUS) {
                                inclusive = true
                            }
                        }
                    },
                    onError = { errorMessage ->
                        isLoadingWaiting = false
                        CrashLogger.error(
                            SCREEN, Exception("BabyStatus:: Role Born: $errorMessage"),
                            "BabyStatus:: Error en actualizar usuario con role")
                        Toast.makeText(
                            context,
                            errorMessage,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = primaryTeal
            ),
            enabled = !isLoadingWaiting,
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            if (isLoadingWaiting) {
                CircularProgressIndicator()
            } else {
                Text(
                    text = stringResource(
                        R.string.baby_status_waiting
                    )
                )
            }
        }

        Button(
            onClick = {
                isLoadingBorn = true
                CrashLogger.log(SCREEN, "BabyStatus: Guardando role (botón born)")
                babyStatusViewModel.updateUserRole(
                    role = "waiting",
                    onSuccess = {
                        isLoadingBorn = false
                        CrashLogger.log(SCREEN, "BabyStatus: Guardando role (botón" +
                                "mi bebé ha nacido)")
                        navController.navigate(NavRoutes.BABY_PROFILE) {
                            popUpTo(NavRoutes.BABY_STATUS) {
                                inclusive = true
                            }
                        }
                    },
                    onError = { errorMessage ->
                        isLoadingBorn = false
                        CrashLogger.error(
                            SCREEN, Exception("Role Born: $errorMessage"),
                            "BabyStatus: Error en actualizar usuario con role")
                        Toast.makeText(
                            context,
                            errorMessage,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = primaryYellow
            ),
            enabled = !isLoadingBorn,
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            if (isLoadingBorn) {
                CircularProgressIndicator()
            } else {
                Text(
                    text = stringResource(
                        R.string.baby_status_born
                    )
                )
            }
        }
    }
}

