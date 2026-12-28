package com.zirakusa.brujula.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zirakusa.brujula.R
import com.zirakusa.brujula.geo.GeoDesk
import com.zirakusa.brujula.geo.RockFiles
import com.zirakusa.brujula.geo.RockLook
import com.zirakusa.brujula.geo.RockPhotos
import com.zirakusa.brujula.ui.theme.CompassColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the person writes about a photo. */
data class PhotoNote(val side: String = "", val name: String = "", val notes: String = "")
class PhotoActions(val take: () -> Unit = {}, val write: (PhotoNote) -> Unit = {}, val save: () -> Unit = {}, val discard: () -> Unit = {})

/** «Roca»: a photo from the phone's own camera app (this one needs no camera permission), measured on the phone. */
@Composable fun ColumnScope.GeoPhoto(desk: GeoDesk) {
    val context = LocalContext.current
    // Android may close the app while the camera is open: the file's name survives.
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var side by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var look by remember { mutableStateOf<RockLook?>(null) }
    var failed by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<String?>(null) }
    var model by remember { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val taken = pending; pending = null
        if (taken != null) { if (ok) { photo = taken; saved = null } else desk.book.photo(taken).delete() }
    }
    LaunchedEffect(desk.revision) { model = withContext(Dispatchers.Default) { runCatching { RockPhotos.model(desk.book) }.getOrNull() } }
    LaunchedEffect(photo, side, model) {
        val file = photo
        look = if (file == null) null else withContext(Dispatchers.Default) { runCatching { RockPhotos.look(desk.book.photo(file), side, model) }.getOrNull() }
        if (file != null) failed = look == null
    }
    PhotoContent(look, PhotoNote(side, name, notes), failed, saved, PhotoActions(
        take = {
            desk.book.photos.mkdirs(); desk.book.sweep(but = null)
            photo = null; failed = false
            val file = "R-${System.currentTimeMillis()}.jpg"
            pending = file
            runCatching { camera.launch(RockFiles.uri(context, desk.book.photo(file))) }.onFailure { pending = null; failed = true }
        },
        write = { side = it.side; name = it.name; notes = it.notes },
        save = { val file = photo; val l = look; if (file != null && l != null) { saved = desk.savePhoto(file, l.texture, name, notes); photo = null; notes = "" } },
        discard = { photo?.let { desk.book.photo(it).delete() }; photo = null }))
}

@Composable fun ColumnScope.PhotoContent(look: RockLook?, note: PhotoNote, failed: Boolean, saved: String?, actions: PhotoActions) = GeoPage {
    Panel {
        Head(stringResource(R.string.geo_rock_title))
        Soft(stringResource(R.string.geo_rock_help))
        Pill(stringResource(R.string.geo_take_photo), strong = look == null, onClick = actions.take)
        if (failed) Text(stringResource(R.string.geo_photo_failed), color = CompassColors.Danger, fontSize = 15.sp)
        saved?.let { Text(stringResource(R.string.geo_saved, it), color = CompassColors.Guide, fontSize = 15.sp) }
    }
    if (look == null) return@GeoPage
    Image(look.bitmap.asImageBitmap(), null, Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop)
    Panel {
        val guess = look.guess
        Text(when {
            guess != null -> stringResource(R.string.geo_looks_like, guess.first, number(guess.second * 100, "%.0f"))
            look.known -> stringResource(R.string.geo_unknown_rock)
            else -> stringResource(R.string.geo_no_rocks)
        }, fontSize = 16.sp)
        Soft(look.grainMm?.let { stringResource(R.string.geo_grain_mm, number(it, "%.2f")) } ?: stringResource(R.string.geo_grain_px, number(look.grainPx, "%.0f")))
        Soft(look.bands?.let { stringResource(R.string.geo_bands, number(it, "%.0f")) } ?: stringResource(R.string.geo_no_bands))
        Soft(stringResource(R.string.geo_contrast, number(look.contrast * 100, "%.0f")))
        look.flags.forEach { key -> photoFlag(key)?.let { Text("• " + stringResource(it), color = CompassColors.Pending, fontSize = 14.sp) } }
    }
    OutlinedTextField(note.side, { t -> actions.write(note.copy(side = t.filter { it.isDigit() || it == '.' || it == ',' }.take(7))) }, Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.geo_scale)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    OutlinedTextField(note.name, { actions.write(note.copy(name = it.take(NAME))) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.geo_rock_name)) }, singleLine = true)
    OutlinedTextField(note.notes, { actions.write(note.copy(notes = it.take(GeoDesk.MAX_NOTES))) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.geo_notes)) })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(stringResource(R.string.save), strong = true, onClick = actions.save)
        Pill(stringResource(R.string.geo_discard), onClick = actions.discard)
    }
}

private fun photoFlag(key: String): Int? = when (key) {
    "blurry" -> R.string.geo_photo_blurry; "too_dark" -> R.string.geo_photo_dark; "too_bright" -> R.string.geo_photo_bright; "too_small" -> R.string.geo_photo_small
    else -> null
}
