import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.cu.cunaco.viewmodel.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.*

class PregnancyViewModel /* @Inject constructor() */ : ViewModel() {
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    private val _pregnancyTrackingData = MutableStateFlow<User?>(null)
    val currentPregnancyTracking: StateFlow<User?> get() = _pregnancyTrackingData

    fun savePregnancyTracker(
        birthProximateDate: Date,
        ecoWeeks: Int,
        lastMenstruationDate: Date,
        onSuccess: () -> Unit = {},
        onError: (Exception) -> Unit = {}
    ) {
        val uid = firebaseAuth.currentUser?.uid
            ?: return onError(IllegalStateException("No hay sesión activa"))

        val data = hashMapOf(
            "birthProximateDate" to birthProximateDate,
            "ecoWeeks" to ecoWeeks,
            "lastMenstruationDate" to lastMenstruationDate,
            "userUid" to uid
        )

        firestore.collection("pregnancy_tracking")
            .document(uid)
            .set(data, SetOptions.merge())
            .addOnSuccessListener {
                Log.d("SUCCESS SAVED", "pregnancyTracker saved $data")
                onSuccess()
            }
            .addOnFailureListener { e ->
                Log.e("ERROR PREGNANCY", "detail $e")
                onError(e)
            }
    }

    fun fetchPregnancyTracking() {
        viewModelScope.launch {
            // Get the current user's UID
            val currentUserId = firebaseAuth.currentUser?.uid
            if (currentUserId == null) {
                Log.e("FirestoreError", "No user is currently signed in")
                return@launch
            }
            firestore.collection("pregnancy_tracking")
                .document(currentUserId)
                .get()
                .addOnSuccessListener { document ->
                    if (document.exists()) {
                        Log.d("FirestoreSuccess", "Fetched current pregnancy data")
                        val user = document.toObject(User::class.java)
                        _pregnancyTrackingData.value = user
                    } else {
                        Log.e("FirestoreError", "No user document found for UID: $currentUserId")
                    }
                }
                .addOnFailureListener { exception ->
                    Log.e("FirestoreError", "Error fetching users", exception)
                }
        }
    }
}
