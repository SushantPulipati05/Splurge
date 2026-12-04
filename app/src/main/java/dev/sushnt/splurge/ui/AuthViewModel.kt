package dev.sushnt.splurge.ui

import android.app.Activity
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import dev.sushnt.splurge.auth.AuthRepository
import dev.sushnt.splurge.auth.PhoneEvent
import dev.sushnt.splurge.auth.friendlyAuthMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Shared by all the sign-in screens, so the phone number and the SMS session survive moving between them. */
class AuthViewModel(val auth: AuthRepository) : ViewModel() {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var info by mutableStateOf<String?>(null)

    /** The 10-digit number without +91, as the user typed it. */
    var phone by mutableStateOf("")

    /** When the last SMS went out, for the resend countdown. */
    var codeSentAt by mutableLongStateOf(0L)
        private set

    /** Filled when Android reads the SMS by itself, so the code boxes can show it. */
    var autoCode by mutableStateOf<String?>(null)
        private set

    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null

    val phoneE164: String get() = "+91" + phone
    val phoneDisplay: String get() = if (phone.length == 10) "+91 ${phone.take(5)} ${phone.drop(5)}" else "+91 $phone"

    fun clearMessages() {
        error = null
        info = null
    }

    /** Runs a sign-in step, showing a spinner and turning failures into a message. */
    fun run(step: suspend AuthRepository.() -> Unit, onSuccess: () -> Unit = {}) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            clearMessages()
            var ok = false
            try {
                auth.step()
                ok = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                error = friendlyAuthMessage(e)
            } finally {
                busy = false
            }
            // After busy is cleared, so the next step (like sending the SMS) can start straight away.
            if (ok) onSuccess()
        }
    }

    /**
     * Sends (or resends) the SMS code to [phone].
     * [onSent] runs once the SMS is on its way; [onVerified] runs once the number is confirmed,
     * which can happen without typing anything if Android reads the SMS itself.
     */
    fun sendCode(activity: Activity, resend: Boolean = false, onSent: () -> Unit, onVerified: () -> Unit) {
        if (busy) return
        busy = true
        clearMessages()
        autoCode = null
        auth.sendCode(activity, phoneE164, if (resend) resendToken else null) { event ->
            when (event) {
                is PhoneEvent.CodeSent -> {
                    verificationId = event.verificationId
                    resendToken = event.resendToken
                    codeSentAt = SystemClock.elapsedRealtime()
                    busy = false
                    if (resend) info = "New code sent to $phoneDisplay" else onSent()
                }
                is PhoneEvent.AutoVerified -> {
                    busy = false
                    autoCode = event.credential.smsCode
                    confirm(event.credential, onVerified)
                }
                is PhoneEvent.Failed -> {
                    busy = false
                    error = friendlyAuthMessage(event.error)
                }
            }
        }
    }

    /** Checks the 6 digits the user typed. */
    fun verifyCode(code: String, onVerified: () -> Unit) {
        val id = verificationId
        if (id == null) {
            error = "That code has expired. Tap resend for a new one."
            return
        }
        confirm(auth.credentialFor(id, code), onVerified)
    }

    private fun confirm(credential: PhoneAuthCredential, onVerified: () -> Unit) =
        run({ confirmPhone(credential) }, onVerified)
}
