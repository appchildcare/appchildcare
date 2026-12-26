package com.cu.cunaco.ui.login

import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.cu.cunaco.R
import com.cu.cunaco.navigation.NavRoutes
import com.cu.cunaco.ui.theme.primaryGray
import com.cu.cunaco.ui.theme.primaryTeal
import com.cu.cunaco.ui.theme.secondaryCream
import com.cu.cunaco.viewmodel.LoginViewModel
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.ys.cunaco.util.CrashLogger
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private const val TERMS_TAG = "TERMS"
private const val PRIVACY_TAG = "PRIVACY"
private const val LOG_TAG = "LoginScreen"
private const val SCREEN = "LoginScreen"

@Composable
fun LoginScreen(
    navController: NavController,
    modifier: Modifier = Modifier,
    // Scope to Activity to share state with Sidebar/MainActivity
    loginViewModel: LoginViewModel = hiltViewModel(LocalContext.current as ComponentActivity)
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var isGoogleLoading by remember { mutableStateOf(false) }
    var acceptedTerms by rememberSaveable { mutableStateOf(false) }
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }

    val errorText = stringResource(R.string.login_button_error)

    // Configure Google Sign-In with Credential Manager
    val scope = rememberCoroutineScope()
    val webClientId = stringResource(R.string.default_web_client_id)

    fun goTo(route: String) {
        CrashLogger.log(SCREEN, "Login: navegando a $route")
        navController.navigate(route) { popUpTo(0) { inclusive = true } }
    }

    fun showError(message: String) {
        isGoogleLoading = false
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    fun signInWithGoogle() {
        isGoogleLoading = true
        CrashLogger.log(SCREEN, "Login 1: solicitando credencial")
        scope.launch {
            try {
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
                    .build()

                // context debe ser el de la Activity
                val credential = CredentialManager.create(context)
                    .getCredential(context, request)
                    .credential

                CrashLogger.log(SCREEN,  "Login 2: credencial recibida")

                if (credential !is CustomCredential ||
                    credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    CrashLogger.error(SCREEN, Exception("Tipo de credencial inesperado: ${credential.type}"),
                        "Login: tipo de credencial inesperado")
                    showError(errorText)
                    return@launch
                }

                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken

                FirebaseAuth.getInstance()
                    .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                    .addOnSuccessListener {
                        CrashLogger.log(SCREEN,  "Login 3: Firebase Auth correcto")
                        loginViewModel.fetchUserDetails(
                            onSuccess = { role ->
                                CrashLogger.log(SCREEN,  "Login 4: onSuccess, role=$role")
                                goTo(
                                    if (role == "born") NavRoutes.BORN_DASHBOARD
                                    else NavRoutes.WAITING_DASHBOARD
                                )
                            },
                            onSkip = {
                                CrashLogger.log(SCREEN,  "Login 4: onSkip")
                                goTo(NavRoutes.BABY_STATUS)
                            },
                            onError = { message ->
                                CrashLogger.error(SCREEN, Exception("fetchUserDetails: $message"), "Login: fetchUserDetails falló")
                                showError(message)
                            }
                        )
                    }
                    .addOnFailureListener { e ->
                        CrashLogger.error(SCREEN, e, "Login: falló Firebase Auth")
                        showError("$errorText (${e.javaClass.simpleName})")
                    }
            } catch (e: GetCredentialCancellationException) {
                // También se registra: no siempre significa que el usuario cerró el diálogo
                CrashLogger.error(SCREEN, e, "Login: credencial cancelada")
                showError("Inicio cancelado: ${e.errorMessage ?: e.type}")
            } catch (e: CancellationException) {
                CrashLogger.error(SCREEN, e, "Login: CancellationException")
                throw e
            } catch (e: Exception) {
                CrashLogger.error(SCREEN, e, "Login: falló Google Sign-In")
                showError("$errorText (${e.javaClass.simpleName})")
            }
        }
    }

    if (showPrivacyDialog) {
        LegalDialog(
            title = stringResource(R.string.legal_privacy_title),
            text = stringResource(R.string.legal_privacy_text),
            onDismiss = { showPrivacyDialog = false }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .background(secondaryCream)
            .paint(
                painter = painterResource(R.drawable.background1_sun),
                contentScale = ContentScale.Crop
            )
            // Keeps content clear of the system bars and keyboard
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(id = R.drawable.mascota_juntos),
            contentDescription = "Auth image",
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp, 4.dp)
                .height(260.dp)
        )

        Spacer(modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp))

        Spacer(modifier = Modifier
            .fillMaxWidth()
            .padding(4.dp))

        val acceptPrefix = stringResource(R.string.legal_accept_prefix)
        val acceptAnd = stringResource(R.string.legal_accept_and)
        val termsTitle = stringResource(R.string.legal_terms_title)
        val privacyTitle = stringResource(R.string.legal_privacy_title)
        val termsUrl = stringResource(R.string.legal_terms_url)
        val linkStyle = SpanStyle(
            color = primaryTeal,
            fontWeight = FontWeight.Bold,
            textDecoration = TextDecoration.Underline
        )
        val termsAnnotated = buildAnnotatedString {
            append("$acceptPrefix ")
            pushStringAnnotation(tag = TERMS_TAG, annotation = TERMS_TAG)
            withStyle(linkStyle) { append(termsTitle) }
            pop()
            append(" $acceptAnd ")
            pushStringAnnotation(tag = PRIVACY_TAG, annotation = PRIVACY_TAG)
            withStyle(linkStyle) { append(privacyTitle) }
            pop()
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = acceptedTerms,
                onCheckedChange = { acceptedTerms = it },
                colors = CheckboxDefaults.colors(checkedColor = primaryTeal)
            )
            ClickableText(
                text = termsAnnotated,
                style = MaterialTheme.typography.bodySmall.copy(color = primaryGray),
                onClick = { offset ->
                    when {
                        termsAnnotated.getStringAnnotations(TERMS_TAG, offset, offset).isNotEmpty() ->
                            uriHandler.openUri(termsUrl)
                        termsAnnotated.getStringAnnotations(PRIVACY_TAG, offset, offset).isNotEmpty() ->
                            showPrivacyDialog = true
                        else -> acceptedTerms = !acceptedTerms
                    }
                }
            )
        }

        Spacer(modifier = Modifier
            .fillMaxWidth()
            .padding(4.dp))

        Button(
            onClick = { signInWithGoogle() },
            colors = ButtonDefaults.buttonColors(containerColor = primaryTeal),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp, 0.dp),
            enabled = acceptedTerms && !isGoogleLoading
        ) {
            if (isGoogleLoading) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
            } else {
                Text(text = stringResource(R.string.login_button_login_google))
            }
        }

        Spacer(modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp))
    }
}
