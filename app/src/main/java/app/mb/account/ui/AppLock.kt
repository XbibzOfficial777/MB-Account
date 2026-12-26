package app.mb.account.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/** Device-credential / biometric gate, platform APIs only (no extra library). */
object AppLock {

    fun canLock(context: Context): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return keyguard.isDeviceSecure
    }

    fun authenticate(activity: Activity, onResult: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val manager = activity.getSystemService(BiometricManager::class.java)
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            if (manager?.canAuthenticate(authenticators) ==
                BiometricManager.BIOMETRIC_SUCCESS
            ) {
                val prompt = BiometricPrompt.Builder(activity)
                    .setTitle("MB Account")
                    .setSubtitle("Verifikasi untuk membuka")
                    .setAllowedAuthenticators(authenticators)
                    .build()
                prompt.authenticate(
                    CancellationSignal(),
                    ContextCompat.getMainExecutor(activity),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(
                            result: BiometricPrompt.AuthenticationResult?,
                        ) = onResult(true)

                        override fun onAuthenticationError(
                            errorCode: Int,
                            errString: CharSequence?,
                        ) = onResult(false)
                    },
                )
                return
            }
        }
        // Fallback: system credential screen (API 26+).
        val keyguard = activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        @Suppress("DEPRECATION")
        val intent: Intent? = keyguard.createConfirmDeviceCredentialIntent(
            "MB Account",
            "Verifikasi untuk membuka",
        )
        if (intent == null) {
            onResult(true)
        } else {
            @Suppress("DEPRECATION")
            activity.startActivityForResult(intent, REQUEST_CODE)
            pending = onResult
        }
    }

    private var pending: ((Boolean) -> Unit)? = null
    const val REQUEST_CODE = 7311

    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != REQUEST_CODE) return false
        pending?.invoke(resultCode == Activity.RESULT_OK)
        pending = null
        return true
    }
}
