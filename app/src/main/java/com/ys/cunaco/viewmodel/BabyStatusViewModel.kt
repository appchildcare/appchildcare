package com.cu.cunaco.viewmodel

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BabyStatusViewModel @Inject constructor() : ViewModel() {
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    val isLoadingRoleUpdate = MutableStateFlow(false)

    // DataStore
    val Context.dataStore by preferencesDataStore(name = "user_prefs")
    private val BABY_UID_KEY = stringPreferencesKey("default_baby_uid")

    private val _uiEvent = Channel<UiEvent>()
    val uiEvent = _uiEvent.receiveAsFlow()

    // Función para guardar el UID del bebé
    suspend fun saveDefaultBabyUid(context: Context, babyUid: String) {
        context.dataStore.edit { preferences ->
            preferences[BABY_UID_KEY] = babyUid
        }
    }

    // Recuperar UID del bebé
    fun getDefaultBabyUid(context: Context): Flow<String?> {
        return context.dataStore.data.map { preferences ->
            preferences[BABY_UID_KEY]
        }
    }


    fun updateUserRole(role: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        isLoadingRoleUpdate.value = false
        val user = firebaseAuth.currentUser
        if (user == null) {
            onError("UID de usuario no encontrado")
            return
        }

        isLoadingRoleUpdate.value = true

        val data = mutableMapOf<String, Any>("role" to role)
        user.email?.let { data["email"] = it }
        user.displayName?.takeIf { it.isNotBlank() }?.let { data["displayName"] = it }

        firestore.collection("users").document(user.uid)
            .set(data, SetOptions.merge()) // crea el documento si no existe
            .addOnSuccessListener {
                isLoadingRoleUpdate.value = false
                onSuccess()
            }
            .addOnFailureListener { e ->
                isLoadingRoleUpdate.value = false
                onError(e.localizedMessage ?: "Error al actualizar rol")
            }
    }

    fun setLoadingRoleUpdate(isLoading: Boolean) {
        isLoadingRoleUpdate.value = isLoading
    }

    sealed class UiEvent {
        data class ShowSnackbar(val message: String) : UiEvent()
    }

    fun sendSnackbar(message: String) {
        viewModelScope.launch {
            _uiEvent.send(UiEvent.ShowSnackbar(message))
            delay(100)
        }
    }
}

