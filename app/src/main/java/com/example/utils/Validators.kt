package com.example.utils

/**
 * Reusable validation utilities for user inputs, credentials, and Firestore rule bounds.
 */
object Validators {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val UPPERCASE_REGEX = Regex(".*[A-Z].*")
    private val DIGIT_REGEX = Regex(".*\\d.*")

    const val MAX_DISPLAY_NAME_LEN = 60
    const val MAX_BIO_LEN = 200
    const val MAX_TITLE_LEN = 140
    const val MAX_BODY_LEN = 2000
    const val MAX_NOTE_LEN = 500
    const val MAX_TAGS_COUNT = 5

    data class ValidationResult(
        val isValid: Boolean,
        val errorMessage: String? = null
    ) {
        companion object {
            fun ok() = ValidationResult(true, null)
            fun error(message: String) = ValidationResult(false, message)
        }
    }

    fun validateEmail(email: String): ValidationResult {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> ValidationResult.error("Email address is required.")
            trimmed.length > 120 -> ValidationResult.error("Email must be 120 characters or fewer.")
            !EMAIL_REGEX.matches(trimmed) -> ValidationResult.error("Please enter a valid email address.")
            else -> ValidationResult.ok()
        }
    }

    fun validatePassword(password: String): ValidationResult = when {
        password.length < 8 -> ValidationResult.error("Password must be at least 8 characters.")
        !UPPERCASE_REGEX.matches(password) -> ValidationResult.error("Password must contain an uppercase letter.")
        !DIGIT_REGEX.matches(password) -> ValidationResult.error("Password must contain at least one number.")
        else -> ValidationResult.ok()
    }

    fun validateConfirmPassword(password: String, confirmPassword: String): ValidationResult =
        if (password == confirmPassword && confirmPassword.isNotEmpty()) {
            ValidationResult.ok()
        } else {
            ValidationResult.error("Passwords do not match.")
        }

    fun validateDisplayName(name: String): ValidationResult {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> ValidationResult.error("Display name cannot be empty.")
            trimmed.length > MAX_DISPLAY_NAME_LEN ->
                ValidationResult.error("Display name must be $MAX_DISPLAY_NAME_LEN characters or fewer.")
            else -> ValidationResult.ok()
        }
    }

    fun validateBio(bio: String): ValidationResult =
        if (bio.trim().length > MAX_BIO_LEN) {
            ValidationResult.error("Bio must be $MAX_BIO_LEN characters or fewer.")
        } else {
            ValidationResult.ok()
        }

    fun validatePostTitle(title: String): ValidationResult {
        val trimmed = title.trim()
        return when {
            trimmed.isEmpty() -> ValidationResult.error("Title is required.")
            trimmed.length > MAX_TITLE_LEN ->
                ValidationResult.error("Title must be $MAX_TITLE_LEN characters or fewer.")
            else -> ValidationResult.ok()
        }
    }

    fun validatePostBody(body: String): ValidationResult {
        val trimmed = body.trim()
        return when {
            trimmed.isEmpty() -> ValidationResult.error("Content body is required.")
            trimmed.length > MAX_BODY_LEN ->
                ValidationResult.error("Body must be $MAX_BODY_LEN characters or fewer.")
            else -> ValidationResult.ok()
        }
    }

    fun validateNote(note: String): ValidationResult =
        if (note.trim().length > MAX_NOTE_LEN) {
            ValidationResult.error("Personal note must be $MAX_NOTE_LEN characters or fewer.")
        } else {
            ValidationResult.ok()
        }

    fun parseAndValidateTags(rawInput: String): List<String> =
        rawInput.split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_TAGS_COUNT)
}
