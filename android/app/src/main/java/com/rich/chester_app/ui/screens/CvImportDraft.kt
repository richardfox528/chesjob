package com.rich.chester_app.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.rich.chester_app.data.CvImportRequest

internal data class CvImportDraft(
    val id: String,
    val uri: Uri,
    val fileName: String,
) {
    fun toRequest(roleId: String): CvImportRequest = CvImportRequest(
        uri = uri,
        fileName = fileName,
        role = roleId,
    )
}

internal fun resolveCvFileName(context: Context, uri: Uri): String {
    val queried = try {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)?.trim()?.takeIf(String::isNotEmpty)
            } else {
                null
            }
        }
    } catch (_: Exception) {
        null
    }
    return queried
        ?: uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.takeIf(String::isNotBlank)
        ?: uri.toString()
}
