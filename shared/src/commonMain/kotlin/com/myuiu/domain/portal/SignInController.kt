package com.myuiu.domain.portal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Drives the "Signing in…" screen.
 *
 * The page is hidden behind the overlay while the login script fills and submits the
 * saved login, and shown as soon as a non-login page (the portal's home) appears.
 * A wrong saved password shows the login page with an explanation instead of looping.
 */
class SignInController(autoSignIn: Boolean, hasCredentials: Boolean) {

    enum class Phase { Idle, SigningIn, Done, Failed }

    enum class Failure {
        /** The portal showed its login page again: the saved password was rejected. */
        WRONG_PASSWORD,

        /** The form never went away (e.g. a "verify you're human" check didn't finish). */
        NOT_FINISHED,
    }

    var phase by mutableStateOf(if (autoSignIn && hasCredentials) Phase.SigningIn else Phase.Idle)
        private set

    /** True once the saved login was submitted automatically in this visit. */
    var submitted = false
        private set

    var failure by mutableStateOf<Failure?>(null)
        private set

    val overlayVisible: Boolean get() = phase == Phase.SigningIn

    /** Whether the next login page may be submitted automatically. */
    val mayAutoSubmit: Boolean get() = phase == Phase.SigningIn && !submitted

    fun onLoginPage() {
        // The login page came back after we submitted: the saved password was rejected.
        if (phase == Phase.SigningIn && submitted) fail(Failure.WRONG_PASSWORD)
    }

    fun onAutoSubmitted() {
        submitted = true
    }

    fun onNotLoginPage() {
        if (phase == Phase.SigningIn) phase = Phase.Done
    }

    fun onStuck() {
        if (phase == Phase.SigningIn) fail(Failure.NOT_FINISHED)
    }

    private fun fail(reason: Failure) {
        failure = reason
        phase = Phase.Failed
    }

    /** Safety net so a slow or unusual page never leaves the user staring at the overlay. */
    fun onTimeout() {
        if (phase == Phase.SigningIn) phase = Phase.Done
    }

    /** The page failed to load; show it (and its error) instead of the overlay. */
    fun onLoadError() {
        if (phase == Phase.SigningIn) phase = Phase.Done
    }

    fun dismissFailure() {
        if (phase == Phase.Failed) phase = Phase.Idle
    }

    companion object {
        const val TIMEOUT_MILLIS = 25_000L
    }
}
