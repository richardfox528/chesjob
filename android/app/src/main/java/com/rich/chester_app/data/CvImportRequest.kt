package com.rich.chester_app.data

import android.net.Uri

data class CvImportRequest(
    val uri: Uri,
    val fileName: String,
    val role: String,
)
