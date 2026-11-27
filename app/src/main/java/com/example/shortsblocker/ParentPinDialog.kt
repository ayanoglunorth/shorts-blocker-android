package com.example.shortsblocker

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.DialogFragment
import com.example.shortsblocker.databinding.DialogParentPinBinding

class ParentPinDialog : DialogFragment() {

    private var binding: DialogParentPinBinding? = null
    private val pinStore: ParentPinStore by lazy { ParentPinStore(requireContext().applicationContext) }
    private val mode: Mode by lazy { Mode.valueOf(requireArguments().getString(ARG_MODE) ?: Mode.VERIFY.name) }

    enum class Mode { CREATE, VERIFY, REMOVE }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        return super.onCreateDialog(savedInstanceState).apply {
            window?.setBackgroundDrawableResource(android.R.color.transparent)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = DialogParentPinBinding.inflate(inflater, container, false)
        return requireNotNull(binding).root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val viewBinding = requireNotNull(binding)
        val isCreate = mode == Mode.CREATE
        viewBinding.pinConfirmLayout.visibility = if (isCreate) View.VISIBLE else View.GONE
        viewBinding.pinTitle.text = when (mode) {
            Mode.CREATE -> "Ebeveyn PIN'i oluştur"
            Mode.REMOVE -> "Ebeveyn kilidini kaldır"
            Mode.VERIFY -> "Ebeveyn PIN'i"
        }
        viewBinding.pinDescription.text = when (mode) {
            Mode.CREATE -> "4-8 haneli bir PIN belirleyin. Bu PIN, engeli açıp kapatırken istenir."
            Mode.REMOVE -> "Kilidi kaldırmak için PIN'i girin."
            Mode.VERIFY -> "Devam etmek için ebeveyn PIN'ini girin."
        }
        viewBinding.pinConfirmButton.text = if (isCreate) "PIN'i Kaydet" else "Doğrula"
        viewBinding.pinCancelButton.setOnClickListener { dismiss() }
        viewBinding.pinConfirmButton.setOnClickListener { submit() }
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    private fun submit() {
        val viewBinding = requireNotNull(binding)
        val pin = viewBinding.pinInput.text?.toString().orEmpty()
        if (!pin.matches(Regex("\\d{4,8}"))) {
            viewBinding.pinInputLayout.error = "PIN 4-8 rakam olmalıdır."
            return
        }
        viewBinding.pinInputLayout.error = null

        if (mode == Mode.CREATE) {
            val confirmation = viewBinding.pinConfirmInput.text?.toString().orEmpty()
            if (pin != confirmation) {
                viewBinding.pinConfirmLayout.error = "PIN'ler eşleşmiyor."
                return
            }
            viewBinding.pinConfirmLayout.error = null
            if (pinStore.create(pin.toCharArray())) {
                sendResult(RESULT_CREATED)
                dismiss()
            } else {
                showError("PIN güvenli biçimde kaydedilemedi. Lütfen tekrar deneyin.")
            }
            return
        }

        when (val result = pinStore.verify(pin.toCharArray())) {
            ParentPinStore.VerificationResult.Success -> {
                sendResult(if (mode == Mode.REMOVE) RESULT_REMOVE_CONFIRMED else RESULT_VERIFIED)
                dismiss()
            }
            is ParentPinStore.VerificationResult.Locked -> {
                val seconds = ((result.remainingMillis + 999) / 1000)
                showError("Çok fazla deneme yapıldı. $seconds saniye bekleyin.")
            }
            ParentPinStore.VerificationResult.Incorrect -> showError("PIN doğru değil.")
        }
    }

    private fun showError(message: String) {
        binding?.pinInputLayout?.error = message
    }

    private fun sendResult(result: String) {
        parentFragmentManager.setFragmentResult(REQUEST_KEY, Bundle().apply { putString(RESULT_KEY, result) })
    }

    companion object {
        const val REQUEST_KEY = "parent_pin_request"
        const val RESULT_KEY = "parent_pin_result"
        const val RESULT_CREATED = "created"
        const val RESULT_VERIFIED = "verified"
        const val RESULT_REMOVE_CONFIRMED = "remove_confirmed"
        private const val ARG_MODE = "mode"

        fun newInstance(mode: Mode): ParentPinDialog = ParentPinDialog().apply {
            arguments = Bundle().apply { putString(ARG_MODE, mode.name) }
        }
    }
}
