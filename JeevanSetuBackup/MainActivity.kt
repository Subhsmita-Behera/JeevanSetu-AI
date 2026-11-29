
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
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.sqrt

class MainActivity : Activity(), SensorEventListener {

    private lateinit var root: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var sensorText: TextView
    private lateinit var logText: TextView
    private lateinit var phoneInput: EditText
    private lateinit var sensorManager: SensorManager

    private var recording = false
    private var latestX = 0f
    private var latestY = 0f
    private var latestZ = 0f

    private val locationPermissionRequest = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager

        buildScreen()

        val savedPhone = getSharedPreferences(
            "JeevanSetuPrefs",
            MODE_PRIVATE
        ).getString("emergency_phone", "")

        phoneInput.setText(savedPhone)

        updateSensors()
        setStatus("Safety System Ready")
        log("JeevanSetu AI opened successfully.")
    }

    private fun buildScreen() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(244, 247, 251))
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(22), dp(16), dp(22))
            background = rounded(Color.WHITE, 20)
        }

        val heart = TextView(this).apply {
            text = "♥"
            textSize = 38f
            setTextColor(Color.rgb(220, 53, 69))
            gravity = Gravity.CENTER
        }

        val title = TextView(this).apply {
            text = "JeevanSetu AI"
            textSize = 28f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(28, 42, 65))
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Your Personal Safety Assistant"
            textSize = 14f
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
        }

        header.addView(heart)
        header.addView(title)
        header.addView(subtitle)

        content.addView(header, matchWidth())
        content.addView(space(14))

        statusText = TextView(this).apply {
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(Color.rgb(220, 245, 229), 14)
            setTextColor(Color.rgb(24, 115, 65))
        }

        content.addView(statusText, matchWidth())
        content.addView(space(12))

        val section = TextView(this).apply {
            text = "YOUR SAFETY CONTROLS"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(80, 94, 115))
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }

        content.addView(section)

        content.addView(
            actionButton("START GPS MONITORING", Color.rgb(30, 125, 75)) {
                startGps()
            }
        )

        content.addView(
            actionButton("STOP GPS MONITORING", Color.rgb(83, 96, 115)) {
                stopService(Intent(this, EmergencyMonitorService::class.java))
                setStatus("GPS Monitoring Stopped")
                log("GPS monitoring stop requested.")
            }
        )

        content.addView(
            actionButton("START RECORDING", Color.rgb(36, 100, 190)) {
                startRecording()
            }
        )

        content.addView(
            actionButton("STOP RECORDING", Color.rgb(83, 96, 115)) {
                stopRecording()
            }
        )

        content.addView(space(12))

        val emergencyHeading = TextView(this).apply {
            text = "EMERGENCY ASSISTANCE"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(80, 94, 115))
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }

        content.addView(emergencyHeading)

        content.addView(
            actionButton("SOS - EMERGENCY HELP", Color.rgb(200, 40, 52)) {
                sendEmergencySms()
            }
        )

        content.addView(
            actionButton("I'M OK - CANCEL ALERT", Color.rgb(30, 125, 75)) {
                setStatus("Safety Check Confirmed")
                log("Emergency alert cancellation requested.")

                Toast.makeText(
                    this,
                    "Safety check recorded. Verify any active alert separately.",
                    Toast.LENGTH_LONG
                ).show()
            }
        )

        phoneInput = EditText(this).apply {
            hint = "Family phone number, e.g. +91XXXXXXXXXX"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            textSize = 16f
            setSingleLine(true)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(Color.WHITE, 12)
        }

        content.addView(space(8))
        content.addView(phoneInput, matchWidth())
        content.addView(space(8))

        content.addView(
            actionButton("TEST FAMILY SMS", Color.rgb(36, 100, 190)) {
                openFamilySms()
            }
        )

        content.addView(
            actionButton("VOICE HELP", Color.rgb(106, 70, 165)) {
                startVoiceHelp()
            }
        )

        content.addView(space(14))

        val sensorCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(Color.WHITE, 16)
        }

        val sensorHeading = TextView(this).apply {
            text = "LIVE SENSOR READINGS"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(28, 42, 65))
        }

        sensorText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.rgb(50, 62, 80))
            setPadding(0, dp(10), 0, dp(8))
        }

        val sensorNote = TextView(this).apply {
            text = "Recording must be active for live readings. Sensor readings alone do not confirm a fall."
            textSize = 12f
            setTextColor(Color.DKGRAY)
        }

        sensorCard.addView(sensorHeading)
        sensorCard.addView(sensorText)
        sensorCard.addView(sensorNote)

        content.addView(sensorCard, matchWidth())
        content.addView(space(12))

        val logHeading = TextView(this).apply {
            text = "ACTIVITY LOG"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(28, 42, 65))
        }

        logText = TextView(this).apply {
            text = "App ready."
            textSize = 13f
            setTextColor(Color.rgb(55, 65, 81))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(Color.WHITE, 12)
        }

        content.addView(logHeading)
        content.addView(space(6))
        content.addView(logText, matchWidth())


        // Add the content to the ScrollView.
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



    private fun actionButton(
        label: String,
        color: Int,
        action: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            textSize = 14f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(color, 12)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minHeight = dp(52)
            stateListAnimator = null

            setOnClickListener {
                action()
            }

            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }
    }

    private fun startGps() {
        if (!saveEmergencyPhone()) {
            setStatus("Enter a family contact first")
            return
        }
        val fineGranted = checkSelfPermission(
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted = checkSelfPermission(
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!fineGranted && !coarseGranted) {
            requestPermissions(locationPermissionRequest, 100)
            return
        }

        try {
            val intent = Intent(this, EmergencyMonitorService::class.java)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }

            setStatus("GPS Monitoring Requested")
            log("GPS service start requested.")
        } catch (e: Exception) {
            setStatus("GPS Could Not Start")
            log("GPS error: ${e.message}")
        }
    }

    private fun startRecording() {
        val accelerometer =
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (accelerometer == null) {
            log("This device has no accelerometer sensor.")
            return
        }

        if (recording) {
            log("Recording is already active.")
            return
        }

        recording = sensorManager.registerListener(
            this,
            accelerometer,
            SensorManager.SENSOR_DELAY_NORMAL
        )

        if (recording) {
            setStatus("Sensor Recording Active")
            log("Accelerometer recording started.")
        } else {
            log("Could not start sensor recording.")
        }
    }

    private fun stopRecording() {
        sensorManager.unregisterListener(this)
        recording = false
        setStatus("Safety System Ready")
        log("Recording stopped.")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!recording || event == null) return

        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            latestX = event.values[0]
            latestY = event.values[1]
            latestZ = event.values[2]
            updateSensors()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No action needed for this dashboard.
    }

    private fun updateSensors() {
        val magnitude = sqrt(
            latestX * latestX +
                    latestY * latestY +
                    latestZ * latestZ
        )

        if (::sensorText.isInitialized) {
            sensorText.text = String.format(
                java.util.Locale.US,
                "X: %.2f m/s²\nY: %.2f m/s²\nZ: %.2f m/s²\nMagnitude: %.2f m/s²",
                latestX,
                latestY,
                latestZ,
                magnitude
            )
        }
    }

    private fun sendEmergencySms() {
        if (!saveEmergencyPhone()) return

        val number = phoneInput.text.toString().trim()

        if (number.isBlank()) {
            phoneInput.error = "Enter a family phone number first"
            phoneInput.requestFocus()
            return
        }

        openSmsComposer(
            number,
            "SOS! I may need emergency help. Please contact me and check my safety."
        )
    }

    private fun openFamilySms() {
        if (!saveEmergencyPhone()) return

        val number = phoneInput.text.toString().trim()

        if (number.isBlank()) {
            phoneInput.error = "Enter a family phone number first"
            phoneInput.requestFocus()
            return
        }

        openSmsComposer(
            number,
            "JeevanSetu AI test message: Please confirm you received this message."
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
            log("SMS composer opened for $number.")
        } catch (e: Exception) {
            log("Could not open SMS app: ${e.message}")

            Toast.makeText(
                this,
                "No compatible SMS app was found.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun startVoiceHelp() {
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
                    "Say help if you need assistance"
                )
            }

            startActivityForResult(intent, 200)
        } catch (e: Exception) {
            log("Voice recognition is unavailable: ${e.message}")

            Toast.makeText(
                this,
                "Speech recognition is not available.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    @Deprecated("Uses the Android activity result callback")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == 200 && resultCode == RESULT_OK) {
            val results = data?.getStringArrayListExtra(
                android.speech.RecognizerIntent.EXTRA_RESULTS
            )

            val spoken = results?.firstOrNull()?.lowercase().orEmpty()
            log("Voice recognized: $spoken")

            if (
                spoken.contains("help") ||
                spoken.contains("emergency") ||
                spoken.contains("bachao")
            ) {
                setStatus("Voice Help Detected")

                Toast.makeText(
                    this,
                    "Help phrase detected. Tap SOS to contact family.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == 100) {
            if (
                grantResults.isNotEmpty() &&
                grantResults.any {
                    it == PackageManager.PERMISSION_GRANTED
                }
            ) {
                startGps()
            } else {
                setStatus("Location Permission Required")
                log("Location permission was denied.")
            }
        }
    }

    private fun setStatus(message: String) {
        if (::statusText.isInitialized) {
            statusText.text = "●  $message"
        }
    }

    private fun log(message: String) {
        if (::logText.isInitialized) {
            logText.text = message
        }
    }

    private fun space(heightDp: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                1,
                dp(heightDp)
            )
        }
    }

    private fun matchWidth(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun rounded(
        color: Int,
        radiusDp: Int
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        super.onDestroy()
    }
    private fun saveEmergencyPhone(): Boolean {
        val number = phoneInput.text.toString().trim()

        if (number.isBlank()) {
            phoneInput.error = "Enter a family phone number first"
            phoneInput.requestFocus()
            return false
        }

        getSharedPreferences("JeevanSetuPrefs", MODE_PRIVATE)
            .edit()
            .putString("emergency_phone", number)
            .apply()

        log("Family emergency contact saved.")
        return true
    }






}
