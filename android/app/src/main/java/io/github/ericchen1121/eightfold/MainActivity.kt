package io.github.ericchen1121.eightfold

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import io.github.ericchen1121.eightfold.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: OverlayPrefs

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // Overlay still works even if notification permission is declined; launch immediately.
        launchOverlayAndMinimize()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = OverlayPrefs(this)

        bindSettings()
        bindActions()
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun bindSettings() {
        binding.switchStartExpanded.isChecked = prefs.startExpanded
        binding.switchSnapEdge.isChecked = prefs.snapToEdge

        when (prefs.bubbleSizeDp) {
            48 -> binding.sizeSmall.isChecked = true
            64 -> binding.sizeLarge.isChecked = true
            else -> binding.sizeMedium.isChecked = true
        }

        binding.switchStartExpanded.setOnCheckedChangeListener { _, checked ->
            prefs.startExpanded = checked
        }

        binding.switchSnapEdge.setOnCheckedChangeListener { _, checked ->
            prefs.snapToEdge = checked
            notifyServicePrefsUpdated()
        }

        binding.radioBubbleSize.setOnCheckedChangeListener { _, checkedId ->
            prefs.bubbleSizeDp = when (checkedId) {
                R.id.size_small -> 48
                R.id.size_large -> 64
                else -> 56
            }
            notifyServicePrefsUpdated()
        }
    }

    private fun bindActions() {
        binding.btnGrantPermission.setOnClickListener {
            openOverlayPermissionSettings()
        }

        binding.btnStartOverlay.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, R.string.toast_permission_needed, Toast.LENGTH_LONG).show()
                openOverlayPermissionSettings()
                return@setOnClickListener
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                launchOverlayAndMinimize()
            }
        }

        binding.btnStopOverlay.setOnClickListener {
            stopService(Intent(this, OverlayService::class.java))
            binding.root.postDelayed({ refreshStatus() }, 200L)
        }

        binding.btnOpenFullscreen.setOnClickListener {
            startActivity(Intent(this, FullscreenActivity::class.java))
        }
    }

    private fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    private fun launchOverlayAndMinimize() {
        val intent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_START
        }
        ContextCompat.startForegroundService(this, intent)
        Toast.makeText(this, R.string.toast_overlay_started, Toast.LENGTH_SHORT).show()
        refreshStatus()
        moveTaskToBack(true)
    }

    private fun notifyServicePrefsUpdated() {
        if (!OverlayService.isRunning) return
        val intent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_REFRESH_PREFS
        }
        startService(intent)
    }

    private fun refreshStatus() {
        val hasPermission = Settings.canDrawOverlays(this)
        binding.txtPermissionStatus.text = getString(
            if (hasPermission) R.string.status_overlay_ready else R.string.status_overlay_missing
        )
        binding.txtPermissionStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (hasPermission) R.color.green_ok else R.color.gold
            )
        )
        binding.btnGrantPermission.visibility = if (hasPermission) View.GONE else View.VISIBLE

        val running = OverlayService.isRunning
        binding.txtServiceStatus.text = getString(
            if (running) R.string.status_service_running else R.string.status_service_stopped
        )
        binding.txtServiceStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (running) R.color.green_ok else R.color.text_muted
            )
        )
        binding.btnStopOverlay.alpha = if (running) 1f else 0.45f
        binding.btnStopOverlay.isEnabled = running
    }
}
