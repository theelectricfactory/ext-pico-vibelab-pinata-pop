package com.pico.theelectricfactory.vibelab.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import com.pico.theelectricfactory.vibelab.R
import java.util.concurrent.ConcurrentHashMap

/**
 * Every bitmap the panels show, decoded once and kept. With `painterResource` each one was decoded
 * on the main thread the first time a panel showed it; the party card shows a dozen at once, so
 * opening it the first time would drop frames. [preload] decodes them all off the
 * main thread at app start and hands each to the GPU ahead of its first draw.
 */
object PanelImages {
    private val cache = ConcurrentHashMap<Int, ImageBitmap>()

    /** All of `res/drawable-nodpi`: the icons and the six piñatas. */
    private val ALL =
        listOf(
            R.drawable.ic_candy, R.drawable.ic_clock, R.drawable.ic_coin, R.drawable.ic_flame,
            R.drawable.ic_golden_candy, R.drawable.ic_lock, R.drawable.ic_pause, R.drawable.ic_popper,
            R.drawable.ic_rainbow_star, R.drawable.ic_spider, R.drawable.ic_sprout, R.drawable.ic_star_empty,
            R.drawable.ic_star_filled, R.drawable.ic_whoopee,
            R.drawable.pinata_crown, R.drawable.pinata_cupcake, R.drawable.pinata_donkey,
            R.drawable.pinata_donut, R.drawable.pinata_heart, R.drawable.pinata_star,
        )

    /** Decodes every image on a background thread. Safe to call more than once. */
    fun preload(context: Context) {
        val app = context.applicationContext
        Thread({ ALL.forEach { get(app, it) } }, "PanelImages").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    /** The image, decoded now if [preload] has not reached it yet. */
    fun get(context: Context, @DrawableRes id: Int): ImageBitmap =
        cache.getOrPut(id) {
            val bitmap = BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false })
            bitmap.prepareToDraw()
            bitmap.asImageBitmap()
        }
}

/** A panel image from [PanelImages], in place of `painterResource`. */
@Composable
fun panelPainter(@DrawableRes id: Int): Painter {
    val context = LocalContext.current
    return remember(id) { BitmapPainter(PanelImages.get(context, id)) }
}
