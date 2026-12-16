package com.stormsnes.emulator.model

object GamepadAxisBinding {
    const val AXIS_FLAG: Int = 0x40000000
    const val NEGATIVE_FLAG: Int = 0x20000000
    private const val AXIS_MASK: Int = 0x0000FFFF

    fun encode(axis: Int, positive: Boolean): Int {
        val sign = if (positive) 0 else NEGATIVE_FLAG
        return AXIS_FLAG or sign or (axis and AXIS_MASK)
    }

    fun isAxis(code: Int): Boolean = code != 0 && (code and AXIS_FLAG) != 0

    fun axisCode(code: Int): Int = code and AXIS_MASK

    fun isPositive(code: Int): Boolean = (code and NEGATIVE_FLAG) == 0

    fun formatAxisChip(code: Int): String {
        if (!isAxis(code)) return ""
        val axis = axisCode(code)
        val pos = isPositive(code)
        return when (axis) {
            android.view.MotionEvent.AXIS_Z -> if (pos) "RS ->" else "RS <-"
            android.view.MotionEvent.AXIS_RZ -> if (pos) "RS v" else "RS ^"
            android.view.MotionEvent.AXIS_RX -> if (pos) "RX ->" else "RX <-"
            android.view.MotionEvent.AXIS_RY -> if (pos) "RY v" else "RY ^"
            android.view.MotionEvent.AXIS_X -> if (pos) "LS ->" else "LS <-"
            android.view.MotionEvent.AXIS_Y -> if (pos) "LS v" else "LS ^"
            android.view.MotionEvent.AXIS_HAT_X -> if (pos) "HAT ->" else "HAT <-"
            android.view.MotionEvent.AXIS_HAT_Y -> if (pos) "HAT v" else "HAT ^"
            android.view.MotionEvent.AXIS_LTRIGGER,
            android.view.MotionEvent.AXIS_BRAKE -> "LT"
            android.view.MotionEvent.AXIS_RTRIGGER,
            android.view.MotionEvent.AXIS_GAS -> "RT"
            else -> {
                val name = android.view.MotionEvent.axisToString(axis).removePrefix("AXIS_")
                if (pos) "$name +" else "$name -"
            }
        }
    }

    private val captureBaselines = LinkedHashMap<Long, Float>()

    fun resetCaptureBaselines() {
        captureBaselines.clear()
    }

    fun detectCapturedAxis(deviceId: Int, axisValues: Map<Int, Float>, threshold: Float = 0.50f): Int? {
        for ((axis, raw) in axisValues) {
            val key = (deviceId.toLong() shl 32) or (axis.toLong() and 0xFFFFFFFFL)
            val baseline = captureBaselines.getOrPut(key) { raw }
            val delta = raw - baseline
            if (kotlin.math.abs(delta) >= threshold) {
                return encode(axis, delta >= 0f)
            }
        }
        return null
    }

    fun isTriggerAxis(axis: Int): Boolean =
        axis == android.view.MotionEvent.AXIS_LTRIGGER ||
            axis == android.view.MotionEvent.AXIS_RTRIGGER ||
            axis == android.view.MotionEvent.AXIS_BRAKE ||
            axis == android.view.MotionEvent.AXIS_GAS

    fun normalizeAxisValue(axis: Int, rawValue: Float, rangeMin: Float = 0f, rangeMax: Float = 1f): Float {
        if (!isTriggerAxis(axis)) return rawValue
        if (rangeMax > rangeMin && rangeMin < -0.1f) {
            return ((rawValue - rangeMin) / (rangeMax - rangeMin)).coerceIn(0f, 1f)
        }
        return rawValue.coerceIn(0f, 1f)
    }

    fun evaluateAxisWithHysteresis(
        normalizedValue: Float,
        positive: Boolean,
        wasPressed: Boolean,
        activateThreshold: Float = 0.45f,
        releaseThreshold: Float = 0.30f,
    ): Boolean {
        val mag = if (positive) normalizedValue else -normalizedValue
        return if (wasPressed) mag >= releaseThreshold else mag >= activateThreshold
    }
}
