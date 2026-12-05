package com.evansappstudio.doapp.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.evansappstudio.doapp.DoApp
import com.evansappstudio.doapp.R
import com.evansappstudio.doapp.photo.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.CoroutineContext

// Spec 19: photo on a reminder. Everything here uses the system Photo Picker and the system camera
// app, so Do never asks for camera or storage permission.

/** The store the screens read photos from. Null in screens that run without the app (some tests). */
@Composable
internal fun rememberPhotoStore(): PhotoStore? {
    val context = LocalContext.current
    return remember(context) { (context.applicationContext as? DoApp)?.container?.photos }
}

/**
 * Where photos are decoded. Off the main thread in the app; tests provide a context that runs the
 * decode inline, so it finishes inside Compose's idling instead of on a thread the test cannot wait on.
 */
internal val LocalPhotoDecodeContext = staticCompositionLocalOf<CoroutineContext> { Dispatchers.IO }

/** A decoded photo no bigger than [maxEdge] pixels on its long edge. Null while loading, or when the file is missing. */
@Composable
internal fun rememberPhotoBitmap(store: PhotoStore?, name: String?, maxEdge: Int): State<ImageBitmap?> {
    val decodeContext = LocalPhotoDecodeContext.current
    return produceState<ImageBitmap?>(initialValue = null, store, name, maxEdge, decodeContext) {
        value = if (store == null || name == null) {
            null
        } else {
            withContext(decodeContext) { store.thumbnail(name, maxEdge)?.asImageBitmap() }
        }
    }
}

/** The small square on a reminder card. Tap opens the full photo. Draws nothing when the file is missing. */
@Composable
fun PhotoThumb(name: String?, title: String, modifier: Modifier = Modifier, size: Int = 56) {
    if (name == null) return
    val store = rememberPhotoStore()
    val bitmap by rememberPhotoBitmap(store, name, maxEdge = size * 4)
    var open by rememberSaveable(name) { mutableStateOf(false) }
    val shown = bitmap ?: return
    val said = stringResource(R.string.photo_for, title)
    val openLabel = stringResource(R.string.photo_open_full)
    Image(
        bitmap = shown,
        contentDescription = said,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClickLabel = openLabel) { open = true },
    )
    if (open) PhotoViewer(name = name, title = title, onDismiss = { open = false })
}

/** The full photo over everything. Tap anywhere, or Close, to go back. */
@Composable
fun PhotoViewer(name: String, title: String, onDismiss: () -> Unit) {
    val store = rememberPhotoStore()
    val bitmap by rememberPhotoBitmap(store, name, maxEdge = 2048)
    val said = stringResource(R.string.photo_for, title)
    val close = stringResource(R.string.photo_view_close)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(role = Role.Button, onClickLabel = close, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            val shown = bitmap
            if (shown != null) {
                Image(
                    bitmap = shown,
                    contentDescription = said,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(stringResource(R.string.photo_missing), color = Color.White)
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).heightIn(min = DoLook.MinTouch),
            ) { Text(close, color = Color.White) }
        }
    }
}

/**
 * What the form needs to show and change the photo. [name] is the stored file now chosen;
 * [onChange] is told each time the person adds, replaces or removes it. Nothing is final until Save:
 * [initial] (the photo the reminder already had) is never deleted from here.
 */
class PhotoFormState(
    val store: PhotoStore,
    val name: String?,
    val initial: String?,
    val onChange: (String?) -> Unit,
)

/** The Photo block of Add and Edit: a thumbnail, Choose photo, Take photo, Remove photo. */
@Composable
fun PhotoSection(state: PhotoFormState, title: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.photo_failed)
    val noCamera = stringResource(R.string.photo_camera_missing)
    val canTakePhoto = remember(context) { cameraAppAvailable(context) }

    fun adopt(cleanup: () -> Unit = {}, open: () -> java.io.InputStream?) {
        busy = true
        scope.launch {
            val added = withContext(Dispatchers.IO) {
                try {
                    state.store.import(open)
                } finally {
                    cleanup()
                }
            }
            busy = false
            if (added == null) {
                Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
            } else {
                replaceWith(state, added)
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) adopt { context.contentResolver.openInputStream(uri) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val path = pendingCapture
        pendingCapture = null
        if (path != null) {
            val file = File(path)
            if (saved && file.isFile) {
                // The temp copy is removed as soon as it has been read.
                adopt(cleanup = { file.delete() }) { file.inputStream() }
            } else {
                file.delete()
            }
        }
    }

    val store = state.store
    val have = state.name
    val bitmap by rememberPhotoBitmap(store, have, maxEdge = 384)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FormSection(stringResource(R.string.photo_section))
        if (have != null) {
            val shown = bitmap
            if (shown != null) {
                var open by rememberSaveable(have) { mutableStateOf(false) }
                val said = stringResource(R.string.photo_for, title.ifBlank { stringResource(R.string.photo_section) })
                Image(
                    bitmap = shown,
                    contentDescription = said,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(120.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.photo_open_full)) { open = true },
                )
                if (open) PhotoViewer(name = have, title = title.ifBlank { said }, onDismiss = { open = false })
            } else {
                Text(
                    stringResource(R.string.photo_missing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DoLook.Secondary,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !busy,
                modifier = Modifier.weight(1f).heightIn(min = DoLook.MinTouch),
            ) { Text(stringResource(R.string.photo_choose), color = DoLook.Ink) }
            if (canTakePhoto) {
                OutlinedButton(
                    onClick = {
                        try {
                            val file = newCaptureFile(context)
                            pendingCapture = file.path
                            camera.launch(captureUri(context, file))
                        } catch (error: ActivityNotFoundException) {
                            pendingCapture = null
                            Toast.makeText(context, noCamera, Toast.LENGTH_SHORT).show()
                        } catch (error: Exception) {
                            pendingCapture = null
                            Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).heightIn(min = DoLook.MinTouch),
                ) { Text(stringResource(R.string.photo_take), color = DoLook.Ink) }
            }
        }
        if (busy) {
            Text(
                stringResource(R.string.photo_adding),
                style = MaterialTheme.typography.bodyMedium,
                color = DoLook.Secondary,
            )
        }
        if (have != null) {
            TextButton(
                onClick = { replaceWith(state, null) },
                modifier = Modifier.heightIn(min = DoLook.MinTouch),
            ) { Text(stringResource(R.string.photo_remove), color = DoLook.Ink) }
        }
    }
}

/** Swaps the photo. A photo added in this form and now replaced is deleted; the one the reminder came with stays until Save. */
private fun replaceWith(state: PhotoFormState, next: String?) {
    val old = state.name
    if (old != null && old != state.initial && old != next) state.store.delete(old)
    state.onChange(next)
}

/** True when some app can take a photo (Android 11 package visibility is declared in the manifest). */
private fun cameraAppAvailable(context: Context): Boolean {
    val intent = android.content.Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
    return intent.resolveActivity(context.packageManager) != null
}

/** A temp file for the camera app to write into. Lives in the cache and is deleted after it is read. */
private fun newCaptureFile(context: Context): File {
    val dir = File(context.cacheDir, "camera").also { it.mkdirs() }
    return File(dir, "capture-${UUID.randomUUID()}.jpg")
}

private fun captureUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, photoAuthority(context), file)

/** The FileProvider authority declared in the manifest. */
fun photoAuthority(context: Context): String = "${context.packageName}.photos"
