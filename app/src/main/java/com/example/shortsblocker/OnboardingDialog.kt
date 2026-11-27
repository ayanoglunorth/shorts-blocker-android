package com.example.shortsblocker

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import com.example.shortsblocker.databinding.DialogOnboardingBinding

class OnboardingDialog : DialogFragment() {

    private var binding: DialogOnboardingBinding? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        dialog?.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        binding = DialogOnboardingBinding.inflate(inflater, container, false)
        return requireNotNull(binding).root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val viewBinding = requireNotNull(binding)
        viewBinding.restrictedSettingsSection.visibility = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) View.VISIBLE else View.GONE
        viewBinding.btnOpenAppSettings.setOnClickListener { openAppDetailsSettings() }
        viewBinding.btnOpenAccessibility.setOnClickListener { openAccessibilitySettings() }
        viewBinding.btnGotIt.setOnClickListener {
            parentFragmentManager.setFragmentResult(REQUEST_KEY, Bundle().apply {
                putBoolean(RESULT_SERVICE_ENABLED, isAccessibilityServiceEnabled())
            })
            dismiss()
        }
    }

    override fun onResume() {
        super.onResume()
        val enabled = isAccessibilityServiceEnabled()
        binding?.guideServiceStatus?.text = if (enabled) "✓ Erişilebilirlik servisi etkin. Kurulum tamamlandı." else "○ Servis henüz etkin değil. Aşağıdaki adımdan devam edin."
        binding?.btnGotIt?.text = if (enabled) "Tamamla" else "Daha sonra"
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    private fun isAccessibilityServiceEnabled(): Boolean = (activity as? MainActivity)?.isShortsBlockerServiceEnabled() ?: false

    private fun openAppDetailsSettings() {
        startSafely(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${requireContext().packageName}")))
    }

    private fun openAccessibilitySettings() = startSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    private fun startSafely(intent: Intent) {
        val currentContext = context ?: return
        if (intent.resolveActivity(currentContext.packageManager) != null) startActivity(intent)
        else Toast.makeText(currentContext, "Bu ayar sayfası bu cihazda açılamadı.", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val REQUEST_KEY = "setup_guide_request"
        const val RESULT_SERVICE_ENABLED = "service_enabled"
    }
}
