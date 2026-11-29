package com.example.jeevansetuai

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock

class FallDetectionManager(
    context: Context,
    private val onPossibleFall: () -> Unit
) : SensorEventListener {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val accelerometer: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var monitoring = false
    private var lastAlertTime = 0L

    companion object {
        // A strong acceleration spike can indicate a possible impact.
        // This is a basic prototype threshold, not a medical-grade detector.
        private const val IMPACT_THRESHOLD = 25f
        private const val ALERT_COOLDOWN_MS = 15_000L
    }

    fun startMonitoring(): Boolean {
        if (monitoring) return true

        val sensor = accelerometer ?: return false

        monitoring = sensorManager.registerListener(
            this,
            sensor,
            SensorManager.SENSOR_DELAY_NORMAL
        )

        return monitoring
    }

    fun stopMonitoring() {
        if (monitoring) {
            sensorManager.unregisterListener(this)
            monitoring = false
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!monitoring || event == null) return
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        // Calculate total acceleration magnitude.
        val magnitude = kotlin.math.sqrt(x * x + y * y + z * z)

        val now = SystemClock.elapsedRealtime()

        if (
            magnitude >= IMPACT_THRESHOLD &&
            now - lastAlertTime >= ALERT_COOLDOWN_MS
        ) {
            lastAlertTime = now
            onPossibleFall()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No action required.
    }
}