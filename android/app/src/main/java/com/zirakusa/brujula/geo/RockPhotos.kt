package com.zirakusa.brujula.geo

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.zirakusa.brujula.data.Rock
import com.zirakusa.brujula.data.RockBook
import com.zirakusa.stonegeo.core.GeoTools
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Lends a photo to the phone's camera app, or a file to the app the person picks. Its own class, so it never clashes with another provider. */
class RockFiles : FileProvider() {
    companion object {
        fun uri(context: Context, file: File): Uri = getUriForFile(context, context.packageName + ".geology", file)
        fun share(context: Context, name: String, text: String, type: String) {
            val file = File(File(context.cacheDir, "geology").apply { mkdirs() }, name).apply { writeText(text) }
            val uri = uri(context, file)
            val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(name, uri)
            context.startActivity(Intent.createChooser(send, name))
        }
    }
}

/** What the engine saw in a photo. [guess]: whose photos it looks like and how sure (0..1); [known]: there was something to compare with. */
class RockLook(val bitmap: Bitmap, val texture: JSONObject, val known: Boolean, val guess: Pair<String, Double>?) {
    val grainPx = texture.getDouble("grain_px")
    val grainMm = if (texture.isNull("grain_mm")) null else texture.getDouble("grain_mm")
    /** The bands' direction in the photo; null when there are none to speak of. */
    val bands = texture.getDouble("banding_angle").takeIf { texture.getDouble("banding") > 0.35 }
    val contrast = texture.getDouble("contrast")
    val flags = texture.getJSONArray("flags").let { a -> List(a.length()) { a.getString(it) } }
}

/** Slow: never on the main thread. */
object RockPhotos {
    /** Named photos needed of a rock before it is compared, and of how many rocks (said in geo_no_rocks). */
    private const val MIN_PHOTOS = 3
    private const val MIN_ROCKS = 2
    private const val MAX_SIDE = 1600

    /** What to learn from: the photos the person named, of rocks with enough of them; null while there are too few. */
    fun lessons(rocks: List<Rock>): JSONObject? {
        val named = rocks.mapNotNull { r -> r.texture?.optJSONArray("features")?.let { f -> r.name.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.to(f) } }
        val labels = named.groupBy { it.first }.filter { it.value.size >= MIN_PHOTOS }.keys.sorted()
        if (labels.size < MIN_ROCKS) return null
        val examples = JSONArray()
        named.forEachIndexed { i, (name, features) -> labels.indexOf(name).takeIf { it >= 0 }?.let { examples.put(JSONObject().put("features", features).put("label", it).put("group", i)) } }
        return JSONObject().put("labels", JSONArray(labels)).put("source", "own photos").put("examples", examples)
    }
    fun model(book: RockBook): String? = lessons(book.rocks())?.let { GeoTools.train(it) }

    /** [side]: what the photo's short side measures, in millimetres; «» without scale. */
    fun look(file: File, side: String, model: String?): RockLook {
        val b = decode(file)
        val bytes = ByteArray(b.rowBytes * b.height)
        b.copyPixelsToBuffer(ByteBuffer.wrap(bytes))
        val out = GeoTools.photo(bytes, b.width, b.height, b.rowBytes, millimetres(side)?.div(min(b.width, b.height)) ?: 0.0, model.orEmpty())
        val guess = out.optJSONObject("guess")?.takeIf { !it.isNull("label") }?.let { it.getString("label") to it.getJSONArray("ranking").getJSONArray(0).getDouble(1) }
        return RockLook(b, out.getJSONObject("texture"), model != null, guess)
    }
    fun millimetres(text: String) = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

    /** Always ARGB_8888, which the engine reads as red, green, blue, alpha. */
    private fun decode(file: File): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val k = MAX_SIDE.toDouble() / max(info.size.width, info.size.height)
            if (k < 1) d.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt())
        }.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        var k = 1
        while (max(o.outWidth, o.outHeight) / k > MAX_SIDE) k *= 2
        return checkNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = k; inPreferredConfig = Bitmap.Config.ARGB_8888 }))
    }
}
