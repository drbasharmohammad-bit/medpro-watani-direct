package sy.medpro.watani.ui.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Team 1 — shared Google sign-in (extracted verbatim from SignInGate so
 * the welcome screen, the profile screen and the activation prompt all
 * use the same flow). Sign-in is OPTIONAL everywhere now: it is offered
 * for activation and profile, never as an entry wall.
 *
 * Returns Result.success on a completed Firebase sign-in, or
 * Result.failure with an ARABIC user message otherwise (M14: raw
 * exception text is only logged, never shown). The Firebase sign-in
 * callback is bridged with suspendCancellableCoroutine; callers must
 * call from a coroutine scope.
 */
// Catch convention: T14 documented keep — last-line catch logs and returns Result.failure with a user-visible Arabic
// message; narrower credential types are handled separately in the same flow.
private const val FIREBASE_SIGN_IN_TIMEOUT_MS = 60_000L

@Suppress("TooGenericExceptionCaught")
private const val FIREBASE_SIGN_IN_TIMEOUT_MS = 60_000L

object GoogleSignInHelper {

    private const val SERVER_CLIENT_ID =
        "660952704333-8cdodgfk7prfj3sv70725fu6oq9h0mjr.apps.googleusercontent.com"

    @Suppress("TooGenericExceptionCaught")
    suspend fun signInWithGoogle(context: Context): Result<Unit> {
        return try {
            val credentialManager = CredentialManager.create(context)
            val googleIdOption = GetSignInWithGoogleOption.Builder(
                serverClientId = SERVER_CLIENT_ID
            ).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(context as Activity, request)
            val credential = result.credential
            if (credential is androidx.credentials.CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val authCredential =
                    com.google.firebase.auth.GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                // 1.2.116: مهلة لخطوة Firebase — مهمة لا تكتمل
                // لا تترك زر الدخول دوّاراً أبدياً.
                withTimeoutOrNull(FIREBASE_SIGN_IN_TIMEOUT_MS) {
                suspendCancellableCoroutine { continuation ->
                    FirebaseAuth.getInstance().signInWithCredential(authCredential)
                        .addOnCompleteListener { task ->
                            if (task.isSuccessful) {
                                if (continuation.isActive) continuation.resume(Result.success(Unit))
                            } else {
                                // Raw Firebase detail -> log only (M14).
                                android.util.Log.d(
                                    "GoogleSignInHelper",
                                    "firebase sign-in failed: ${task.exception}"
                                )
                                if (continuation.isActive) continuation.resume(
                                    Result.failure(
                                        Exception("تعذر تسجيل الدخول — أعد المحاولة.")
                                    )
                                )
                            }
                        }
                }
                } ?: Result.failure(
                    Exception("تأخر تسجيل الدخول — تحقق من الاتصال وحاول مجدداً.")
                )
            } else {
                Result.failure(Exception("نوع الاعتماد غير متوافق."))
            }
        } catch (e: androidx.credentials.exceptions.GetCredentialException) {
            android.util.Log.d("GoogleSignInHelper", "credential error: $e")
            // A user-cancelled picker reads as an exception too; keep the
            // message Arabic and neutral either way.
            Result.failure(Exception("تم إلغاء تسجيل الدخول أو حدث خطأ — أعد المحاولة."))
        } catch (e: Exception) {
            android.util.Log.d("GoogleSignInHelper", "sign-in error: $e")
            Result.failure(Exception("خطأ غير متوقع — أعد المحاولة."))
        }
    }
}
