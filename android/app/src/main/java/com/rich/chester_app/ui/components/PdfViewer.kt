package com.rich.chester_app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rich.chester_app.R
import com.rich.chester_app.data.PdfSecurityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed interface PdfSource {
    val key: String

    suspend fun loadBytes(context: Context): ByteArray?

    data class LocalFile(val file: File) : PdfSource {
        override val key: String
            get() = "file:${file.absolutePath}:${file.lastModified()}:${file.length()}"

        override suspend fun loadBytes(context: Context): ByteArray? =
            withContext(Dispatchers.IO) {
                if (!file.isFile) return@withContext null
                file.inputStream().use { PdfSecurityValidator.readLimited(it) }
            }
    }

    data class ContentUri(val uri: Uri) : PdfSource {
        override val key: String
            get() = "uri:$uri"

        override suspend fun loadBytes(context: Context): ByteArray? =
            withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use {
                    PdfSecurityValidator.readLimited(it)
                }
            }
    }
}

private sealed interface PdfBytesState {
    data object Loading : PdfBytesState
    data object Unavailable : PdfBytesState
    data class Loaded(val bytes: ByteArray) : PdfBytesState {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false

            other as Loaded

            return bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int {
            return bytes.contentHashCode()
        }
    }
}

private sealed interface PdfPreviewState {
    data object Loading : PdfPreviewState
    data object Unavailable : PdfPreviewState
    data class Ready(val preview: PdfPreviewData) : PdfPreviewState
}

@Composable
fun PdfThumbnailCard(
    source: PdfSource,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 84.dp,
    height: Dp = 112.dp,
) {
    val context = LocalContext.current
    var state by remember(source.key) {
        mutableStateOf<PdfPreviewState>(PdfPreviewState.Loading)
    }
    LaunchedEffect(source.key) {
        state = PdfPreviewState.Loading
        val bytes = loadValidatedPdfBytes(context, source)
        if (bytes == null) {
            state = PdfPreviewState.Unavailable
            return@LaunchedEffect
        }
        val preview = renderPdfPreview(context, bytes, PDF_PREVIEW_WIDTH_PX)
        state = if (preview != null) {
            PdfPreviewState.Ready(preview)
        } else {
            PdfPreviewState.Unavailable
        }
    }
    Card(
        modifier = modifier
            .width(width)
            .height(height)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (val current = state) {
                PdfPreviewState.Loading -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
                PdfPreviewState.Unavailable -> Icon(
                    imageVector = Icons.Filled.PictureAsPdf,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
                is PdfPreviewState.Ready -> Image(
                    bitmap = current.preview.thumbnail.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
fun PdfViewerDialog(
    title: String,
    source: PdfSource,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var pageIndex by remember(source.key) { mutableIntStateOf(0) }
    var pageCount by remember(source.key) { mutableIntStateOf(0) }
    var bitmap by remember(source.key) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(source.key) { mutableStateOf(true) }
    var failed by remember(source.key) { mutableStateOf(false) }

    val bytesState by produceState<PdfBytesState>(
        initialValue = PdfBytesState.Loading,
        key1 = source.key,
    ) {
        val bytes = loadValidatedPdfBytes(context, source)
        value = if (bytes != null) {
            PdfBytesState.Loaded(bytes)
        } else {
            PdfBytesState.Unavailable
        }
    }

    LaunchedEffect(bytesState, pageIndex) {
        when (val current = bytesState) {
            PdfBytesState.Loading -> {
                loading = true
                failed = false
            }
            PdfBytesState.Unavailable -> {
                loading = false
                failed = true
                bitmap = null
            }
            is PdfBytesState.Loaded -> {
                loading = true
                failed = false
                val rendered = renderPdfPageBitmap(
                    context = context,
                    bytes = current.bytes,
                    pageIndex = pageIndex,
                )
                if (rendered != null) {
                    pageCount = rendered.pageCount
                    bitmap = rendered.bitmap
                } else {
                    bitmap = null
                    failed = true
                }
                loading = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cv_viewer_close),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        loading -> CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                        )
                        failed -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PictureAsPdf,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = stringResource(R.string.cv_viewer_error),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        bitmap != null -> ZoomablePdfPage(
                            bitmap = bitmap!!,
                            description = stringResource(
                                R.string.cv_viewer_page,
                                pageIndex + 1,
                                pageCount,
                            ),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { if (pageIndex > 0) pageIndex-- },
                        enabled = pageIndex > 0 && !loading,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChevronLeft,
                            contentDescription = stringResource(
                                R.string.cv_viewer_previous,
                            ),
                        )
                    }
                    Text(
                        text = if (pageCount > 0) {
                            stringResource(
                                R.string.cv_viewer_page,
                                (pageIndex + 1).coerceAtMost(pageCount),
                                pageCount,
                            )
                        } else {
                            ""
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(
                        onClick = { if (pageIndex + 1 < pageCount) pageIndex++ },
                        enabled = pageIndex + 1 < pageCount && !loading,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = stringResource(
                                R.string.cv_viewer_next,
                            ),
                        )
                    }
                }
                if (!failed && bitmap != null) {
                    Text(
                        text = stringResource(R.string.cv_viewer_hint),
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomablePdfPage(
    bitmap: Bitmap,
    description: String,
    modifier: Modifier = Modifier,
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var containerSize by remember(bitmap) { mutableStateOf(IntSize.Zero) }
    val transformState = rememberTransformableState { _, zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
        scale = nextScale
        offset = if (nextScale > 1f) {
            val maxX = containerSize.width * (nextScale - 1f) / 2f
            val maxY = containerSize.height * (nextScale - 1f) / 2f
            Offset(
                x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                y = (offset.y + panChange.y).coerceIn(-maxY, maxY),
            )
        } else {
            Offset.Zero
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(bitmap) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = if (scale > 1f) 1f else 2.2f
                        offset = Offset.Zero
                    },
                )
            }
            .transformable(state = transformState),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
