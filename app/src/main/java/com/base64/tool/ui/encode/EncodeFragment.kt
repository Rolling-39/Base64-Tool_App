package com.base64.tool.ui.encode

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.base64.tool.R
import com.base64.tool.databinding.FragmentEncodeBinding
import com.base64.tool.util.ClipboardUtils
import com.base64.tool.util.FileUtils
import com.base64.tool.util.SnackbarUtils
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.launch

class EncodeFragment : Fragment() {

    private var _binding: FragmentEncodeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: EncodeViewModel by viewModels()

    private val pickFile = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            requireContext().contentResolver.takePersistableUriPermission(
                it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            viewModel.onFilePicked(requireContext(), it)
        }
    }

    private val saveResultFile = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        uri?.let {
            try {
                viewModel.saveResultToFile(requireContext(), it)
                getBottomNav()?.let { nav ->
                    SnackbarUtils.showThemed(binding.root, nav, "已保存")
                }
            } catch (e: Exception) {
                getBottomNav()?.let { nav ->
                    SnackbarUtils.showThemed(binding.root, nav, "保存失败: ${e.message}")
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentEncodeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.toggleMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                val mode = when (checkedId) {
                    R.id.btn_mode_text -> EncodeMode.TEXT
                    R.id.btn_mode_file -> EncodeMode.FILE
                    else -> EncodeMode.TEXT
                }
                viewModel.onModeChanged(mode)
            }
        }

        binding.inputText.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                viewModel.onInputTextChanged(s?.toString() ?: "")
            }
        })

        binding.textInputContainer.endIconMode =
            com.google.android.material.textfield.TextInputLayout.END_ICON_CLEAR_TEXT

        binding.btnPickFile.setOnClickListener {
            pickFile.launch(arrayOf("*/*"))
        }

        binding.btnEncode.setOnClickListener {
            if (viewModel.state.value.mode == EncodeMode.FILE && viewModel.isLargeFile()) {
                showLargeFileWarning {
                    viewModel.encode(requireContext())
                }
            } else {
                viewModel.encode(requireContext())
            }
        }

        binding.btnCancelEncode.setOnClickListener {
            viewModel.cancelEncode()
        }

        binding.btnCopy.setOnClickListener {
            if (viewModel.isFileMode()) {
                getBottomNav()?.let { nav ->
                    SnackbarUtils.showThemed(binding.root, nav, "文件模式请使用「另存为文本文件」保存")
                }
                return@setOnClickListener
            }
            val result = viewModel.getFullResult()
            if (result.isNotEmpty()) {
                ClipboardUtils.copy(requireContext(), result)
                val msg = if (result.length > 500_000)
                    "已复制 (${result.length} 字符)。注意: 超大文本可能被系统剪贴板截断，建议用「另存为文本文件」"
                else "已复制到剪贴板"
                getBottomNav()?.let { nav ->
                    SnackbarUtils.showThemed(binding.root, nav, msg,
                        if (result.length > 500_000) android.widget.Toast.LENGTH_LONG
                        else android.widget.Toast.LENGTH_SHORT)
                }
            }
        }

        binding.btnSaveResult.setOnClickListener {
            val name = viewModel.getBaseName() + ".txt"
            saveResultFile.launch(name)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    if (state.mode == EncodeMode.TEXT) {
                        binding.textInputContainer.visibility = View.VISIBLE
                        binding.filePickArea.visibility = View.GONE
                    } else {
                        binding.textInputContainer.visibility = View.GONE
                        binding.filePickArea.visibility = View.VISIBLE
                    }

                    if (state.pickedFileName != null) {
                        binding.pickedFileLabel.visibility = View.VISIBLE
                        binding.pickedFileLabel.text =
                            "已选文件: ${state.pickedFileName}\n大小: ${FileUtils.formatSize(state.pickedFileSize)}"
                    } else {
                        binding.pickedFileLabel.visibility = View.GONE
                    }

                    if (state.isLoading) {
                        binding.loadingArea.visibility = View.VISIBLE
                        binding.btnEncode.isEnabled = false
                        binding.btnEncode.text = "加密中..."
                        binding.toggleMode.isEnabled = false
                        binding.btnPickFile.isEnabled = false
                        binding.inputText.isEnabled = false
                        // Progress bar
                        binding.progressBar.max = 100
                        binding.progressBar.progress = state.progressPercent
                        binding.progressPercent.text = "${state.progressPercent}%"
                        binding.progressTime.text = ""
                    } else {
                        binding.loadingArea.visibility = View.GONE
                        binding.btnEncode.isEnabled = true
                        binding.btnEncode.text = "加密"
                        binding.toggleMode.isEnabled = true
                        binding.btnPickFile.isEnabled = true
                        binding.inputText.isEnabled = true
                    }

                    if (!state.isLoading && state.statusMessage.isNotEmpty()) {
                        binding.statusText.visibility = View.VISIBLE
                        binding.statusText.text = state.statusMessage
                    } else if (!state.isLoading) {
                        binding.statusText.visibility = View.GONE
                    }

                    if (state.hasResult) {
                        binding.resultArea.visibility = View.VISIBLE
                        val isFileResult = state.mode == EncodeMode.FILE
                        binding.resultCard.visibility = if (isFileResult) View.GONE else View.VISIBLE
                        binding.btnCopy.visibility = if (isFileResult) View.GONE else View.VISIBLE
                        if (!isFileResult) {
                            binding.resultText.text = state.resultDisplay
                            binding.btnCopy.isEnabled = true
                        }
                        binding.btnSaveResult.isEnabled = true
                    } else {
                        binding.resultArea.visibility = View.GONE
                    }

                    if (state.isSuccess) {
                        getBottomNav()?.let { nav ->
                            SnackbarUtils.showThemed(binding.root, nav,
                                "加密成功，已生成 ${state.resultLength} 字符")
                        }
                        viewModel.clearSuccess()
                    }

                    state.error?.let { err ->
                        getBottomNav()?.let { nav ->
                            SnackbarUtils.showThemed(binding.root, nav, err,
                                android.widget.Toast.LENGTH_LONG)
                        }
                        viewModel.clearError()
                    }
                }
            }
        }
    }

    private fun showLargeFileWarning(onContinue: () -> Unit) {
        val size = FileUtils.formatSize(viewModel.state.value.pickedFileSize)
        AlertDialog.Builder(requireContext())
            .setTitle("大文件警告")
            .setMessage("此文件大小为 $size，处理大文件可能导致卡顿或内存不足。是否继续？")
            .setPositiveButton("继续") { _, _ -> onContinue() }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun getBottomNav(): BottomNavigationView? =
        requireActivity().findViewById(R.id.bottom_nav)

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
