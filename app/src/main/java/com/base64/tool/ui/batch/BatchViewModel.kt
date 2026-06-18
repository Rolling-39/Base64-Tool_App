package com.base64.tool.ui.batch

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.documentfile.provider.DocumentFile
import com.base64.tool.data.model.BatchResult
import com.base64.tool.util.Base64Utils
import com.base64.tool.util.ContentDetection
import com.base64.tool.util.FileUtils
import com.base64.tool.util.ProgressCallback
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
    val error: String? = null,
    // Dual progress
    val curFileProgress: Int = 0,
    val curFileName: String = "",
    val curFileDone: Long = 0L,
    val curFileTotal: Long = 0L,
    val elapsedSeconds: Float = 0f,
    val perFileTimings: List<Float> = emptyList()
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
            val startTime = System.currentTimeMillis()
            _state.update {
                it.copy(isRunning = true, results = emptyList(),
                    summary = "", error = null, isCompleted = false,
                    curFileProgress = 0, curFileName = "", curFileDone = 0, curFileTotal = 0,
                    elapsedSeconds = 0f, perFileTimings = emptyList())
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
                val perFileTimings = mutableListOf<Float>()

                for ((index, docFile) in files.withIndex()) {
                    if (!isActive) break

                    val fileName = docFile.name ?: "unknown"
                    val fileStart = System.currentTimeMillis()
                    _state.update {
                        it.copy(curFileName = fileName, curFileProgress = 0,
                            curFileDone = 0, curFileTotal = 0)
                    }
                    try {
                        if (mode == BatchMode.ENCRYPT) {
                            doEncrypt(context, docFile) { done, total, pct ->
                                _state.update { it.copy(curFileDone = done, curFileTotal = total, curFileProgress = pct) }
                            }
                            val duration = (System.currentTimeMillis() - fileStart) / 1000f
                            perFileTimings.add(duration)
                            results.add(BatchResult(fileName, true, "$fileName → $fileName.txt (${"%.1f".format(duration)}s)"))
                            successCount++
                        } else {
                            if (!fileName.endsWith(".txt")) {
                                results.add(BatchResult(fileName, false, "跳过(非.txt)"))
                                skipCount++
                            } else {
                                val finalName = doDecrypt(context, docFile) { done, total, pct ->
                                    _state.update { it.copy(curFileDone = done, curFileTotal = total, curFileProgress = pct) }
                                }
                                val duration = (System.currentTimeMillis() - fileStart) / 1000f
                                perFileTimings.add(duration)
                                results.add(
                                    BatchResult(fileName, true, "$fileName → $finalName (${"%.1f".format(duration)}s)"))
                                successCount++
                            }
                        }
                    } catch (e: Exception) {
                        results.add(BatchResult(fileName, false, "失败: ${e.message}"))
                        failCount++
                    }

                    val elapsed = (System.currentTimeMillis() - startTime) / 1000f
                    _state.update {
                        it.copy(
                            progressCurrent = index + 1,
                            results = results.toList(),
                            elapsedSeconds = elapsed
                        )
                    }
                }

                val elapsed = (System.currentTimeMillis() - startTime) / 1000f
                val summary = buildString {
                    append("完成。成功: $successCount")
                    if (failCount > 0) append("，失败: $failCount")
                    if (skipCount > 0) append("，跳过: $skipCount")
                    append(" (${"%.1f".format(elapsed)}秒)")
                }

                _state.update {
                    it.copy(isRunning = false, isCompleted = true, summary = summary,
                        elapsedSeconds = elapsed)
                }
            } catch (e: Exception) {
                _state.update { it.copy(isRunning = false, error = "出错了: ${e.message}") }
            }
        }
    }

    fun cancel() {
        batchJob?.cancel()
        _state.update {
            it.copy(isRunning = false, summary = "已取消", isCompleted = true)
        }
    }

    private suspend fun doEncrypt(context: Context, docFile: DocumentFile, onProgress: ProgressCallback? = null) {
        val folder = docFile.parentFile ?: return
        val outputName = "${docFile.name}.txt"
        folder.findFile(outputName)?.delete()
        val outputFile = folder.createFile("text/plain", outputName)
            ?: throw java.io.IOException("无法创建输出文件")
        Base64Utils.encodeStream(context, docFile.uri, outputFile.uri, onProgress = onProgress)
    }

    private suspend fun doDecrypt(context: Context, docFile: DocumentFile, onProgress: ProgressCallback? = null): String {
        val folder = docFile.parentFile ?: throw java.io.IOException("无法获取父目录")
        val fileName = docFile.name ?: throw java.io.IOException("无法获取文件名")
        var outputName = fileName.removeSuffix(".txt")
        // Decode to temp name first, then rename with detected extension
        folder.findFile(outputName)?.delete()
        val outputFile = folder.createFile("application/octet-stream", outputName)
            ?: throw java.io.IOException("无法创建输出文件")
        Base64Utils.decodeStream(context, docFile.uri, outputFile.uri, onProgress = onProgress)
        // Detect file format and rename if needed
        val ext = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(outputFile.uri)?.use { s ->
                val buf = ByteArray(16384)
                val n = s.read(buf)
                ContentDetection.detectExtension(buf.copyOfRange(0, n.coerceAtLeast(0)))
            } ?: ""
        }
        if (ext.isNotEmpty() && !outputName.lowercase().endsWith(".$ext")) {
            val newName = "$outputName.$ext"
            folder.findFile(newName)?.delete()
            val renamed = folder.createFile("application/octet-stream", newName)
            if (renamed != null) {
                // Copy bytes from old to new, then delete old
                context.contentResolver.openInputStream(outputFile.uri)?.use { s ->
                    context.contentResolver.openOutputStream(renamed.uri)?.use { d ->
                        s.copyTo(d)
                    }
                }
                outputFile.delete()
                outputName = newName
            }
        }
        return outputName
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun clearCompleted() {
        _state.update { it.copy(isCompleted = false, summary = "") }
    }
}
