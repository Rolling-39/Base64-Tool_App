package com.base64.tool.ui.batch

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
import androidx.recyclerview.widget.LinearLayoutManager
import com.base64.tool.R
import com.base64.tool.databinding.FragmentBatchBinding
import com.base64.tool.util.SafPermission
import com.base64.tool.util.SnackbarUtils
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.launch

class BatchFragment : Fragment() {

    private var _binding: FragmentBatchBinding? = null
    private val binding get() = _binding!!

    private val viewModel: BatchViewModel by viewModels()
    private val adapter = ResultAdapter()

    private val pickFolder = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            SafPermission.takePersistableReadWrite(requireContext(), it)
            viewModel.onFolderPicked(requireContext(), it)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBatchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.resultsList.layoutManager = LinearLayoutManager(requireContext())
        binding.resultsList.adapter = adapter

        binding.btnSelectFolder.setOnClickListener {
            pickFolder.launch(null)
        }

        binding.toggleMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                val mode = when (checkedId) {
                    R.id.btn_mode_encrypt -> BatchMode.ENCRYPT
                    R.id.btn_mode_decrypt -> BatchMode.DECRYPT
                    else -> BatchMode.ENCRYPT
                }
                viewModel.onModeChanged(mode)
            }
        }

        binding.btnStart.setOnClickListener {
            viewModel.start(requireContext())
        }

        binding.btnCancel.setOnClickListener {
            viewModel.cancel()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { state ->
                    // Folder label
                    if (state.folderName.isNotEmpty()) {
                        binding.folderLabel.visibility = View.VISIBLE
                        val countInfo = if (state.fileCount > 0)
                            " (${state.fileCount} 个文件)" else ""
                        binding.folderLabel.text = "已选: ${state.folderName}$countInfo"
                    } else {
                        binding.folderLabel.visibility = View.GONE
                    }

                    // Start / Cancel buttons
                    if (state.isRunning) {
                        binding.btnStart.visibility = View.GONE
                        binding.btnCancel.visibility = View.VISIBLE
                    } else {
                        binding.btnStart.visibility = View.VISIBLE
                        binding.btnCancel.visibility = View.GONE
                    }
                    binding.btnSelectFolder.isEnabled = !state.isRunning
                    binding.toggleMode.isEnabled = !state.isRunning

                    // Progress area
                    if (state.isRunning || state.progressTotal > 0) {
                        binding.progressArea.visibility = View.VISIBLE
                        val max = state.progressTotal.coerceAtLeast(1)
                        // Total file progress
                        binding.progressBar.max = max
                        binding.progressBar.progress = state.progressCurrent
                        binding.progressText.text = "${state.progressCurrent} / ${state.progressTotal}"

                        // Elapsed time
                        binding.progressTime.text = String.format("%.1f秒", state.elapsedSeconds)

                        // Current file progress
                        if (state.curFileName.isNotEmpty()) {
                            binding.curFileName.visibility = View.VISIBLE
                            binding.curFileName.text = "当前: ${state.curFileName}"
                            binding.curFileProgress.visibility = View.VISIBLE
                            binding.curFilePct.visibility = View.VISIBLE
                            binding.curFileProgress.max = 100
                            binding.curFileProgress.progress = state.curFileProgress
                            binding.curFilePct.text = "${state.curFileProgress}%"
                        } else {
                            binding.curFileName.visibility = View.GONE
                            binding.curFileProgress.visibility = View.GONE
                            binding.curFilePct.visibility = View.GONE
                        }
                    } else {
                        binding.progressArea.visibility = View.GONE
                    }

                    // Summary
                    if (state.summary.isNotEmpty()) {
                        binding.summaryText.visibility = View.VISIBLE
                        binding.summaryText.text = state.summary
                    } else {
                        binding.summaryText.visibility = View.GONE
                    }

                    // Results
                    adapter.submitList(state.results)

                    // Completion notification
                    if (state.isCompleted && state.summary.isNotEmpty()) {
                        getBottomNav()?.let { nav ->
                            SnackbarUtils.showThemed(binding.root, nav, state.summary)
                        }
                        viewModel.clearCompleted()
                    }

                    // Error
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
