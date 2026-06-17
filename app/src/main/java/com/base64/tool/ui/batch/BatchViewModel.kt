package com.base64.tool.ui.batch

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.documentfile.provider.DocumentFile
import com.base64.tool.data.model.BatchResult
import com.base64.tool.util.Base64Utils
import com.base64.tool.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BatchMode { ENCRYPT, DECRYPT }

data class BatchUiState(
    val folderUri: Uri? = null,
    val folderName: String = "",
    val fileCount: Int = 0,
    val mode: BatchMode = BatchMode.ENCRYPT,
    val isRunning: Boolean = false,
    val isCompleted: Boolean = false,
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val results: List<BatchResult> = emptyList(),
    val summary: String = "",
    val error: String? = null
)

class BatchViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(BatchUiState())
    val state: StateFlow<BatchUiState> = _state.asStateFlow()

    private var batchJob: Job? = null

    fun onFolderPicked(context: Context, uri: Uri) {
        val docFile = DocumentFile.fromTreeUri(context, uri)
        val files = FileUtils.listFilesInTree(context, uri)
        _state.update {
            it.copy(
                folderUri = uri,
                folderName = docFile?.name ?: "未知文件夹",
                fileCount = files.size,
                isCompleted = false,
                results = emptyList(),
                summary = ""
            )
        }
    }

    fun onModeChanged(mode: BatchMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun start(context: Context) {
        val folderUri = _state.value.folderUri
        if (folderUri == null) {
            _state.update { it.copy(error = "请先选择文件夹") }
            return
        }
        if (_state.value.isRunning) return

        batchJob = viewModelScope.launch {
            _state.update {
                it.copy(isRunning = true, results = emptyList(),
                    summary = "", error = null, isCompleted = false)
            }
            try {
                val files = withContext(Dispatchers.IO) {
                    FileUtils.listFilesInTree(context, folderUri)
                }
                if (files.isEmpty()) {
                    _state.update { it.copy(isRunning = false, summary = "文件夹中没有文件") }
                    return@launch
                }

                _state.update { it.copy(progressTotal = files.size, progressCurrent = 0) }

                val mode = _state.value.mode
                var successCount = 0
                var failCount = 0
                var skipCount = 0
                val results = mutableListOf<BatchResult>()

                for ((index, docFile) in files.withIndex()) {
                    if (!isActive) break // respect cancellation

                    val fileName = docFile.name ?: "unknown"
                    try {
                        if (mode == BatchMode.ENCRYPT) {
                            doEncrypt(context, docFile)
                            results.add(BatchResult(fileName, true, "$fileName → $fileName.txt"))
                            successCount++
                        } else {
                            if (!fileName.endsWith(".txt")) {
                                results.add(BatchResult(fileName, false, "跳过(非.txt文件)"))
                                skipCount++
                            } else {
                                doDecrypt(context, docFile)
                                val outputName = fileName.removeSuffix(".txt")
                                results.add(
                                    BatchResult(fileName, true, "$fileName → $outputName"))
                                successCount++
                            }
                        }
                    } catch (e: Exception) {
                        results.add(BatchResult(fileName, false, "失败: ${e.message}"))
                        failCount++
                    }

                    _state.update {
                        it.copy(progressCurrent = index + 1, results = results.toList())
                    }
                }

                val summary = buildString {
                    append("完成。成功: $successCount")
                    if (failCount > 0) append("，失败: $failCount")
                    if (skipCount > 0) append("，跳过: $skipCount")
                }

                _state.update {
                    it.copy(isRunning = false, isCompleted = true, summary = summary)
                }
            } catch (e: Exception) {
                _state.update { it.copy(isRunning = false, error = "出错了: ${e.message}") }
            }
        }
    }

    fun cancel() {
        batchJob?.cancel()
        _state.update {
            it.copy(isRunning = false, summary = "已取消",
                isCompleted = true)
        }
    }

    private suspend fun doEncrypt(context: Context, docFile: DocumentFile) {
        val folder = docFile.parentFile ?: return
        val outputName = "${docFile.name}.txt"
        folder.findFile(outputName)?.delete()
        val outputFile = folder.createFile("text/plain", outputName)
            ?: throw java.io.IOException("无法创建输出文件")
        Base64Utils.encodeStream(context, docFile.uri, outputFile.uri)
    }

    private suspend fun doDecrypt(context: Context, docFile: DocumentFile) {
        val folder = docFile.parentFile ?: return
        val fileName = docFile.name ?: throw java.io.IOException("无法获取文件名")
        val outputName = fileName.removeSuffix(".txt")
        folder.findFile(outputName)?.delete()
        val outputFile = folder.createFile("application/octet-stream", outputName)
            ?: throw java.io.IOException("无法创建输出文件")
        Base64Utils.decodeStream(context, docFile.uri, outputFile.uri)
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun clearCompleted() {
        _state.update { it.copy(isCompleted = false, summary = "") }
    }
}
