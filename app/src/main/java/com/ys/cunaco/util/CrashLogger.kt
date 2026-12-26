package com.ys.cunaco.util

import android.util.Log
import com.google.firebase.crashlytics.FirebaseCrashlytics

object CrashLogger {

    // Registra un paso; aparece en los "Registros" del siguiente error o crash
    fun log(screen: String, message: String) {
        Log.d(screen, message)
        FirebaseCrashlytics.getInstance().log("$screen: $message")
    }

    // Envía una excepción como no fatal
    fun error(screen: String, exception: Exception, extra: String? = null) {
        Log.e(screen, extra ?: exception.message.orEmpty(), exception)

        FirebaseCrashlytics.getInstance().apply {
            setCustomKey("screen", screen)
            // Siempre se asigna, para no arrastrar el valor de un error anterior
            setCustomKey("extra", extra.orEmpty())
            recordException(exception)
        }
    }
}
