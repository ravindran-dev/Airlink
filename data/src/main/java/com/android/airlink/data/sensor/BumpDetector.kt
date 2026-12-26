package com.android.airlink.data.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Detects the physical "bump" of bringing two phones together using the accelerometer.
 *
 * A bump is a short, sharp acceleration spike well above gravity — exactly what happens when the
 * top edges of two phones tap each other. Emits one event per bump with a debounce so a single
 * knock doesn't fire multiple times.
 */
@Singleton
class BumpDetector @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        // Spike above gravity (m/s^2) that counts as a bump. Tap-together lands ~12-25.
        const val TOUCH = 11.0f
        // The touched phone may be held still and feel less. It only backs up the sender's own bump.
        const val TOUCHED = 6.0f
        private const val DEBOUNCE_MS = 1200L
        private const val TOUCHED_DEBOUNCE_MS = 500L
    }

    /** [threshold] is [TOUCH] or [TOUCHED]. */
    fun bumps(threshold: Float): Flow<Unit> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || accelerometer == null) {
            close()
            return@callbackFlow
        }

        // A light knock on the way must not hide the touch that follows it.
        val debounceMs = if (threshold < TOUCH) TOUCHED_DEBOUNCE_MS else DEBOUNCE_MS
        var lastBumpAt = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                val magnitude = sqrt(x * x + y * y + z * z)
                val spike = abs(magnitude - SensorManager.GRAVITY_EARTH)
                if (spike >= threshold) {
                    val now = System.currentTimeMillis()
                    if (now - lastBumpAt >= debounceMs) {
                        lastBumpAt = now
                        trySend(Unit)
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
        awaitClose { sensorManager.unregisterListener(listener) }
    }
}
