package com.example.utils

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException

/**
 * Maps Firebase Auth and Jetpack Credential Manager exceptions to clear, user-friendly copy.
 */
object AuthErrorMapper {
    fun map(throwable: Throwable): String = when (throwable) {
        is GetCredentialCancellationException ->
            "Sign-in was cancelled. Tap Sign in with Google when you are ready."
        is NoCredentialException ->
            "No Google account is available on this device. Add a Google account in device settings or try again."
        is GetCredentialException ->
            throwable.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                ?: "Unable to retrieve Google credentials. Please try again."
        is FirebaseNetworkException ->
            "Network unavailable. Check your internet connection and try again."
        is FirebaseAuthException -> mapFirebaseAuthCode(throwable.errorCode)
        else -> throwable.localizedMessage ?: "Authentication failed. Please try again."
    }

    fun mapFirebaseAuthCode(code: String): String = when (code) {
        "ERROR_EMAIL_ALREADY_IN_USE", "auth/email-already-in-use" ->
            "An account already exists with this email address."
        "ERROR_INVALID_EMAIL", "auth/invalid-email" ->
            "The email address is badly formatted."
        "ERROR_USER_DISABLED", "auth/user-disabled" ->
            "This account has been disabled. Contact support for help."
        "ERROR_USER_NOT_FOUND", "auth/user-not-found" ->
            "No account found for this credential."
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "auth/invalid-credential" ->
            "Your credentials could not be verified. Please sign in again."
        "ERROR_TOO_MANY_REQUESTS", "auth/too-many-requests" ->
            "Too many attempts. Please wait a moment and try again."
        "ERROR_NETWORK_REQUEST_FAILED", "auth/network-request-failed" ->
            "Network error while contacting authentication servers."
        else -> "Authentication error ($code). Please try again."
    }
}
