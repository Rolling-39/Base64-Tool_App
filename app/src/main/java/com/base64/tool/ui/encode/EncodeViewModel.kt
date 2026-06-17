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
    val error: String? = null
)

class EncodeViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val MAX_DISPLAY_CHARS = 3000
    }

    private val _state = MutableStateFlow(EncodeUiState())
    val state: StateFlow<EncodeUiState> = _state.asStateFlow()

    private var fullResult: String = ""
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

        // Validate based on mode
        if (current.mode == EncodeMode.TEXT && current.inputText.isBlank()) {
            _state.update { it.copy(error = "请输入要加密的文本") }
            return
        }
        if (current.mode == EncodeMode.FILE && current.pickedFileUri == null) {
            _state.update { it.copy(error = "请选择一个文件") }
            return
        }

        encodeJob = viewModelScope.launch {
            _state.update {
                it.copy(isLoading = true, isSuccess = false, error = null,
                    hasResult = false, resultDisplay = "", resultLength = 0)
            }
            fullResult = ""
            try {
                val result = if (current.mode == EncodeMode.FILE && current.pickedFileUri != null) {
                    Base64Utils.encodeFileToString(context, current.pickedFileUri)
                } else {
                    Base64Utils.encodeText(current.inputText)
                }
                fullResult = result
                val display = if (result.length > MAX_DISPLAY_CHARS) {
                    result.take(MAX_DISPLAY_CHARS) +
                        "\n\n... 结果过长已省略显示 (共 ${result.length} 字符)\n点击下方按钮复制完整内容"
                } else {
                    result
                }
                _state.update {
                    it.copy(
                        hasResult = true,
                        resultDisplay = display,
                        resultLength = result.length,
                        isLoading = false,
                        isSuccess = true,
                        statusMessage = "加密成功，共 ${result.length} 字符"
                    )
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
