package com.skintclub.odyssey.utils

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** The phone's vibrator, if it has one. */
fun Context.vibratorOrNull(): Vibrator? {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    return vibrator?.takeIf { it.hasVibrator() }
}

/** One short tick, [intensity] 0..1. Uses the crisp haptic primitives where the phone has
 * them (the same ones Android's own easter eggs ramp through), else a plain short buzz whose
 * strength follows [intensity]. */
fun Vibrator.tick(intensity: Float) {
    val strength = intensity.coerceIn(0f, 1f)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, VibrationEffect.Composition.PRIMITIVE_TICK)
    ) {
        // Low ticks are softer and rounder; the top of the ramp switches to the sharper tick.
        val primitive = if (strength < 0.5f) VibrationEffect.Composition.PRIMITIVE_LOW_TICK else VibrationEffect.Composition.PRIMITIVE_TICK
        val scale = 0.25f + 0.75f * strength
        vibrate(VibrationEffect.startComposition().addPrimitive(primitive, scale).compose())
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrate(VibrationEffect.createOneShot(14, (30 + 225 * strength).toInt().coerceIn(1, 255)))
    } else {
        @Suppress("DEPRECATION")
        vibrate(14)
    }
}

/** The heavy "thunk" at the end of a ramp. */
fun Vibrator.thud() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD, VibrationEffect.Composition.PRIMITIVE_CLICK)
    ) {
        vibrate(
            VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1f, 20)
                .compose(),
        )
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrate(VibrationEffect.createOneShot(40, 255))
    } else {
        @Suppress("DEPRECATION")
        vibrate(40)
    }
}
