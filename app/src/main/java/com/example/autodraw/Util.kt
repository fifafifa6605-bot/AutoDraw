package com.example.autodraw

import android.content.Context

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

object Prefs {
    private const val FILE = "autodraw"
    private const val KEY_STEP = "step"

    /** Pixel spacing between drawn lines. Smaller = more detail but much slower. */
    fun step(ctx: Context): Int = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY_STEP, 6)

    fun setStep(ctx: Context, value: Int) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putInt(KEY_STEP, value).apply()
    }
}
