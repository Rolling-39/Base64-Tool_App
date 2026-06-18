package com.base64.tool.ui.encode

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.base64.tool.data.prefs.SettingsRepository
import com.base64.tool.util.Base64Utils
import com.base64.tool.util.FileUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EncodeMode { TEXT, FILE }

data class EncodeUiState(
    val mode: EncodeMode = EncodeMode.TEXT,
    val inputText: String = "",
    val pickedFileName: String? = null,
    val pickedFileSize: Long = 0L,
    val pickedFileUri: Uri? = null,
    val hasResult: Boolean = false,
    val resultDisplay: String = "",
    val resultLength: Int = 0,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val statusMessage: String = "",
    val error: String? = null,
    // Progress fields
    val progressPercent: Int = 0,
    val progressDone: Long = 0L,
    val progressTotal: Long = 0L,
    val elapsedSeconds: Float = 0f
)

class EncodeViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val MAX_DISPLAY_CHARS = 3000
    }

    private val _state = MutableStateFlow(EncodeUiState())
    val state: StateFlow<EncodeUiState> = _state.asStateFlow()

    private var fullResult: String = ""
    private var cachedFileUri: Uri? = null
    private var baseName: String = ""
    private var encodeJob: Job? = null

    fun onModeChanged(mode: EncodeMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun onInputTextChanged(text: String) {
        _state.update { it.copy(inputText = text) }
    }

    fun onFilePicked(context: Context, uri: Uri) {
        val name = FileUtils.getDisplayName(context, uri) ?: "unknown"
        val size = FileUtils.getSize(context, uri)
        _state.update {
            it.copy(
                pickedFileName = name,
                pickedFileSize = size,
                pickedFileUri = uri
            )
        }
    }

    fun encode(context: Context) {
        val current = _state.value

        if (current.mode == EncodeMode.TEXT && current.inputText.isBlank()) {
            _state.update { it.copy(error = "请输入要加密的文本") }
            return
        }
        if (current.mode == EncodeMode.FILE && current.pickedFileUri == null) {
            _state.update { it.copy(error = "请选择一个文件") }
            return
        }

        encodeJob = viewModelScope.launch {
            val startTime = System.currentTimeMillis()
            _state.update {
                it.copy(isLoading = true, isSuccess = false, error = null,
                    hasResult = false, resultDisplay = "", resultLength = 0,
                    progressPercent = 0, progressDone = 0L, progressTotal = 0L,
                    elapsedSeconds = 0f)
            }
            fullResult = ""
            cachedFileUri = null
            baseName = current.pickedFileName ?: "encoded"
            try {
                if (current.mode == EncodeMode.FILE && current.pickedFileUri != null) {
                    // File mode: stream encode to cache (no memory load)
                    val outName = baseName + ".txt"
                    val outFile = java.io.File(context.cacheDir, outName)
                    outFile.parentFile?.mkdirs()
                    outFile.createNewFile()
                    val outUri = android.net.Uri.fromFile(outFile)
                    Base64Utils.encodeStream(context, current.pickedFileUri, outUri, current.pickedFileSize) { done, total, pct ->
                        _state.update { it.copy(progressDone = done, progressTotal = total, progressPercent = pct) }
                    }
                    cachedFileUri = outUri
                    // Show minimal info — don't load the full result
                    val outSize = outFile.length()
                    val elapsed = (System.currentTimeMillis() - startTime) / 1000f
                    _state.update {
                        it.copy(
                            hasResult = true,
                            resultDisplay = "文件: $outName",
                            resultLength = outSize.toInt(),
                            isLoading = false, isSuccess = true,
                            statusMessage = "加密完成 (${FileUtils.formatSize(current.pickedFileSize)} → ${FileUtils.formatSize(outSize)}，${elapsed.toInt()}秒)",
                            elapsedSeconds = elapsed
                        )
                    }
                } else {
                    // Text mode: encode in memory
                    val result = Base64Utils.encodeText(current.inputText)
                    fullResult = result
                    val elapsed = (System.currentTimeMillis() - startTime) / 1000f
                    val display = if (result.length > MAX_DISPLAY_CHARS) {
                        result.take(MAX_DISPLAY_CHARS) +
                            "\n\n... 结果过长已省略显示 (共 ${result.length} 字符)\n点击下方按钮复制完整内容"
                    } else result
                    _state.update {
                        it.copy(
                            hasResult = true, resultDisplay = display,
                            resultLength = result.length, isLoading = false, isSuccess = true,
                            statusMessage = "加密成功，共 ${result.length} 字符",
                            elapsedSeconds = elapsed
                        )
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(isLoading = false, error = "出错了: ${e.message}")
                }
            }
        }
    }

    fun cancelEncode() {
        encodeJob?.cancel()
        _state.update { it.copy(isLoading = false, statusMessage = "已取消") }
    }

    fun getFullResult(): String = fullResult

    fun saveResultToFile(context: Context, destUri: Uri) {
        val srcUri = cachedFileUri
        if (srcUri != null) {
            // File mode: copy from cache to destination
            context.contentResolver.openInputStream(srcUri)?.use { src ->
                context.contentResolver.openOutputStream(destUri)?.use { dst ->
                    src.copyTo(dst)
                }
            }
        } else if (fullResult.isNotEmpty()) {
            // Text mode: write string
            context.contentResolver.openOutputStream(destUri)?.use {
                it.write(fullResult.toByteArray(Charsets.UTF_8))
            }
        }
    }

    fun isFileMode(): Boolean = _state.value.mode == EncodeMode.FILE

    fun getBaseName(): String {
        val state = _state.value
        return if (state.mode == EncodeMode.FILE && state.pickedFileName != null)
            state.pickedFileName
        else "base64_result"
    }

    fun clearSuccess() {
        _state.update { it.copy(isSuccess = false) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun isLargeFile(): Boolean {
        return _state.value.pickedFileSize > SettingsRepository.LARGE_FILE_THRESHOLD
    }
}
