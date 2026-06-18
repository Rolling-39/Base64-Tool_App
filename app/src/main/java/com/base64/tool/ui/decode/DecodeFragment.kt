package com.base64.tool.ui.decode

import android.graphics.BitmapFactory
import android.net.Uri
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
import com.base64.tool.databinding.FragmentDecodeBinding
import com.base64.tool.util.ClipboardUtils
import com.base64.tool.util.FileUtils
import com.base64.tool.util.SnackbarUtils
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.launch

class DecodeFragment : Fragment() {

    private var _binding: FragmentDecodeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DecodeViewModel by viewModels()

    private val createFile = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let { viewModel.saveToFile(requireContext(), it) }
    }

    private val saveImageFile = registerForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        uri?.let { viewModel.saveToFile(requireContext(), it) }
    }

    private val loadBase64File = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.loadFileContent(requireContext(), it)
            getBottomNav()?.let { nav ->
                SnackbarUtils.showThemed(binding.root, nav, "已加载，点击解密")
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDecodeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.inputBase64.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                viewModel.onInputChanged(s?.toString() ?: "")
            }
        })

        binding.textInputContainer.endIconMode =
            com.google.android.material.textfield.TextInputLayout.END_ICON_CLEAR_TEXT

        binding.toggleMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                val mode = when (checkedId) {
                    R.id.btn_mode_text -> DecodeMode.TEXT
                    R.id.btn_mode_file -> DecodeMode.FILE
                    else -> DecodeMode.TEXT
                }
                if (mode != viewModel.state.value.mode) {
                    binding.inputBase64.text?.clear()
                    viewModel.onInputChanged("")
                }
                viewModel.onModeChanged(mode)
            }
        }

        binding.btnDecode.setOnClickListener {
            viewModel.decode(requireContext())
        }

        binding.btnCancelDecode.setOnClickListener {
            viewModel.cancelDecode()
        }

        binding.btnLoadFile.setOnClickListener {
            loadBase64File.launch(arrayOf("text/*"))
        }

        binding.btnCopy.setOnClickListener {
            val text = viewModel.state.value.decodedText
            if (text.isNotEmpty()) {
                ClipboardUtils.copy(requireContext(), text)
                getBottomNav()?.let { nav ->
                    SnackbarUtils.showThemed(binding.root, nav, "已复制到剪贴板")
                }
            }
        }

        binding.btnSaveAs.setOnClickListener {
            createFile.launch(viewModel.getSaveFileName())
        }

        binding.btnSaveImage.setOnClickListener {
            // Force image extension if not already set
            val ext = viewModel.state.value.detectedExt
            val name = if (ext in listOf("jpg", "png", "gif", "webp", "bmp"))
                viewModel.getSaveFileName()
            else
                "decoded_image.png"
            saveImageFile.launch(name)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    // Loading / progress
                    if (state.isLoading) {
                        binding.progressArea.visibility = View.VISIBLE
                        binding.progressBar.max = 100
                        binding.progressBar.progress = state.progressPercent
                        binding.progressPercent.text = "${state.progressPercent}%"
                    } else {
                        binding.progressArea.visibility = View.GONE
                    }
                    binding.btnDecode.isEnabled = !state.isLoading
                    binding.toggleMode.isEnabled = !state.isLoading

                    // Mode-based visibility
                    if (state.mode == DecodeMode.TEXT) {
                        binding.textInputContainer.visibility = View.VISIBLE
                        binding.btnLoadFile.visibility = View.GONE
                    } else {
                        binding.textInputContainer.visibility = View.GONE
                        binding.btnLoadFile.visibility = View.VISIBLE
                    }

                    if (state.loadedFileName.isNotEmpty()) {
                        binding.loadedFileLabel.visibility = View.VISIBLE
                        binding.loadedFileLabel.text = "已加载文件: ${state.loadedFileName}"
                    } else {
                        binding.loadedFileLabel.visibility = View.GONE
                    }

                    binding.textResultContainer.visibility = View.GONE
                    binding.imageResultContainer.visibility = View.GONE
                    binding.fileResultContainer.visibility = View.GONE
                    binding.savedPathText.visibility = View.GONE
                    binding.imageSavedPathText.visibility = View.GONE
                    binding.detectedExtText.visibility = View.GONE

                    if (state.isImageResult) {
                        binding.imageResultContainer.visibility = View.VISIBLE
                        val info = if (state.decodedBytes != null) {
                            val sizeStr = FileUtils.formatSize(state.decodedBytes.size.toLong())
                            "图片 (${state.imageInfo}) | $sizeStr"
                        } else {
                            "图片 (${state.imageInfo})"
                        }
                        binding.imageInfoText.text = info
                        // Load from cached file if available, otherwise from bytes
                        if (state.cachedImagePath != null) {
                            try {
                                binding.imageResult.setImageURI(
                                    android.net.Uri.parse("file://${state.cachedImagePath}"))
                            } catch (_: Exception) {
                                state.decodedBytes?.let { bytes ->
                                    binding.imageResult.setImageBitmap(
                                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                                }
                            }
                        } else {
                            state.decodedBytes?.let { bytes ->
                                binding.imageResult.setImageBitmap(
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                            }
                        }
                    } else if (state.isFileResult) {
                        binding.fileResultContainer.visibility = View.VISIBLE
                        val info = if (state.fileSize.isNotEmpty()) "大小: ${state.fileSize}" else "二进制文件"
                        binding.fileInfoText.text = info
                        if (state.detectedExt.isNotEmpty()) {
                            binding.detectedExtText.visibility = View.VISIBLE
                            binding.detectedExtText.text = "检测到格式: .${state.detectedExt}"
                        }
                    } else if (state.isTextResult && state.decodedText.isNotEmpty()) {
                        binding.textResultContainer.visibility = View.VISIBLE
                        binding.resultText.text = state.decodedText
                    } else if (state.decodedBytes != null && !state.isTextResult && !state.isImageResult) {
                        binding.fileResultContainer.visibility = View.VISIBLE
                        val sizeStr = FileUtils.formatSize(state.decodedBytes.size.toLong())
                        binding.fileInfoText.text = "二进制文件 ($sizeStr)"
                        if (state.detectedExt.isNotEmpty()) {
                            binding.detectedExtText.visibility = View.VISIBLE
                            binding.detectedExtText.text = "检测到格式: .${state.detectedExt}"
                        }
                    }

                    state.savedPath?.let {
                        binding.savedPathText.visibility = View.VISIBLE
                        binding.savedPathText.text = it
                        binding.imageSavedPathText.visibility = View.VISIBLE
                        binding.imageSavedPathText.text = it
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

    private fun getBottomNav(): BottomNavigationView? =
        requireActivity().findViewById(R.id.bottom_nav)

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
