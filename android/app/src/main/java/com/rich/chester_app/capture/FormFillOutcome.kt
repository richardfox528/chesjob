package com.rich.chester_app.capture

import java.time.Instant

internal data class FormFillOutcome(
    val filled: List<Pair<String, String>>,
    val pending: List<String>,
    val cancelled: Boolean,
    val abortedAppChanged: Boolean = false,
)

internal fun formFillLogTimestamp(): String = Instant.now().toString()
