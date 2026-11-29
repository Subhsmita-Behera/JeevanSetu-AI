
package com.example.jeevansetuai

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.Log
import kotlin.math.sqrt

class FallDetectionManager(
    context: Context,
    private val onPossibleFall: () -> Unit
) : SensorEventListener {

    companion object {
        private const val TAG = "JeevanSetuFall"

        // Prototype thresholds. Validate on real devices.
        private const val IMPACT_THRESHOLD = 25f
        private const val SETTLE_TIME_MS = 3_000L
        private const val STILLNESS_WINDOW_MS = 8_000L
        private const val COOLDOWN_MS = 20_000L
        private const val MAX_STILLNESS_VARIANCE = 0.8
        private const val MIN_WINDOW_SAMPLES = 20
    }

    private val sensorManager =
        context.applicationContext.getSystemService(
            Context.SENSOR_SERVICE
        ) as SensorManager

    private val accelerometer =
        sensorManager.getDefaultSensor(
            Sensor.TYPE_ACCELEROMETER
        )

    private data class Sample(
        val time: Long,
        val magnitude: Float
    )

    private val samples = ArrayDeque<Sample>()

    private var monitoring = false
    private var impactCandidate = false
    private var impactTime = 0L
    private var lastAlertTime = 0L

    @Synchronized
    fun startMonitoring(): Boolean {
        if (monitoring) return true

        val sensor = accelerometer ?: run {
            Log.e(TAG, "Accelerometer is unavailable")
            return false
        }

        samples.clear()
        impactCandidate = false

        monitoring = sensorManager.registerListener(
            this,
            sensor,
            SensorManager.SENSOR_DELAY_GAME
        )

        Log.i(TAG, "Fall monitoring started: $monitoring")
        return monitoring
    }

    @Synchronized
    fun stopMonitoring() {
        sensorManager.unregisterListener(this)
        monitoring = false
        impactCandidate = false
        samples.clear()
        Log.i(TAG, "Fall monitoring stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!monitoring || event == null) return
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        val magnitude = sqrt(
            (x * x + y * y + z * z).toDouble()
        ).toFloat()

        val now = SystemClock.elapsedRealtime()

        if (!impactCandidate) {
            if (now - lastAlertTime < COOLDOWN_MS) return

            if (magnitude >= IMPACT_THRESHOLD) {
                impactCandidate = true
                impactTime = now
                samples.clear()
                samples.addLast(Sample(now, magnitude))

                Log.w(TAG, "Strong impact detected; assessing movement")
            }

            return
        }

        samples.addLast(Sample(now, magnitude))

        val elapsed = now - impactTime
        val assessmentDuration =
            SETTLE_TIME_MS + STILLNESS_WINDOW_MS

        // Wait for settling, then observe the stillness window.
        if (elapsed < assessmentDuration) return

        val windowStart = impactTime + SETTLE_TIME_MS
        val windowEnd = impactTime + assessmentDuration

        val windowSamples = samples.filter {
            it.time in windowStart..windowEnd
        }

        impactCandidate = false
        samples.clear()

        if (windowSamples.size < MIN_WINDOW_SAMPLES) {
            Log.d(TAG, "Fall candidate ignored: insufficient samples")
            return
        }

        val mean = windowSamples
            .map { it.magnitude.toDouble() }
            .average()

        val variance = windowSamples
            .map {
                val difference = it.magnitude.toDouble() - mean
                difference * difference
            }
            .average()

        if (variance <= MAX_STILLNESS_VARIANCE) {
            lastAlertTime = now
            Log.w(TAG, "Possible fall detected")
            onPossibleFall()
        } else {
            Log.d(TAG, "Fall candidate ignored: movement continued")
        }
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int
    ) {
        // No action required.
    }
}
