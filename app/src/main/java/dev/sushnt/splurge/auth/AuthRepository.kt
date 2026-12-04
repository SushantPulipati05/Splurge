package dev.sushnt.splurge.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import dev.sushnt.splurge.R
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/** What the phone-verification step reports back while it runs. */
sealed interface PhoneEvent {
    /** The SMS went out. The user types the code from it. */
    data class CodeSent(val verificationId: String, val resendToken: PhoneAuthProvider.ForceResendingToken) : PhoneEvent

    /** Android read the code by itself (or verified the number without an SMS). */
    data class AutoVerified(val credential: PhoneAuthCredential) : PhoneEvent

    data class Failed(val error: Throwable) : PhoneEvent
}

/**
 * Everything to do with accounts. Splurge's money data still lives only on the phone;
 * Firebase only knows who you are (name, email, phone number).
 */
class AuthRepository(private val appContext: Context) {
    private val auth = FirebaseAuth.getInstance()

    val user: FirebaseUser? get() = auth.currentUser
    val isSignedIn: Boolean get() = user != null
    val hasPhone: Boolean get() = !user?.phoneNumber.isNullOrBlank()

    // ------------------------------------------------------------ Email and password

    suspend fun signUpWithEmail(name: String, email: String, password: String) {
        val cleanEmail = email.trim()
        // If a previous attempt already created this account (say the SMS step failed), reuse it.
        if (user?.email.equals(cleanEmail, ignoreCase = true)) return
        val created = auth.createUserWithEmailAndPassword(cleanEmail, password).await().user
        if (created != null && name.isNotBlank()) {
            created.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()).await()
        }
    }

    suspend fun logInWithEmail(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    // ------------------------------------------------------------ Google

    /**
     * Shows Android's Google account sheet, then signs in to Firebase with the chosen account.
     * [activity] has to be an Activity so the sheet can appear over it.
     */
    suspend fun signInWithGoogle(activity: Activity) {
        val option = GetSignInWithGoogleOption.Builder(appContext.getString(R.string.default_web_client_id)).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activity).getCredential(activity, request).credential

        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw IllegalStateException("That account can't be used here.")
        }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    // ------------------------------------------------------------ Phone

    /** Sends a code by SMS to [phoneE164] (for example "+919876543210"). Results arrive in [onEvent] on the main thread. */
    fun sendCode(
        activity: Activity,
        phoneE164: String,
        resendToken: PhoneAuthProvider.ForceResendingToken?,
        onEvent: (PhoneEvent) -> Unit,
    ) {
        val options = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(phoneE164)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) =
                    onEvent(PhoneEvent.CodeSent(verificationId, token))

                override fun onVerificationCompleted(credential: PhoneAuthCredential) =
                    onEvent(PhoneEvent.AutoVerified(credential))

                override fun onVerificationFailed(e: FirebaseException) =
                    onEvent(PhoneEvent.Failed(e))
            })
        resendToken?.let { options.setForceResendingToken(it) }
        PhoneAuthProvider.verifyPhoneNumber(options.build())
    }

    fun credentialFor(verificationId: String, code: String): PhoneAuthCredential =
        PhoneAuthProvider.getCredential(verificationId, code)

    /**
     * Uses a verified phone number. If someone is already signed in (with Google or email)
     * the number is attached to that account; otherwise this logs in with the number alone.
     */
    suspend fun confirmPhone(credential: PhoneAuthCredential) {
        val current = auth.currentUser
        if (current != null && current.phoneNumber.isNullOrBlank()) {
            current.linkWithCredential(credential).await()
        } else {
            auth.signInWithCredential(credential).await()
        }
    }

    // ------------------------------------------------------------ Sign out

    suspend fun signOut(context: Context) {
        auth.signOut()
        // Also forget the Google account choice, so the account sheet shows next time.
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }
}

/**
 * Turns an error into a sentence for the screen.
 * Returns null when there's nothing to say, such as when the user closed the Google sheet.
 */
fun friendlyAuthMessage(e: Throwable): String? = when {
    e is GetCredentialCancellationException -> null
    e is NoCredentialException -> "No Google account on this phone. Add one in your phone's settings, then try again."
    e is GetCredentialException -> "Google sign-in didn't work. Try again."
    e is FirebaseAuthWeakPasswordException -> "Use a longer password: at least 6 characters."
    e is FirebaseAuthUserCollisionException ->
        if (e.errorCode == "ERROR_CREDENTIAL_ALREADY_IN_USE") "This number is already linked to another account."
        else "An account with this email already exists. Log in instead."
    e is FirebaseAuthInvalidUserException -> "No account found with that email."
    e is FirebaseAuthInvalidCredentialsException -> when (e.errorCode) {
        "ERROR_INVALID_VERIFICATION_CODE" -> "That code isn't right. Check the SMS and try again."
        "ERROR_SESSION_EXPIRED" -> "That code has expired. Tap resend for a new one."
        "ERROR_INVALID_PHONE_NUMBER" -> "That phone number doesn't look right."
        "ERROR_INVALID_EMAIL" -> "That email doesn't look right."
        else -> "Email or password is wrong."
    }
    e is FirebaseTooManyRequestsException -> "Too many attempts. Wait a few minutes and try again."
    e is FirebaseNetworkException -> "No internet connection. Check it and try again."
    e.message?.contains("region enabled", ignoreCase = true) == true ->
        "SMS to this country is blocked in Firebase. Allow it under Authentication > Settings > SMS region policy, or add this number as a test number."
    e.message?.contains("operation is not allowed", ignoreCase = true) == true ->
        "This sign-in method is turned off. Turn it on in Firebase under Authentication > Sign-in method."
    e.message?.contains("BILLING_NOT_ENABLED") == true ->
        "SMS codes need billing turned on in Firebase. Until then, use a number you added as a test number."
    else -> e.localizedMessage ?: "Something went wrong. Try again."
}
