package com.kitsuneeesan.ruju

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import java.io.File
import org.json.JSONArray

/** A card background: a flat color, a picture shared with the Quran widget, or (both null) the user's photo. */
private class Backdrop(val name: Int, val color: Color? = null, val picture: Int? = null, val ink: Color = Color.White)

private val PHOTO_BACKDROP = Backdrop(R.string.bg_photo)

private val BACKDROPS = listOf(
    PHOTO_BACKDROP,
    Backdrop(R.string.share_look_night, color = RujuColors.surface, ink = RujuColors.onBg),
    Backdrop(R.string.share_look_paper, color = Color(0xFFF5F7FB), ink = Color(0xFF182236)),
    Backdrop(R.string.share_look_sand, color = Color(0xFFF4EBD7), ink = Color(0xFF2B2416)),
) + QuranBackground.PRESETS.values.map { (picture, name) -> Backdrop(name, picture = picture) }

private val INKS = listOf(
    R.string.share_ink_white to Color.White,
    R.string.share_ink_dark to Color(0xFF182236),
    R.string.share_ink_blue to RujuColors.accent,
    R.string.share_ink_gold to RujuColors.gold,
    R.string.share_ink_brown to Color(0xFF795A20),
    R.string.share_ink_mint to RujuColors.success,
)

/** An Arabic face with the Latin one that goes with it; [scale] evens out how large each face draws. */
private class CardFont(val name: String, val arabic: FontFamily, val latin: FontFamily = FontFamily.Default, val scale: Float = 1f)

private val FONTS = listOf(
    CardFont("Default", FontFamily.Default),
    CardFont("Amiri", FontFamily(Font(R.font.amiri_quran)), FontFamily.Serif),
    CardFont("Scheherazade", FontFamily(Font(R.font.scheherazade)), scale = 1.1f),
    CardFont("Lateef", FontFamily(Font(R.font.lateef)), scale = 1.3f),
)

/** The photo is kept like a widget's background photo, under an id no widget can have. */
private const val SHARE_PHOTO = -1

/** The most verses on one picture; more would make it unreadably tall. */
private const val MAX_VERSES = 10

/** Preview of one or more verses as a picture, with a choice of background, text color and font, and the system share sheet. */
@Composable
fun ShareVerseDialog(surahName: String, surah: Int, ayah: Int, ayat: JSONArray, lang: Quran.Lang, onDismiss: () -> Unit) {
    var from by remember { mutableIntStateOf(ayah) }
    var to by remember { mutableIntStateOf(ayah) }
    val verses = (from..to).map { it to ayat.getJSONObject(it - 1) }
    val single = from == to
    // With more than one verse, each carries its number so they can be told apart.
    val arabic = verses.joinToString(" ") { (n, v) ->
        val words = v.getJSONArray("w")
        val text = List(words.length()) { words.getJSONArray(it).getString(0) }.joinToString(" ")
        if (single) text else "$text \uFD3F${arabicDigits(n)}\uFD3E"
    }
    val translation = verses.joinToString("\n") { (n, v) -> if (single) Quran.translation(v, lang) else "($n) ${Quran.translation(v, lang)}" }
    val reference = if (single) "$surah:$from" else "$surah:$from-$to"
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var back by remember { mutableStateOf(BACKDROPS[1]) }
    var ink by remember { mutableStateOf(BACKDROPS[1].ink) }
    var font by remember { mutableStateOf(FONTS[1]) }
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    var textSize by remember { mutableFloatStateOf(1f) }
    val c = MaterialTheme.colorScheme
    fun choose(b: Backdrop) { back = b; ink = b.ink }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    QuranBackground.savePhoto(context, SHARE_PHOTO, uri)
                    BitmapFactory.decodeFile(QuranBackground.photoFile(context, SHARE_PHOTO).path)!!.asImageBitmap()
                }.getOrNull()
            }
            if (loaded == null) Toast.makeText(context, R.string.bg_photo_failed, Toast.LENGTH_SHORT).show()
            else { photo = loaded; choose(PHOTO_BACKDROP) }
        }
    }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.padding(16.dp).widthIn(max = 420.dp).clip(RoundedCornerShape(28.dp)).background(c.surfaceContainerHigh).padding(16.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        // Recorded inside the clip: the shared picture is a plain rectangle, without see-through corners.
                        .drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                        .background(back.color ?: RujuColors.bg),
                    Alignment.Center,
                ) {
                    if (back.color == null) {
                        val picture = back.picture
                        val shot = photo
                        if (picture != null) Image(painterResource(picture), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                        else if (shot != null) Image(shot, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .35f)))
                    }
                    Column(Modifier.fillMaxWidth().heightIn(min = 320.dp).padding(24.dp), verticalArrangement = Arrangement.Center) {
                        Text("$surahName · $reference", fontSize = 13.sp, fontFamily = font.latin, fontWeight = FontWeight.SemiBold, color = ink)
                        Text(
                            arabic,
                            Modifier.fillMaxWidth().padding(top = 20.dp),
                            style = TextStyle(textDirection = TextDirection.Rtl),
                            fontFamily = font.arabic, fontSize = 26.sp * font.scale * textSize, lineHeight = 54.sp * font.scale * textSize,
                            textAlign = TextAlign.Center, color = ink,
                        )
                        Text(
                            translation,
                            Modifier.fillMaxWidth().padding(top = 16.dp),
                            fontFamily = font.latin, fontSize = 14.sp * textSize, lineHeight = 21.sp * textSize, textAlign = TextAlign.Center, color = ink.copy(alpha = .85f),
                        )
                        Image(
                            painterResource(R.drawable.ruju_calligraphy), "Ruju",
                            Modifier.align(Alignment.End).padding(top = 20.dp).size(34.dp, 17.dp),
                            colorFilter = ColorFilter.tint(ink.copy(alpha = .7f)),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                VerseStepper(R.string.share_from, from, maxOf(1, to - MAX_VERSES + 1)..to) { from = it }
                VerseStepper(R.string.share_to, to, from..minOf(ayat.length(), from + MAX_VERSES - 1)) { to = it }
            }
            PickerRow(R.string.share_pick_background) {
                BACKDROPS.forEach { b ->
                    Swatch(stringResource(b.name), b === back, { if (b === PHOTO_BACKDROP) pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) else choose(b) }) {
                        val picture = b.picture
                        val shot = photo
                        when {
                            b.color != null -> Box(Modifier.fillMaxSize().background(b.color))
                            picture != null -> Image(painterResource(picture), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            shot != null -> Image(shot, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else -> Text("+", color = c.onSurface, fontSize = 18.sp)
                        }
                    }
                }
            }
            PickerRow(R.string.share_pick_ink) {
                INKS.forEach { (name, color) -> Swatch(stringResource(name), color == ink, { ink = color }) { Box(Modifier.fillMaxSize().background(color)) } }
            }
            val sizeLabel = stringResource(R.string.share_pick_size)
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(sizeLabel, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                Slider(textSize, { textSize = it }, Modifier.weight(1f).semantics { contentDescription = sizeLabel }, valueRange = 0.7f..1.6f, colors = SliderDefaults.colors(inactiveTrackColor = c.outline))
            }
            PickerRow(R.string.share_pick_font) {
                FONTS.forEach { f ->
                    Box(
                        Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(1.dp, if (f === font) c.primary else c.outline, RoundedCornerShape(20.dp))
                            .clickable { font = f }
                            .padding(horizontal = 14.dp),
                        Alignment.Center,
                    ) { Text(f.name, fontFamily = f.arabic, fontSize = 14.sp, color = if (f === font) c.primary else c.onSurfaceVariant, maxLines = 1) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onDismiss) { Text(stringResource(R.string.audio_cancel)) }
                Button({
                    scope.launch {
                        val picture = layer.toImageBitmap().asAndroidBitmap()
                        shareImage(context, picture, "$surahName $reference")
                        onDismiss()
                    }
                }) { Text(stringResource(R.string.share_verse)) }
            }
        }
    }
}

/** A verse number stepped with − and +, kept inside [range]. */
@Composable
private fun VerseStepper(label: Int, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val name = stringResource(label)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ onChange(value - 1) }, Modifier.width(40.dp).semantics { contentDescription = "$name −" }, contentPadding = PaddingValues(0.dp), enabled = value > range.first) { Text("−", fontSize = 20.sp) }
            Text("$value", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            TextButton({ onChange(value + 1) }, Modifier.width(40.dp).semantics { contentDescription = "$name +" }, contentPadding = PaddingValues(0.dp), enabled = value < range.last) { Text("+", fontSize = 20.sp) }
    }
}

@Composable
private fun PickerRow(label: Int, content: @Composable () -> Unit) {
    Text(stringResource(label), Modifier.padding(top = 10.dp, bottom = 2.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) { content() }
}

/** A round choice with a 44dp touch target; the chosen one is ringed. */
@Composable
private fun Swatch(label: String, chosen: Boolean, onClick: () -> Unit, fill: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label; selected = chosen }, Alignment.Center) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).border(if (chosen) 2.dp else 1.dp, if (chosen) c.primary else c.outline, CircleShape).padding(if (chosen) 3.dp else 0.dp).clip(CircleShape),
            Alignment.Center,
        ) { fill() }
    }
}

private suspend fun shareImage(c: Context, picture: Bitmap, title: String) {
    val file = withContext(Dispatchers.IO) {
        File(c.cacheDir, "share").apply { mkdirs() }.resolve("ayah.png").also { f ->
            f.outputStream().use { picture.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    val uri = FileProvider.getUriForFile(c, "${c.packageName}.share", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(title, uri)  // lets the share sheet show a thumbnail
    c.startActivity(Intent.createChooser(send, title))
}
