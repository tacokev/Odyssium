package com.skintclub.odyssey.ui.player

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint

/*
 * Metrolist's "Liquid" player background (GPL-3.0): three copies of the cover, slowly rotating
 * over each other, saturated, darkened and heavily blurred into a moving wash of its colours.
 * This is Metrolist's software renderer (it skips the Android 13+ shader path), so it behaves the
 * same on every Android version.
 */

private const val SCRIM_COLOR_1 = 0x80000000.toInt()
private const val SCRIM_COLOR_2 = 0x0DFFFFFF

@Composable
fun LiquidBackground(
    artworkUrl: String?,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var activeArt by remember { mutableStateOf<Bitmap?>(null) }
    var previousArt by remember { mutableStateOf<Bitmap?>(null) }
    val crossfade = remember { Animatable(1f) }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            activeArt = null
            previousArt = null
            return@LaunchedEffect
        }
        val bitmap = withContext(Dispatchers.IO) {
            val result = context.imageLoader.execute(
                ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(128, 128)
                    .allowHardware(false)
                    .build(),
            )
            ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
        } ?: return@LaunchedEffect
        val previous = activeArt
        if (previous != null && previous !== bitmap) {
            previousArt = previous
            activeArt = bitmap
            crossfade.snapTo(0f)
            crossfade.animateTo(1f, tween(1000))
            previousArt = null
        } else {
            activeArt = bitmap
            crossfade.snapTo(1f)
        }
    }

    val rotationTimeMs = remember { mutableLongStateOf(0L) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        val origin = withFrameMillis { it } - rotationTimeMs.longValue
        while (true) {
            delay(50)
            rotationTimeMs.longValue = withFrameMillis { it } - origin
        }
    }

    val renderer = remember { LiquidRenderer() }
    Box(modifier = modifier.fillMaxSize().clipToBounds()) {
        val active = activeArt
        if (active == null) {
            Box(Modifier.fillMaxSize().background(Color.Black))
        } else {
            Canvas(Modifier.fillMaxSize()) {
                renderer.draw(this, active, previousArt, crossfade.value, rotationTimeMs.longValue)
            }
        }
    }
}

private class LiquidRenderer {
    private var cache: LiquidBlurCache? = null

    fun draw(
        scope: DrawScope,
        active: Bitmap,
        previous: Bitmap?,
        crossfadeAlpha: Float,
        rotationTimeMs: Long,
    ) {
        val width = scope.size.width
        val height = scope.size.height
        if (width <= 0f || height <= 0f) return

        val maxTargetDim = 128f
        val aspect = width / height
        val scaledW: Int
        val scaledH: Int
        if (aspect >= 1f) {
            scaledW = maxTargetDim.roundToInt()
            scaledH = (maxTargetDim / aspect).roundToInt().coerceAtLeast(1)
        } else {
            scaledW = (maxTargetDim * aspect).roundToInt().coerceAtLeast(1)
            scaledH = maxTargetDim.roundToInt()
        }

        val blurRadius = 20
        var current = cache
        if (current == null || current.width != scaledW || current.height != scaledH) {
            current = LiquidBlurCache(scaledW, scaledH, blurRadius)
            cache = current
        }
        val rendered = current.render(active, previous, crossfadeAlpha, rotationTimeMs, saturation = 2.5f)

        val bw = (width * 1.3f).roundToInt()
        val bh = (height * 1.3f).roundToInt()
        scope.drawImage(
            image = rendered,
            dstOffset = IntOffset(-(bw - width.roundToInt()) / 2, -(bh - height.roundToInt()) / 2),
            dstSize = IntSize(bw, bh),
            filterQuality = FilterQuality.Low,
        )
    }
}

private class LiquidBlurCache(
    val width: Int,
    val height: Int,
    private val blurRadius: Int,
) {
    private val bitmapA = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val bitmapB = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val imageA: ImageBitmap = bitmapA.asImageBitmap()
    private val imageB: ImageBitmap = bitmapB.asImageBitmap()
    private val canvasA = AndroidCanvas(bitmapA)
    private val canvasB = AndroidCanvas(bitmapB)
    private var useA = true

    private val pixels = IntArray(width * height)
    private val buffers = StackBlurBuffers(width, height, blurRadius)
    private val workMatrix = Matrix()
    private val layerPaint =
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG or AndroidPaint.DITHER_FLAG)
    private val scrimPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { style = AndroidPaint.Style.FILL }
    private val colorMatrix = ColorMatrix()
    private var cachedSaturation = -1f

    private val w = width.toFloat()
    private val h = height.toFloat()
    private val maxDim = (max(w, h) * 1.3f).roundToInt().toFloat()
    private val pivot = maxDim / 2f
    private val offsetX = -(maxDim - w) / 2f
    private val offsetY = -(maxDim - h) / 2f

    private var lastResult: ImageBitmap? = null
    private var lastActive: Bitmap? = null
    private var lastPrevious: Bitmap? = null
    private var lastAlpha = -1f
    private var lastRotation = Long.MIN_VALUE

    fun render(
        active: Bitmap,
        previous: Bitmap?,
        crossfadeAlpha: Float,
        rotationTimeMs: Long,
        saturation: Float,
    ): ImageBitmap {
        lastResult?.let { cached ->
            if (active === lastActive && previous === lastPrevious && crossfadeAlpha == lastAlpha &&
                rotationTimeMs == lastRotation && saturation == cachedSaturation
            ) {
                return cached
            }
        }
        lastActive = active
        lastPrevious = previous
        lastAlpha = crossfadeAlpha
        lastRotation = rotationTimeMs

        useA = !useA
        val target = if (useA) bitmapA else bitmapB
        val canvas = if (useA) canvasA else canvasB
        target.eraseColor(0)

        if (cachedSaturation != saturation) {
            cachedSaturation = saturation
            colorMatrix.setSaturation(saturation)
            layerPaint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        }

        val rotM = -360f * (rotationTimeMs % 130_000L) / 130_000f
        val rotN = 360f * (rotationTimeMs % 90_000L) / 90_000f
        val rotO = 360f * (rotationTimeMs % 70_000L) / 70_000f

        if (previous != null && crossfadeAlpha < 1f) {
            drawLayers(canvas, previous, 1f - crossfadeAlpha, rotM, rotN, rotO)
        }
        drawLayers(canvas, active, crossfadeAlpha, rotM, rotN, rotO)

        scrimPaint.color = SCRIM_COLOR_1
        canvas.drawPaint(scrimPaint)
        scrimPaint.color = SCRIM_COLOR_2
        canvas.drawPaint(scrimPaint)

        stackBlurInPlace(target, blurRadius, pixels, buffers)

        val result = if (useA) imageA else imageB
        lastResult = result
        return result
    }

    private fun drawLayers(
        canvas: AndroidCanvas,
        src: Bitmap,
        alpha: Float,
        rotM: Float,
        rotN: Float,
        rotO: Float,
    ) {
        if (alpha <= 0f || src.isRecycled || src.width <= 0 || src.height <= 0) return
        layerPaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
        val scale = maxDim / src.height

        workMatrix.setScale(scale, scale)
        workMatrix.postRotate(rotM, pivot, pivot)
        workMatrix.postTranslate(offsetX, offsetY)
        canvas.drawBitmap(src, workMatrix, layerPaint)

        workMatrix.setScale(scale, scale)
        workMatrix.postRotate(rotN, pivot, pivot)
        workMatrix.postTranslate(offsetX - 0.95f * w, offsetY - 0.7f * h)
        canvas.drawBitmap(src, workMatrix, layerPaint)

        workMatrix.setScale(scale, scale)
        workMatrix.postRotate(rotO, pivot, pivot)
        workMatrix.postTranslate(offsetX - 0.5f * w, offsetY + 0.7f * h)
        workMatrix.postRotate(rotO, w / 2f, h / 2f)
        canvas.drawBitmap(src, workMatrix, layerPaint)
    }
}

private class StackBlurBuffers(
    width: Int,
    height: Int,
    radius: Int,
) {
    val r = IntArray(width * height)
    val g = IntArray(width * height)
    val b = IntArray(width * height)
    val div = radius + radius + 1
    private val divsum = ((div + 1) shr 1) * ((div + 1) shr 1)
    val temp = IntArray(256 * divsum) { it / divsum }
    val stack = IntArray(div * 3)
}

/** Mario Klingemann's stack blur, as in Metrolist: fast enough to run on a 128px frame each tick. */
private fun stackBlurInPlace(
    bitmap: Bitmap,
    radius: Int,
    pix: IntArray,
    buffers: StackBlurBuffers,
) {
    if (radius < 1) return
    val w = bitmap.width
    val h = bitmap.height
    bitmap.getPixels(pix, 0, w, 0, 0, w, h)

    val wm = w - 1
    val hm = h - 1
    val div = buffers.div
    val r = buffers.r
    val g = buffers.g
    val b = buffers.b
    val temp = buffers.temp
    val stack = buffers.stack

    var yi = 0
    for (y in 0 until h) {
        val rowStart = y * w
        var rinsum = 0
        var ginsum = 0
        var binsum = 0
        var routsum = 0
        var goutsum = 0
        var boutsum = 0
        var rsum = 0
        var gsum = 0
        var bsum = 0
        for (i in -radius..radius) {
            val p = pix[rowStart + minOf(wm, maxOf(i, 0))]
            val si = (i + radius) * 3
            val pr = (p shr 16) and 0xff
            val pg = (p shr 8) and 0xff
            val pb = p and 0xff
            stack[si] = pr
            stack[si + 1] = pg
            stack[si + 2] = pb
            val rbs = radius + 1 - if (i < 0) -i else i
            rsum += pr * rbs
            gsum += pg * rbs
            bsum += pb * rbs
            if (i > 0) {
                rinsum += pr
                ginsum += pg
                binsum += pb
            } else {
                routsum += pr
                goutsum += pg
                boutsum += pb
            }
        }
        var stackpointer = radius
        for (x in 0 until w) {
            r[yi] = temp[rsum]
            g[yi] = temp[gsum]
            b[yi] = temp[bsum]
            rsum -= routsum
            gsum -= goutsum
            bsum -= boutsum
            var stackstart = stackpointer - radius + div
            if (stackstart >= div) stackstart -= div
            val so = stackstart * 3
            routsum -= stack[so]
            goutsum -= stack[so + 1]
            boutsum -= stack[so + 2]
            val p = pix[rowStart + minOf(x + radius + 1, wm)]
            val pr = (p shr 16) and 0xff
            val pg = (p shr 8) and 0xff
            val pb = p and 0xff
            stack[so] = pr
            stack[so + 1] = pg
            stack[so + 2] = pb
            rinsum += pr
            ginsum += pg
            binsum += pb
            rsum += rinsum
            gsum += ginsum
            bsum += binsum
            stackpointer = if (stackpointer + 1 == div) 0 else stackpointer + 1
            val sp = stackpointer * 3
            routsum += stack[sp]
            goutsum += stack[sp + 1]
            boutsum += stack[sp + 2]
            rinsum -= stack[sp]
            ginsum -= stack[sp + 1]
            binsum -= stack[sp + 2]
            yi++
        }
    }

    for (x in 0 until w) {
        var rinsum = 0
        var ginsum = 0
        var binsum = 0
        var routsum = 0
        var goutsum = 0
        var boutsum = 0
        var rsum = 0
        var gsum = 0
        var bsum = 0
        for (i in -radius..radius) {
            val idx = x + minOf(hm, maxOf(0, i)) * w
            val si = (i + radius) * 3
            val pr = r[idx]
            val pg = g[idx]
            val pb = b[idx]
            stack[si] = pr
            stack[si + 1] = pg
            stack[si + 2] = pb
            val rbs = radius + 1 - if (i < 0) -i else i
            rsum += pr * rbs
            gsum += pg * rbs
            bsum += pb * rbs
            if (i > 0) {
                rinsum += pr
                ginsum += pg
                binsum += pb
            } else {
                routsum += pr
                goutsum += pg
                boutsum += pb
            }
        }
        yi = x
        var stackpointer = radius
        for (y in 0 until h) {
            pix[yi] = (0xFF shl 24) or (temp[rsum] shl 16) or (temp[gsum] shl 8) or temp[bsum]
            rsum -= routsum
            gsum -= goutsum
            bsum -= boutsum
            var stackstart = stackpointer - radius + div
            if (stackstart >= div) stackstart -= div
            val so = stackstart * 3
            routsum -= stack[so]
            goutsum -= stack[so + 1]
            boutsum -= stack[so + 2]
            val p = x + minOf(y + radius + 1, hm) * w
            val pr = r[p]
            val pg = g[p]
            val pb = b[p]
            stack[so] = pr
            stack[so + 1] = pg
            stack[so + 2] = pb
            rinsum += pr
            ginsum += pg
            binsum += pb
            rsum += rinsum
            gsum += ginsum
            bsum += binsum
            stackpointer = if (stackpointer + 1 == div) 0 else stackpointer + 1
            val sp = stackpointer * 3
            routsum += stack[sp]
            goutsum += stack[sp + 1]
            boutsum += stack[sp + 2]
            rinsum -= stack[sp]
            ginsum -= stack[sp + 1]
            binsum -= stack[sp + 2]
            yi += w
        }
    }

    bitmap.setPixels(pix, 0, w, 0, 0, w, h)
}
