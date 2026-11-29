
package com.example.jeevansetuai

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telephony.SmsManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class EmergencyMonitorService : Service() {

    companion object {
        private const val TAG = "JeevanSetuGPS"
        private const val CHANNEL_ID = "jeevansetu_monitor"
        private const val NOTIFICATION_ID = 1001
        private const val COUNTDOWN_SECONDS = 15

        const val ACTION_CANCEL_ALERT =
            "com.example.jeevansetuai.CANCEL_FALL_ALERT"
    }

    private val fusedLocationClient by lazy {
        LocationServices.getFusedLocationProviderClient(this)
    }

    private val handler = Handler(Looper.getMainLooper())

    private var latestLocation: Location? = null
    private var alertInProgress = false
    private var remainingSeconds = COUNTDOWN_SECONDS

    private lateinit var fallDetectionManager: FallDetectionManager

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach { location ->
                latestLocation = location
                logLocation(location)
            }
        }
    }

    private val countdownRunnable = object : Runnable {
        override fun run() {
            if (!alertInProgress) return

            if (remainingSeconds > 0) {
                showNotification(
                    "Possible fall detected",
                    "Emergency alert in $remainingSeconds seconds. " +
                            "Tap Cancel if you are safe."
                )

                remainingSeconds--
                handler.postDelayed(this, 1000L)
            } else {
                // Stop the countdown before attempting to send the alert.
                alertInProgress = false
                sendCaregiverAlert()

                // Do not display another notification here.
                // sendCaregiverAlert() displays the specific result.
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        fallDetectionManager = FallDetectionManager(this) {
            onPossibleFallDetected()
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        if (intent?.action == ACTION_CANCEL_ALERT) {
            cancelPendingAlert()
            return START_NOT_STICKY
        }

        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!fineGranted && !coarseGranted) {
            Log.e(TAG, "Location permission not granted")
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification(
            "JeevanSetu AI",
            "Patient safety monitoring is active",
            false
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }

            startLocationUpdates()

            if (!fallDetectionManager.startMonitoring()) {
                Log.e(TAG, "Fall monitoring could not start")
                showNotification(
                    "Fall detection unavailable",
                    "The device motion sensor could not be started."
                )
            } else {
                Log.d(TAG, "Fall monitoring started")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission error starting monitoring", e)
            stopSelf()
            return START_NOT_STICKY
        } catch (e: Exception) {
            Log.e(TAG, "Could not start monitoring", e)
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    private fun onPossibleFallDetected() {
        if (alertInProgress) return

        alertInProgress = true
        remainingSeconds = COUNTDOWN_SECONDS

        Log.w(TAG, "Possible fall detected")

        showNotification(
            "Possible fall detected",
            "A possible fall was detected. The emergency countdown has started."
        )

        handler.removeCallbacks(countdownRunnable)
        handler.post(countdownRunnable)
    }

    private fun cancelPendingAlert() {
        if (!alertInProgress) {
            Log.d(TAG, "No pending fall alert to cancel")
            return
        }

        alertInProgress = false
        handler.removeCallbacks(countdownRunnable)

        showNotification(
            "Alert cancelled",
            "The pending fall alert was cancelled."
        )

        Log.d(TAG, "Pending fall alert cancelled")
    }

    private fun sendCaregiverAlert() {
        val smsGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!smsGranted) {
            Log.e(TAG, "SMS permission not granted")
            showNotification(
                "Emergency SMS not sent",
                "SMS permission is missing. Contact a caregiver another way."
            )
            return
        }

        val phone = getSharedPreferences(
            "JeevanSetuPrefs",
            MODE_PRIVATE
        ).getString("emergency_phone", "")?.trim().orEmpty()

        if (phone.isBlank()) {
            Log.e(TAG, "No caregiver phone number configured")
            showNotification(
                "Caregiver number missing",
                "Open JeevanSetu AI and add an emergency contact."
            )
            return
        }

        val location = latestLocation

        val locationText = if (location != null) {
            "Last available location: " +
                    "https://maps.google.com/?q=" +
                    "${location.latitude},${location.longitude}"
        } else {
            "Current location is unavailable."
        }

        val message =
            "JeevanSetu AI EMERGENCY ALERT: A possible patient fall " +
                    "was detected and the countdown expired. $locationText"

        try {
            val smsManager: SmsManager =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    getSystemService(SmsManager::class.java)
                        ?: throw IllegalStateException(
                            "SMS service is unavailable"
                        )
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }

            smsManager.sendTextMessage(
                phone,
                null,
                message,
                null,
                null
            )

            Log.i(TAG, "Emergency SMS submission attempted")

            showNotification(
                "Emergency SMS submitted",
                "The phone attempted to send an alert. Delivery is not guaranteed."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to submit emergency SMS", e)

            showNotification(
                "Emergency SMS failed",
                "Check SMS permission, mobile service and the caregiver number."
            )
        }
    }

    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            5000L
        )
            .setMinUpdateIntervalMillis(3000L)
            .build()

        try {
            fusedLocationClient.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper()
            )

            Log.d(TAG, "GPS updates requested")
        } catch (e: SecurityException) {
            Log.e(TAG, "GPS permission error", e)
        }
    }

    private fun logLocation(location: Location) {
        // Do not log exact GPS coordinates.
        Log.d(TAG, "Location update received")
    }

    private fun buildNotification(
        title: String,
        message: String,
        showCancel: Boolean
    ): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setOngoing(!showCancel)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)

        if (showCancel) {
            val cancelIntent = Intent(
                this,
                EmergencyMonitorService::class.java
            ).setAction(ACTION_CANCEL_ALERT)

            val cancelPendingIntent = PendingIntent.getService(
                this,
                2001,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
            )

            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Cancel alert",
                cancelPendingIntent
            )
        }

        return builder.build()
    }

    private fun showNotification(title: String, message: String) {
        val notification = buildNotification(
            title,
            message,
            alertInProgress
        )

        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JeevanSetu Patient Safety",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Patient monitoring and emergency alerts"
            }

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(countdownRunnable)

        if (::fallDetectionManager.isInitialized) {
            fallDetectionManager.stopMonitoring()
        }

        fusedLocationClient.removeLocationUpdates(locationCallback)

        Log.d(TAG, "Emergency monitoring stopped")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
