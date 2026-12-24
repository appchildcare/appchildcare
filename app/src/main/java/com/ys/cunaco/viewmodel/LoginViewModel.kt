package com.cu.cunaco.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import kotlinx.coroutines.CancellationException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.cu.cunaco.R
import com.cu.cunaco.navigation.NavRoutes
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
): ViewModel() {
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()

    private val _email = MutableStateFlow("")
    val email: StateFlow<String> = _email.asStateFlow()

    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password.asStateFlow()

    private val _displayName = MutableStateFlow("")
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    private val _userRole = MutableStateFlow<String?>(null)
    val userRole: StateFlow<String?> = _userRole.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        if (auth.currentUser != null) {
            fetchUserRole()
        } else {
            _userRole.value = null
        }
    }

    init {
        firebaseAuth.addAuthStateListener(authStateListener)
        // Initial fetch if user already logged in
        if (firebaseAuth.currentUser != null) {
            fetchUserRole()
        }
    }

    override fun onCleared() {
        super.onCleared()
        firebaseAuth.removeAuthStateListener(authStateListener)
    }

    fun fetchUserRole() {
        val uid = firebaseAuth.currentUser?.uid ?: return
        viewModelScope.launch {
            try {
                val document = firestore.collection("users")
                    .document(uid)
                    .get()
                    .await()
                val role = document.getString("role")
                _userRole.value = role
                Log.d("LoginViewModel", "Role fetched and updated in state: $role")
            } catch (e: Exception) {
                Log.e("LoginViewModel", "Error fetching role", e)
                _userRole.value = null
            }
        }
    }

    fun observeAuthState(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            trySend(auth.currentUser)
        }
        val authInstance = FirebaseAuth.getInstance()
        authInstance.addAuthStateListener(listener)
        awaitClose { authInstance.removeAuthStateListener(listener) }
    }


    fun logout(
        navController: NavController,
        loginViewModel: LoginViewModel,
        babyDataViewModel: BabyDataViewModel
    ) {
        viewModelScope.launch {
            FirebaseAuth.getInstance().signOut()

            try {
                CredentialManager.create(context)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Logout", "No se pudo limpiar la credencial", e)
            }

            babyDataViewModel.clearUserData()
            _userRole.value = null

            navController.navigate(NavRoutes.LOGIN) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    fun onEmailChange(newEmail: String) {
        _email.value = newEmail
    }

    fun onPasswordChange(newPassword: String) {
        _password.value = newPassword
    }

    fun getCurrentUserUid(): String? {
        return firebaseAuth.currentUser?.uid
    }

    fun getCurrentUserEmail(): String? {
        return firebaseAuth.currentUser?.email
    }

    fun getCurrentUserDisplayName(): String? {
        return firebaseAuth.currentUser?.displayName
    }

    fun onUserLoggedIn(uid: String, email: String, displayName: String, babyDataViewModel: BabyDataViewModel, onComplete: () -> Unit) {
        val user = hashMapOf(
            "uid" to uid,
            "email" to email,
            "displayName" to displayName
        )

        firestore.collection("users").document(uid).set(user)
            .addOnSuccessListener {
                Log.d("LoginViewModel", "Usuario creado o actualizado en Firestore")
                fetchUserRole() // Refresh state after creation
                onComplete() 
            }
            .addOnFailureListener { e ->
                Log.e("LoginViewModel", "Error al crear o actualizar el usuario en Firestore", e)
            }
    }

    fun onSignInWithEmailPassword(
        onSuccess: () -> Unit,
        onError: (UiText) -> Unit
    ) {
        val email = _email.value
        val password = _password.value

        if (email.isNotBlank() && password.isNotBlank()) {
            viewModelScope.launch {
                try {
                    val result = firebaseAuth.signInWithEmailAndPassword(email, password).await()
                    if (result.user != null) {
                        fetchUserRole() // Ensure state is updated on sign in
                        onSuccess()
                    } else {
                        onError(UiText.StringResource(R.string.login_error_authentication))
                    }
                } catch (e: Exception) {
                    onError(UiText.StringResource(R.string.login_error_authentication))
                }
            }
        } else {
            val errorValidationText = UiText.StringResource(R.string.login_validation_empty_fields)
            onError(errorValidationText)
        }
    }
    fun checkUserAuthState(): Boolean {
        return firebaseAuth.currentUser != null
    }

    fun getUserUid(onSuccess: (String?) -> Unit, onSkip: () -> Unit, onError: (String) -> Unit) {
        val uid = firebaseAuth.currentUser?.uid
        if (uid != null) {
            viewModelScope.launch {
                try {
                    Log.d("BabyData ViewModel uid", uid)
                    onSuccess(uid)
                } catch (e: Exception) {
                    onError(e.localizedMessage ?: "Error al obtener detalles del bebe")
                }
            }
        } else {
            onError("UID de usuario no encontrado")
        }
    }

    // Función para obtener el usuario desde Firestore en una coroutine
    fun fetchUserDetails(onSuccess: (String?) -> Unit, onSkip: () -> Unit, onError: (String) -> Unit) {
        val uid = firebaseAuth.currentUser?.uid
        if (uid != null) {
            viewModelScope.launch {
                try {
                    val userRef = firestore.collection("users").document(uid)
                    val document = userRef.get().await()
                    val role = document.getString("role")
                    val wizardFinished = document.getBoolean("wizardFinished") ?: false

                    // Importante: Actualizar el estado interno del ViewModel
                    _userRole.value = role
                    Log.d("LoginViewModel", "fetchUserDetails: Role updated to $role")

                    // Si role es nulo o wizardFinished es false, saltamos la validación.
                    if (role == null || !wizardFinished) {
                        onSkip()
                    } else {
                        onSuccess(role)
                    }
                } catch (e: Exception) {
                    onError(e.localizedMessage ?: "Error al obtener detalles del usuario")
                }
            }
        } else {
            onError("UID de usuario no encontrado")
        }
    }

    sealed class UiText {
        data class StringResource(val resId: Int) : UiText()
        data class DynamicString(val value: String) : UiText()

        fun asString(context: Context): String {
            return when (this) {
                is StringResource -> context.getString(resId)
                is DynamicString -> value
            }
        }
    }
}
