package com.example.shortsblocker

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.shortsblocker.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val PREFS_NAME = "ShortsBlockerPrefs"
    private val KEY_BLOCKING_ACTIVE = "is_blocking_active"
    private val KEY_ONBOARDING_SHOWN = "is_onboarding_shown"
    private lateinit var parentPinStore: ParentPinStore
    private var pendingProtectedAction: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        parentPinStore = ParentPinStore(applicationContext)

        binding.actionButton.setOnClickListener {
            handleButtonClick()
        }

        binding.infoButton.setOnClickListener {
            OnboardingDialog().show(supportFragmentManager, "OnboardingDialog")
        }

        binding.parentLockButton.setOnClickListener {
            handleParentLockClick()
        }

        supportFragmentManager.setFragmentResultListener(ParentPinDialog.REQUEST_KEY, this) { _, bundle ->
            when (bundle.getString(ParentPinDialog.RESULT_KEY)) {
                ParentPinDialog.RESULT_CREATED -> {
                    Toast.makeText(this, "Ebeveyn kilidi etkinleştirildi.", Toast.LENGTH_SHORT).show()
                    syncUI()
                }
                ParentPinDialog.RESULT_VERIFIED -> {
                    pendingProtectedAction?.invoke()
                    pendingProtectedAction = null
                }
                ParentPinDialog.RESULT_REMOVE_CONFIRMED -> {
                    if (parentPinStore.clear()) {
                        Toast.makeText(this, "Ebeveyn kilidi kaldırıldı.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Kilit kaldırılamadı. Lütfen tekrar deneyin.", Toast.LENGTH_SHORT).show()
                    }
                    syncUI()
                }
            }
        }
        supportFragmentManager.setFragmentResultListener(OnboardingDialog.REQUEST_KEY, this) { _, bundle ->
            if (bundle.getBoolean(OnboardingDialog.RESULT_SERVICE_ENABLED, false)) {
                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_ONBOARDING_SHOWN, true).apply()
            }
        }

        showOnboardingIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        syncUI()
    }

    private fun handleButtonClick() {
        val action: () -> Unit = {
            if (!isAccessibilityServiceEnabled(ShortsBlockerService::class.java)) openAccessibilitySettings()
            else toggleBlockingState()
        }
        if (parentPinStore.isEnabled()) {
            pendingProtectedAction = action
            ParentPinDialog.newInstance(ParentPinDialog.Mode.VERIFY).show(supportFragmentManager, "ParentPinDialog")
        } else {
            action()
        }
    }

    private fun handleParentLockClick() {
        if (parentPinStore.isEnabled()) {
            ParentPinDialog.newInstance(ParentPinDialog.Mode.REMOVE).show(supportFragmentManager, "ParentPinDialog")
        } else {
            ParentPinDialog.newInstance(ParentPinDialog.Mode.CREATE).show(supportFragmentManager, "ParentPinDialog")
        }
    }

    private fun toggleBlockingState() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val currentState = prefs.getBoolean(KEY_BLOCKING_ACTIVE, true)
        val newState = !currentState

        prefs.edit().putBoolean(KEY_BLOCKING_ACTIVE, newState).apply()
        syncUI()
    }

    private fun syncUI() {
        val isSystemServiceEnabled = isAccessibilityServiceEnabled(ShortsBlockerService::class.java)

        if (!isSystemServiceEnabled) {
            updateUI(false, "Kapalı")
        } else {
            val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isBlockingActive = prefs.getBoolean(KEY_BLOCKING_ACTIVE, true)

            if (isBlockingActive) {
                updateUI(true, "Etkin")
            } else {
                updateUI(false, "Devre Dışı")
            }
        }
    }

    private fun updateUI(isActive: Boolean, statusMessage: String) {
        binding.statusIndicator.text = "Durum: $statusMessage"
        val isParentLockEnabled = parentPinStore.isEnabled()
        binding.parentLockButton.text = if (isParentLockEnabled) "Ebeveyn kilidini kaldır" else "Ebeveyn kilidi oluştur"
        binding.parentLockHint.visibility = if (isParentLockEnabled) View.VISIBLE else View.GONE

        if (isActive) {
            binding.statusIndicator.setTextColor(ContextCompat.getColor(this, R.color.accent_teal))
            binding.actionButton.text = "DURDUR"
            binding.actionButton.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.danger_red))
            binding.actionButton.icon = ContextCompat.getDrawable(this, android.R.drawable.ic_media_pause)
            binding.actionButton.iconTint = ColorStateList.valueOf(Color.WHITE)
        } else {
            binding.statusIndicator.setTextColor(ContextCompat.getColor(this, R.color.text_muted))
            binding.actionButton.text = "ETKİNLEŞTİR"
            binding.actionButton.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.primary_teal))
            binding.actionButton.icon = ContextCompat.getDrawable(this, android.R.drawable.ic_media_play)
            binding.actionButton.iconTint = ColorStateList.valueOf(Color.WHITE)
        }
    }

    fun isShortsBlockerServiceEnabled(): Boolean = isAccessibilityServiceEnabled(ShortsBlockerService::class.java)

    private fun isAccessibilityServiceEnabled(service: Class<*>): Boolean {
        val am = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)

        for (enabledService in enabledServices) {
            val serviceInfo = enabledService.resolveInfo.serviceInfo
            if (serviceInfo.packageName == packageName && serviceInfo.name == service.name) {
                return true
            }
        }
        return false
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
        } else {
            Toast.makeText(this, "Erişilebilirlik ayarları bu cihazda açılamadı.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showOnboardingIfNeeded() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ONBOARDING_SHOWN, false) && supportFragmentManager.findFragmentByTag("OnboardingDialog") == null) {
            OnboardingDialog().show(supportFragmentManager, "OnboardingDialog")
        }
    }
}
