package com.rich.chester_app.data

import java.io.EOFException

private val staleConnectionMarkers = listOf(
    "broken pipe",
    "connection reset",
    "connection closed",
    "connection aborted",
    "software caused connection abort",
    "unexpected end of stream",
    "stream was reset",
    "unexpected eof",
)

internal fun String.looksLikeStaleConnectionFailure(): Boolean {
    val text = lowercase()
    return staleConnectionMarkers.any(text::contains)
}

internal fun Throwable.isStaleConnectionFailure(): Boolean =
    this is EOFException ||
        message.orEmpty().looksLikeStaleConnectionFailure() ||
        cause?.isStaleConnectionFailure() == true
