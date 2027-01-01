package com.rich.chester_app.ui.screens

import java.util.Locale

internal fun searchProviderDisplayName(provider: String): String =
    when (provider.lowercase(Locale.ROOT)) {
        "remotive" -> "Remotive"
        "arbeitnow" -> "Arbeitnow"
        "remoteok" -> "Remote OK"
        "himalayas" -> "Himalayas"
        "jobicy" -> "Jobicy"
        "getonbrd" -> "Get on Board"
        "adzuna" -> "Adzuna"
        else -> provider.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
        }
    }
