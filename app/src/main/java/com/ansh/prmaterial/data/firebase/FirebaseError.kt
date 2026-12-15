package com.ansh.prmaterial.data.firebase

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException

class AppError(val userMessage: String, cause: Throwable? = null) : Exception(userMessage, cause)

fun Throwable.toAppError(): AppError = when (this) {
    is AppError -> this
    is FirebaseAuthException -> AppError(
        when (errorCode) {
            "ERROR_INVALID_EMAIL" -> "Enter a valid email address."
            "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" -> "Email or password is incorrect."
            "ERROR_USER_NOT_FOUND" -> "No account exists for this email."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "An account already exists for this email."
            "ERROR_WEAK_PASSWORD" -> "Choose a stronger password."
            else -> "Authentication failed. Please try again."
        }, this
    )
    is FirebaseFirestoreException -> AppError(
        when (code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> "You do not have access to this information."
            FirebaseFirestoreException.Code.UNAVAILABLE -> "You appear to be offline. Check your connection and retry."
            else -> "We couldn't save your changes. Please try again."
        }, this
    )
    is FirebaseNetworkException -> AppError("You appear to be offline. Check your connection and retry.", this)
    else -> AppError("Something went wrong. Please try again.", this)
}
