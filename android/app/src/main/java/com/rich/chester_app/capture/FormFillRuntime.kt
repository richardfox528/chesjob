package com.rich.chester_app.capture

internal object FormFillRuntime {
    @Volatile
    private var cancelRequested = false

    @Volatile
    var active: Boolean = false
        private set

    @Volatile
    var onCancel: (() -> Unit)? = null

    fun start() {
        cancelRequested = false
        active = true
    }

    fun cancel() {
        if (!active) return
        cancelRequested = true
        onCancel?.invoke()
    }

    fun isCancelled(): Boolean = cancelRequested

    fun finish() {
        active = false
        cancelRequested = false
        onCancel = null
    }
}
