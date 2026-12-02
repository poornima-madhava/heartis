package com.example.heartis

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var heartRateSensor: Sensor? = null

    private lateinit var pbStabilize: ProgressBar
    private lateinit var ivHeart: ImageView
    private lateinit var tvBpm: TextView
    private lateinit var tvZoneBadge: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvLogCount: TextView
    private lateinit var tvHistoryEmpty: TextView
    private lateinit var tvClearHistory: TextView
    private lateinit var llHistoryList: LinearLayout
    private lateinit var llElevatedReasonBox: LinearLayout
    private lateinit var btnToggle: ImageButton
    private lateinit var btnSave: ImageButton
    private lateinit var btnExport: ImageButton
    private lateinit var btnMedicalInfo: ImageButton
    private lateinit var tvDevInfo: TextView

    private lateinit var reasonChips: List<TextView>
    private var selectedElevatedReason: String = ""

    private var isMeasuring = false
    private var isStabilizing = false
    private var lastValidBpm = 0
    private var lastAccuracyLabel = ""
    private var secondsRemaining = 10

    private val stabilizationSamples = mutableListOf<Pair<Int, Int>>()
    private var stabilizationTimer: CountDownTimer? = null
    private var pulseAnimator: ObjectAnimator? = null

    private val logFileName = "heartis_log_v2.csv"

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                startSensor()
            } else {
                tvStatus.text = getString(R.string.status_permission_denied)
            }
        }

    private val exportCsvLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
            if (uri != null) {
                writeLogToUri(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        pbStabilize = findViewById(R.id.pbStabilize)
        ivHeart = findViewById(R.id.ivHeart)
        tvBpm = findViewById(R.id.tvBpm)
        tvZoneBadge = findViewById(R.id.tvZoneBadge)
        tvStatus = findViewById(R.id.tvStatus)
        tvLogCount = findViewById(R.id.tvLogCount)
        tvHistoryEmpty = findViewById(R.id.tvHistoryEmpty)
        tvClearHistory = findViewById(R.id.tvClearHistory)
        llHistoryList = findViewById(R.id.llHistoryList)
        llElevatedReasonBox = findViewById(R.id.llElevatedReasonBox)
        btnToggle = findViewById(R.id.btnToggle)
        btnSave = findViewById(R.id.btnSave)
        btnExport = findViewById(R.id.btnExport)
        btnMedicalInfo = findViewById(R.id.btnMedicalInfo)
        tvDevInfo = findViewById(R.id.tvDevInfo)

        reasonChips = listOf(
            findViewById(R.id.chipWorkout),
            findViewById(R.id.chipRunning),
            findViewById(R.id.chipIllness),
            findViewById(R.id.chipStress)
        )
        setupReasonChips()

        setupPulseAnimation()
        refreshHistoryUi()

        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        heartRateSensor = sensorManager.getDefaultSensor(Sensor.TYPE_HEART_RATE)

        if (heartRateSensor == null) {
            tvStatus.text = getString(R.string.status_sensor_locked)
            btnToggle.isEnabled = false
        } else {
            tvStatus.text = getString(R.string.status_sensor_detected)
        }

        btnToggle.setOnClickListener {
            if (isMeasuring) {
                stopSensor(userCancelled = true)
            } else {
                checkPermissionAndStart()
            }
        }

        btnSave.setOnClickListener {
            saveCurrentReading()
        }

        btnExport.setOnClickListener {
            val file = File(filesDir, logFileName)
            if (!file.exists() || getSavedLines().isEmpty()) {
                Toast.makeText(this, getString(R.string.toast_no_logs), Toast.LENGTH_SHORT).show()
            } else {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                exportCsvLauncher.launch("heartis_heartrate_$stamp.csv")
            }
        }

        tvClearHistory.setOnClickListener {
            confirmClearHistory()
        }

        btnMedicalInfo.setOnClickListener { showMedicalGuideDialog() }
        tvZoneBadge.setOnClickListener { showMedicalGuideDialog() }
        tvDevInfo.setOnClickListener { showDeveloperDialog() }
        findViewById<ImageView>(R.id.ivHeaderLogo).setOnClickListener { showDeveloperDialog() }
    }

    private fun setupReasonChips() {
        for (chip in reasonChips) {
            chip.setOnClickListener {
                val label = chip.text.toString()
                selectedElevatedReason = if (selectedElevatedReason == label) "" else label
                updateReasonChipStyles()
            }
        }
    }

    private fun updateReasonChipStyles() {
        for (chip in reasonChips) {
            val isSelected = chip.text.toString() == selectedElevatedReason
            if (isSelected) {
                chip.backgroundTintList = ColorStateList.valueOf("#FBBF24".toColorInt())
                chip.setTextColor("#060A16".toColorInt())
            } else {
                chip.backgroundTintList = ColorStateList.valueOf("#1E1B2E".toColorInt())
                chip.setTextColor("#E2E8F0".toColorInt())
            }
        }
    }

    private fun showMedicalGuideDialog() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.medical_guide_title))
            .setMessage(getString(R.string.medical_guide_body))
            .setPositiveButton(getString(R.string.dialog_close), null)
            .show()
    }

    private fun showDeveloperDialog() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dev_info_title))
            .setMessage(getString(R.string.dev_info_body))
            .setPositiveButton(getString(R.string.dialog_close), null)
            .show()
    }

    private fun setupPulseAnimation() {
        val scaleX = PropertyValuesHolder.ofFloat("scaleX", 1.0f, 1.2f, 1.0f)
        val scaleY = PropertyValuesHolder.ofFloat("scaleY", 1.0f, 1.25f, 1.0f)
        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(ivHeart, scaleX, scaleY).apply {
            duration = 850L
            repeatCount = ObjectAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
        }
    }

    private fun checkPermissionAndStart() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.BODY_SENSORS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            startSensor()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.BODY_SENSORS)
        }
    }

    private fun startSensor() {
        val sensor = heartRateSensor ?: return
        val registered = sensorManager.registerListener(
            this,
            sensor,
            SensorManager.SENSOR_DELAY_NORMAL
        )
        if (registered) {
            isMeasuring = true
            isStabilizing = false
            lastValidBpm = 0
            selectedElevatedReason = ""
            updateReasonChipStyles()
            llElevatedReasonBox.visibility = View.GONE
            secondsRemaining = 10
            stabilizationSamples.clear()
            stabilizationTimer?.cancel()

            pbStabilize.progress = 0
            btnSave.isEnabled = false
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            btnToggle.setImageResource(R.drawable.ic_btn_stop)
            btnToggle.backgroundTintList = ColorStateList.valueOf("#E11D48".toColorInt())
            btnSave.imageTintList = ColorStateList.valueOf("#334155".toColorInt())

            tvBpm.text = getString(R.string.bpm_placeholder)
            tvBpm.setTextColor("#FFFFFF".toColorInt())
            ivHeart.imageTintList = ColorStateList.valueOf("#E11D48".toColorInt())
            updateZoneBadge(getString(R.string.zone_detecting), "#FFFFFF", "#151D30")
            tvStatus.text = getString(R.string.status_measuring)

            pulseAnimator?.duration = 850L
            pulseAnimator?.start()
        } else {
            tvStatus.text = getString(R.string.status_failed)
        }
    }

    private fun startStabilizationCountdown() {
        if (isStabilizing) return
        isStabilizing = true

        stabilizationTimer?.cancel()
        stabilizationTimer = object : CountDownTimer(10_000L, 100L) {
            override fun onTick(millisUntilFinished: Long) {
                val elapsed = 10_000L - millisUntilFinished
                pbStabilize.progress = ((elapsed * 100L) / 10_000L).toInt().coerceIn(0, 100)

                secondsRemaining = ((millisUntilFinished + 999L) / 1000L).toInt().coerceAtLeast(1)
                val accuracyDisplay = lastAccuracyLabel.ifEmpty { getString(R.string.acc_low) }
                tvStatus.text = getString(R.string.status_stabilizing, secondsRemaining, accuracyDisplay)
            }

            override fun onFinish() {
                pbStabilize.progress = 100
                finalizeAndLockReading()
            }
        }.start()
    }

    private fun finalizeAndLockReading() {
        val finalBpm = computeStabilizedBpm()
        if (finalBpm > 0) {
            lastValidBpm = finalBpm
            tvBpm.text = finalBpm.toString()
            applyColorCodedZone(finalBpm)
            btnSave.isEnabled = true
            btnSave.imageTintList = ColorStateList.valueOf("#38BDF8".toColorInt())
        }

        triggerCompletionVibration()
        stopSensor(userCancelled = false)

        val accuracyDisplay = lastAccuracyLabel.ifEmpty { getString(R.string.acc_medium) }
        tvStatus.text = getString(R.string.status_locked_complete, accuracyDisplay)
    }

    private fun computeStabilizedBpm(): Int {
        if (stabilizationSamples.isEmpty()) return lastValidBpm

        val reliableSamples = stabilizationSamples.filter {
            it.second >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
        }
        val pool = reliableSamples.ifEmpty { stabilizationSamples }

        val settledPool = if (pool.size >= 4) pool.takeLast(pool.size / 2) else pool
        return settledPool.map { it.first }.average().roundToInt()
    }

    private fun triggerCompletionVibration() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }

        if (vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(200L, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(200L)
            }
        }
    }

    private fun stopSensor(userCancelled: Boolean) {
        stabilizationTimer?.cancel()
        sensorManager.unregisterListener(this)
        isMeasuring = false
        isStabilizing = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        pulseAnimator?.cancel()
        ivHeart.scaleX = 1.0f
        ivHeart.scaleY = 1.0f

        btnToggle.setImageResource(R.drawable.ic_btn_start)
        btnToggle.backgroundTintList = ColorStateList.valueOf("#0F172A".toColorInt())

        if (userCancelled) {
            pbStabilize.progress = 0
            btnSave.imageTintList = ColorStateList.valueOf("#334155".toColorInt())
            tvStatus.text = getString(R.string.status_stopped)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_HEART_RATE) {
            val bpm = event.values[0].toInt()
            if (bpm > 0) {
                lastValidBpm = bpm
                stabilizationSamples.add(Pair(bpm, event.accuracy))

                if (!isStabilizing) {
                    startStabilizationCountdown()
                }

                tvBpm.text = bpm.toString()
                applyColorCodedZone(bpm)

                val beatDurationMs = (60000L / bpm.coerceIn(40, 180))
                if (pulseAnimator?.duration != beatDurationMs) {
                    pulseAnimator?.duration = beatDurationMs
                }

                lastAccuracyLabel = when (event.accuracy) {
                    SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> getString(R.string.acc_high)
                    SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> getString(R.string.acc_medium)
                    SensorManager.SENSOR_STATUS_ACCURACY_LOW -> getString(R.string.acc_low)
                    else -> getString(R.string.acc_unreliable)
                }
                tvStatus.text = getString(R.string.status_stabilizing, secondsRemaining, lastAccuracyLabel)
            } else if (!isStabilizing) {
                updateZoneBadge(getString(R.string.zone_detecting), "#FFFFFF", "#151D30")
            }
        }
    }

    private fun saveCurrentReading() {
        if (lastValidBpm <= 0) {
            Toast.makeText(this, getString(R.string.toast_no_bpm), Toast.LENGTH_SHORT).show()
            return
        }

        val file = File(filesDir, logFileName)
        if (!file.exists()) {
            file.writeText("Timestamp,BPM,Zone,Signal_Accuracy,Context_Reason\n")
        }

        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val zoneLabel = when {
            lastValidBpm < 60 -> getString(R.string.zone_csv_low)
            lastValidBpm in 60..100 -> getString(R.string.zone_csv_normal)
            else -> getString(R.string.zone_csv_elevated)
        }
        val accuracy = lastAccuracyLabel.ifEmpty { getString(R.string.acc_low) }
        val reason = if (lastValidBpm > 100 && selectedElevatedReason.isNotEmpty()) {
            selectedElevatedReason
        } else {
            getString(R.string.reason_none)
        }

        file.appendText("$timestamp,$lastValidBpm,$zoneLabel,$accuracy,$reason\n")

        refreshHistoryUi()
        Toast.makeText(this, getString(R.string.toast_saved, lastValidBpm), Toast.LENGTH_SHORT).show()
    }

    private fun getSavedLines(): List<String> {
        val file = File(filesDir, logFileName)
        if (!file.exists()) return emptyList()
        return file.readLines()
            .filter { it.isNotBlank() }
            .drop(1)
    }

    private fun refreshHistoryUi() {
        val dataLines = getSavedLines()
        val count = dataLines.size

        btnExport.isEnabled = count > 0
        btnExport.imageTintList = ColorStateList.valueOf(
            (if (count > 0) "#38BDF8" else "#334155").toColorInt()
        )

        tvClearHistory.visibility = if (count > 0) View.VISIBLE else View.GONE
        tvHistoryEmpty.visibility = if (count == 0) View.VISIBLE else View.GONE

        tvLogCount.text = when (count) {
            0 -> getString(R.string.log_count_empty)
            1 -> getString(R.string.log_count_single)
            else -> getString(R.string.log_count_multiple, count)
        }

        llHistoryList.removeAllViews()
        val recentRows = dataLines.asReversed().take(5)
        val inflater = LayoutInflater.from(this)

        for (line in recentRows) {
            val parts = line.split(",")
            if (parts.size >= 4) {
                val rowView = inflater.inflate(R.layout.item_reading, llHistoryList, false)
                val tvRowTime = rowView.findViewById<TextView>(R.id.tvRowTime)
                val tvRowMeta = rowView.findViewById<TextView>(R.id.tvRowMeta)
                val tvRowZone = rowView.findViewById<TextView>(R.id.tvRowZone)
                val tvRowBpm = rowView.findViewById<TextView>(R.id.tvRowBpm)

                tvRowTime.text = formatDisplayTimestamp(parts[0])
                tvRowBpm.text = getString(R.string.row_bpm_format, parts[1])

                val reasonTag = if (parts.size >= 5 && parts[4] != getString(R.string.reason_none)) {
                    "${parts[3]} • ${parts[4]}"
                } else {
                    parts[3]
                }
                tvRowMeta.text = getString(R.string.row_meta_format, reasonTag)

                tvRowTime.setTextColor("#E2E8F0".toColorInt())
                tvRowMeta.setTextColor("#64748B".toColorInt())
                tvRowBpm.setTextColor("#FFFFFF".toColorInt())

                val bpmVal = parts[1].toIntOrNull() ?: 75
                when {
                    bpmVal < 60 -> {
                        tvRowZone.text = getString(R.string.zone_csv_low)
                        tvRowZone.setTextColor("#38BDF8".toColorInt())
                        tvRowZone.backgroundTintList = ColorStateList.valueOf("#0A3054".toColorInt())
                    }
                    bpmVal in 60..100 -> {
                        tvRowZone.text = getString(R.string.zone_csv_normal)
                        tvRowZone.setTextColor("#34D399".toColorInt())
                        tvRowZone.backgroundTintList = ColorStateList.valueOf("#064E3B".toColorInt())
                    }
                    else -> {
                        tvRowZone.text = getString(R.string.zone_csv_elevated)
                        tvRowZone.setTextColor("#FBBF24".toColorInt())
                        tvRowZone.backgroundTintList = ColorStateList.valueOf("#78350F".toColorInt())
                    }
                }

                llHistoryList.addView(rowView)
            }
        }
    }

    private fun formatDisplayTimestamp(rawTimestamp: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val formatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
            val date = parser.parse(rawTimestamp)
            if (date != null) formatter.format(date) else rawTimestamp
        } catch (_: Exception) {
            rawTimestamp
        }
    }

    private fun confirmClearHistory() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dialog_clear_title))
            .setMessage(getString(R.string.dialog_clear_message))
            .setPositiveButton(getString(R.string.dialog_confirm_delete)) { _, _ ->
                val file = File(filesDir, logFileName)
                if (file.exists()) {
                    file.delete()
                }
                refreshHistoryUi()
                Toast.makeText(this, getString(R.string.toast_cleared), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .show()
    }

    private fun writeLogToUri(uri: Uri) {
        try {
            val sourceFile = File(filesDir, logFileName)
            contentResolver.openOutputStream(uri)?.use { outputStream ->
                sourceFile.inputStream().use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
            Toast.makeText(this, getString(R.string.toast_export_success), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                getString(R.string.toast_export_failed, e.message ?: "Unknown"),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun applyColorCodedZone(bpm: Int) {
        when {
            bpm < 60 -> {
                llElevatedReasonBox.visibility = View.GONE
                tvBpm.setTextColor("#38BDF8".toColorInt())
                ivHeart.imageTintList = ColorStateList.valueOf("#38BDF8".toColorInt())
                updateZoneBadge(getString(R.string.zone_low), "#38BDF8", "#0A3054")
            }
            bpm in 60..100 -> {
                llElevatedReasonBox.visibility = View.GONE
                tvBpm.setTextColor("#34D399".toColorInt())
                ivHeart.imageTintList = ColorStateList.valueOf("#34D399".toColorInt())
                updateZoneBadge(getString(R.string.zone_normal), "#34D399", "#064E3B")
            }
            else -> {
                llElevatedReasonBox.visibility = View.VISIBLE
                tvBpm.setTextColor("#FBBF24".toColorInt())
                ivHeart.imageTintList = ColorStateList.valueOf("#E11D48".toColorInt())
                updateZoneBadge(getString(R.string.zone_elevated), "#FBBF24", "#78350F")
            }
        }
    }

    private fun updateZoneBadge(label: String, textHex: String, bgHex: String) {
        tvZoneBadge.text = label
        tvZoneBadge.setTextColor(textHex.toColorInt())
        tvZoneBadge.backgroundTintList = ColorStateList.valueOf(bgHex.toColorInt())
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Handled dynamically inside onSensorChanged
    }

    override fun onPause() {
        super.onPause()
        if (isMeasuring) {
            stopSensor(userCancelled = true)
        }
    }
}