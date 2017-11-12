package com.ndipatri.iot.roboButton.utils

import android.content.res.Resources
import android.util.DisplayMetrics
import android.util.TypedValue

object DisplayUtils {
    fun getPixels(unit: Int, size: Float): Int {
        val metrics = Resources.getSystem().displayMetrics
        return TypedValue.applyDimension(unit, size, metrics).toInt()
    }
}
