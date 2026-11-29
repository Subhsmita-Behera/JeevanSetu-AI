
package com.example.jeevansetuai

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import kotlin.math.sqrt

class MainActivity : Activity(), SensorEventListener {

    private lateinit var statusText: TextView
    private lateinit var sensorText: TextView
    private lateinit var logText: TextView
    private lateinit var phoneInput: EditText
    private lateinit var sensorManager: SensorManager

    private var recording = false
    private var latestX = 0f
    private var latestY = 0f
    private var latestZ = 0f
    private var voicePermissionRequested = false

    private val navy = Color.rgb(5, 25, 59)
    private val cardColor = Color.rgb(13, 43, 83)
    private val teal = Color.rgb(0, 218, 200)
    private val blue = Color.rgb(35, 160, 240)
    private val white = Color.WHITE
    private val muted = Color.rgb(190, 208, 231)
    private val green = Color.rgb(25, 194, 124)
    private val red = Color.rgb(231, 45, 68)

    companion object {
        private const val REQUEST_LOCATION = 100
        private const val REQUEST_SMS = 101
        private const val REQUEST_NOTIFICATIONS = 102
        private const val REQUEST_MICROPHONE = 103
        private const val REQUEST_VOICE = 200
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager

        buildScreen()

        val savedPhone = getSharedPreferences(
            "JeevanSetuPrefs",
            MODE_PRIVATE
        ).getString("emergency_phone", "").orEmpty()

        phoneInput.setText(savedPhone)

        updateSensors()
        log("JeevanSetu AI opened.")

        // Automatically resume monitoring after setup.
        if (savedPhone.isNotBlank()) {
            setStatus("Checking safety permissions...")
            startMonitoring()
        } else {
            setStatus("Save a caregiver contact to begin")
            log("First-time setup: save a caregiver contact.")
        }
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(navy)
        }

        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(0, bars.top, 0, bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(
                    0,
                    insets.systemWindowInsetTop,
                    0,
                    insets.systemWindowInsetBottom
                )
            }
            insets
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        content.addView(
            text("♥  JeevanSetu AI", 29f, white, true).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(14), dp(4), dp(2))
            }
        )

        content.addView(
            text("Your Safety, Our Priority 💙", 14f, teal).apply {
                setPadding(dp(4), 0, 0, dp(18))
            }
        )

        val statusCard = card()
        statusCard.addView(text("🛡  YOUR SAFETY STATUS", 13f, teal, true))

        statusText = text("● Safety system ready", 20f, white, true)
        statusText.setPadding(0, dp(12), 0, dp(6))
        statusCard.addView(statusText)

        statusCard.addView(
            text(
                "Monitoring can run in the background while the service is active.",
                13f,
                muted
            )
        )

        content.addView(statusCard, matchWidth())
        content.addView(space(16))

        content.addView(text("EMERGENCY ASSISTANCE", 14f, muted, true))
        content.addView(space(8))

        val sosButton = Button(this).apply {
            text = "SOS\nEmergency Help\nTap to alert caregiver"
            textSize = 17f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(white)
            background = rounded(red, 28)
            minHeight = dp(150)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            stateListAnimator = null
            setOnClickListener { sendEmergencySms() }
        }

        val sosContainer = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(16))
            addView(sosButton, LinearLayout.LayoutParams(dp(220), dp(150)))
        }
        content.addView(sosContainer)

        content.addView(
            actionButton("▶ START AUTOMATIC MONITORING", teal) {
                startMonitoring()
            }
        )

        content.addView(
            actionButton("⏹ STOP MONITORING", Color.rgb(66, 86, 117)) {
                stopMonitoring()
            }
        )

        content.addView(
            actionButton("▶ START SENSOR RECORDING", Color.rgb(22, 110, 190)) {
                startRecording()
            }
        )

        content.addView(
            actionButton("⏹ STOP SENSOR RECORDING", Color.rgb(66, 86, 117)) {
                stopRecording()
            }
        )

        content.addView(
            actionButton("✓ I'M OK — CANCEL ALERT", green) {
                cancelFallAlert()
            }
        )

        content.addView(space(12))

        val contactCard = card()
        contactCard.addView(text("☎ CAREGIVER CONTACT", 16f, teal, true))
        contactCard.addView(space(8))

        phoneInput = EditText(this).apply {
            hint = "Family phone number (+91...)"
            setHintTextColor(Color.rgb(160, 179, 205))
            setTextColor(white)
            textSize = 16f
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(Color.rgb(23, 55, 94), 12)
        }

        contactCard.addView(phoneInput, matchWidth())

        contactCard.addView(
            actionButton("SAVE CAREGIVER CONTACT", blue) {
                if (saveEmergencyPhone()) {
                    toast("Caregiver contact saved.")
                    log("Caregiver contact saved.")
                }
            }
        )

        contactCard.addView(
            actionButton("TEST FAMILY SMS", blue) {
                if (saveEmergencyPhone()) {
                    openSmsComposer(
                        phoneInput.text.toString().trim(),
                        "JeevanSetu AI test message. Please confirm receipt."
                    )
                }
            }
        )

        contactCard.addView(
            text(
                "Test messages open your SMS app for review and sending.",
                12f,
                muted
            )
        )

        content.addView(contactCard, matchWidth())
        content.addView(space(12))

        val voiceCard = card()
        voiceCard.addView(text("🎙 VOICE ASSISTANCE", 16f, teal, true))
        voiceCard.addView(
            text(
                "Tap below and say help, emergency, or bachao. " +
                        "This is foreground speech recognition, not continuous listening.",
                13f,
                muted
            )
        )

        voiceCard.addView(
            actionButton("START VOICE HELP", Color.rgb(112, 76, 183)) {
                startVoiceHelp()
            }
        )

        content.addView(voiceCard, matchWidth())
        content.addView(space(12))

        val sensorCard = card()
        sensorCard.addView(text("LIVE SENSOR READINGS", 16f, teal, true))

        sensorText = text("Sensor readings are ready.", 14f, white)
        sensorText.setPadding(0, dp(12), 0, dp(8))
        sensorCard.addView(sensorText)

        sensorCard.addView(
            text(
                "Sensor readings cannot confirm every fall or emergency.",
                12f,
                muted
            )
        )

        content.addView(sensorCard, matchWidth())
        content.addView(space(12))

        val logCard = card()
        logCard.addView(text("ACTIVITY LOG", 16f, teal, true))

        logText = text("App ready.", 13f, white)
        logText.setPadding(0, dp(10), 0, 0)
        logCard.addView(logText)

        content.addView(logCard, matchWidth())
        content.addView(space(18))

        content.addView(
            text("JeevanSetu AI • Your Safety, Our Priority", 12f, muted).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(8))
            }
        )

        scroll.addView(content)

        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        setContentView(root)
    }

    private fun startMonitoring() {
        if (!saveEmergencyPhone()) {
            setStatus("Save a caregiver contact first")
            return
        }

        val locationGranted =
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED ||
                    checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED

        if (!locationGranted) {
            requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                REQUEST_LOCATION
            )
            return
        }

        // Request SMS permission for automatic alerts, but do not make
        // microphone permission a requirement for fall detection or GPS.
        if (
            checkSelfPermission(Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.SEND_SMS),
                REQUEST_SMS
            )
            return
        }

        requestNotificationPermissionThenStart()
    }

    private fun requestNotificationPermissionThenStart() {
        if (
            Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATIONS
            )
            return
        }

        launchMonitoringService()
    }

    private fun launchMonitoringService() {
        try {
            val intent = Intent(this, EmergencyMonitorService::class.java)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }

            setStatus("Automatic monitoring requested")
            log("Monitoring service start requested.")
        } catch (e: Exception) {
            setStatus("Could not start monitoring")
            log("Service start error: ${e.message}")
            toast("Could not start monitoring. Check permissions.")
        }
    }

    private fun stopMonitoring() {
        stopService(Intent(this, EmergencyMonitorService::class.java))
        setStatus("Monitoring stopped")
        log("Monitoring stopped by user.")
    }

    private fun cancelFallAlert() {
        val intent = Intent(
            this,
            EmergencyMonitorService::class.java
        ).setAction(EmergencyMonitorService.ACTION_CANCEL_ALERT)

        try {
            startService(intent)
            log("Fall-alert cancellation requested.")
            toast("Cancellation requested.")
        } catch (e: Exception) {
            log("Cancellation error: ${e.message}")
            toast("Open monitoring first, then try again.")
        }
    }

    private fun startRecording() {
        val accelerometer =
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (accelerometer == null) {
            toast("Accelerometer is unavailable.")
            return
        }

        if (recording) return

        recording = sensorManager.registerListener(
            this,
            accelerometer,
            SensorManager.SENSOR_DELAY_NORMAL
        )

        if (recording) {
            setStatus("Dashboard sensor recording active")
            log("Dashboard sensor recording started.")
        } else {
            log("Could not start sensor recording.")
        }
    }

    private fun stopRecording() {
        sensorManager.unregisterListener(this)
        recording = false
        setStatus("Dashboard sensor recording stopped")
        log("Dashboard sensor recording stopped.")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!recording || event == null) return
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return

        latestX = event.values[0]
        latestY = event.values[1]
        latestZ = event.values[2]
        updateSensors()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No action required.
    }

    private fun updateSensors() {
        if (!::sensorText.isInitialized) return

        val magnitude = sqrt(
            latestX * latestX +
                    latestY * latestY +
                    latestZ * latestZ
        )

        sensorText.text = String.format(
            Locale.US,
            "X: %.2f m/s²\nY: %.2f m/s²\nZ: %.2f m/s²\nMagnitude: %.2f m/s²",
            latestX,
            latestY,
            latestZ,
            magnitude
        )
    }

    private fun sendEmergencySms() {
        if (!saveEmergencyPhone()) return

        openSmsComposer(
            phoneInput.text.toString().trim(),
            "SOS! I may need emergency help. Please contact me and check my safety."
        )
    }

    private fun openSmsComposer(number: String, message: String) {
        try {
            val intent = Intent(
                Intent.ACTION_SENDTO,
                Uri.parse("smsto:${Uri.encode(number)}")
            ).apply {
                putExtra("sms_body", message)
            }

            startActivity(intent)
            log("SMS composer opened. Review and send the message.")
        } catch (e: Exception) {
            log("Could not open SMS app: ${e.message}")
            toast("No compatible SMS app was found.")
        }
    }

    private fun startVoiceHelp() {
        if (
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            voicePermissionRequested = true
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQUEST_MICROPHONE
            )
            return
        }

        launchVoiceRecognition()
    }

    private fun launchVoiceRecognition() {
        try {
            val intent = Intent(
                android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH
            ).apply {
                putExtra(
                    android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(
                    android.speech.RecognizerIntent.EXTRA_PROMPT,
                    "Say help, emergency, or bachao"
                )
            }

            startActivityForResult(intent, REQUEST_VOICE)
        } catch (e: Exception) {
            log("Speech recognition unavailable: ${e.message}")
            toast("Speech recognition is not available.")
        }
    }

    @Deprecated("Uses Android activity result callback")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode != REQUEST_VOICE || resultCode != RESULT_OK) return

        val spoken = data?.getStringArrayListExtra(
            android.speech.RecognizerIntent.EXTRA_RESULTS
        )?.firstOrNull()?.lowercase(Locale.ROOT).orEmpty()

        log("Voice recognition completed.")

        if (
            spoken.contains("help") ||
            spoken.contains("emergency") ||
            spoken.contains("bachao")
        ) {
            setStatus("Help phrase recognised")
            log("Recognised an emergency phrase.")
            sendEmergencySms()
        } else {
            log("No recognised emergency phrase.")
            toast("No help phrase recognised.")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        val granted = grantResults.isNotEmpty() &&
                grantResults.any { it == PackageManager.PERMISSION_GRANTED }

        when (requestCode) {
            REQUEST_LOCATION -> {
                val locationGranted =
                    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                            PackageManager.PERMISSION_GRANTED ||
                            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
                            PackageManager.PERMISSION_GRANTED

                if (locationGranted) {
                    startMonitoring()
                } else {
                    setStatus("Location permission required")
                    log("Location permission denied; monitoring not started.")
                    toast("Location permission is needed for GPS monitoring.")
                }
            }

            REQUEST_SMS -> {
                if (granted) {
                    requestNotificationPermissionThenStart()
                } else {
                    log("SMS permission denied; automatic SMS alerts may not work.")
                    toast("Starting monitoring without automatic SMS permission.")
                    requestNotificationPermissionThenStart()
                }
            }

            REQUEST_MICROPHONE -> {
                voicePermissionRequested = false

                if (granted) {
                    launchVoiceRecognition()
                } else {
                    log("Microphone permission denied.")
                    toast("Voice recognition needs microphone permission.")
                }
            }

            REQUEST_NOTIFICATIONS -> {
                // The user may deny notifications. The foreground service
                // must still provide its required notification.
                launchMonitoringService()
            }
        }
    }

    private fun saveEmergencyPhone(): Boolean {
        val number = phoneInput.text.toString().trim()

        if (number.isBlank()) {
            phoneInput.error = "Enter a caregiver phone number first"
            phoneInput.requestFocus()
            return false
        }

        getSharedPreferences("JeevanSetuPrefs", MODE_PRIVATE)
            .edit()
            .putString("emergency_phone", number)
            .apply()

        return true
    }

    private fun setStatus(message: String) {
        if (::statusText.isInitialized) {
            statusText.text = "● $message"
        }
    }

    private fun log(message: String) {
        if (::logText.isInitialized) {
            logText.text = "$message\n${logText.text}"
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun card(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(cardColor, 18)
            elevation = dp(3).toFloat()
        }
    }

    private fun text(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }
    }

    private fun actionButton(
        label: String,
        color: Int,
        action: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            textSize = 14f
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(white)
            background = rounded(color, 12)
            minHeight = dp(52)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            stateListAnimator = null
            setOnClickListener { action() }

            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }
    }

    private fun space(heightDp: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, dp(heightDp))
        }
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(1), Color.rgb(40, 100, 147))
        }
    }

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        recording = false
        super.onDestroy()
    }
}
