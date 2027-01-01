package com.rich.chester_app.data

import org.json.JSONArray

internal fun JSONArray?.toNonBlankStringList(): List<String> {
    if (this == null) return emptyList()
    return List(length()) { index -> optString(index).trim() }
        .filter(String::isNotEmpty)
}
