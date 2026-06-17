package com.base64.tool.ui.decode

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.base64.tool.util.Base64Utils
import com.base64.tool.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DecodeMode { TEXT, FILE }

data class DecodeUiState(
    val inputBase64: String = "",
    val mode: DecodeMode = DecodeMode.TEXT,
    val loadedFileName: String = "",
    val decodedText: String = "",
    val decodedBytes: ByteArray? = null,
    val isTextResult: Boolean = false,
    val isImageResult: Boolean = false,
    val imageInfo: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val savedPath: String? = null
)

class DecodeViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val MAX_TEXT_DISPLAY = 5000
    }

    private val _state = MutableStateFlow(DecodeUiState())
    val state: StateFlow<DecodeUiState> = _state.asStateFlow()

    private var loadedContent: String = ""

    fun onInputChanged(text: String) {
        _state.update { it.copy(inputBase64 = text) }
    }

    fun onModeChanged(mode: DecodeMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun loadFileContent(context: Context, uri: Uri): Boolean {
        return try {
            val text = FileUtils.readText(context, uri)
            if (text.length > 10_000_000) {
                _state.update { it.copy(error = "文件过大 (${text.length} 字符)，无法加载") }
                return false
            }
            loadedContent = text
            val name = FileUtils.getDisplayName(context, uri) ?: "unknown"
            _state.update { it.copy(loadedFileName = name, inputBase64 = "", error = null) }
            true
        } catch (e: Exception) {
            _state.update { it.copy(error = "读取失败: ${e.message}") }
            false
        }
    }

    fun decode(context: Context) {
        val input = loadedContent.ifEmpty { _state.value.inputBase64 }
        if (input.isBlank()) {
            _state.update { it.copy(error = "请输入 Base64 文本或加载文件") }
            return
        }
        if (!Base64Utils.isValidBase64(input)) {
            _state.update { it.copy(error = "无效的 Base64 输入") }
            return
        }

        viewModelScope.launch {
            _state.update {
                it.copy(isLoading = true, error = null, savedPath = null,
                    isImageResult = false, decodedText = "", isTextResult = false)
            }
            try {
                val bytes = Base64Utils.decode(input)
                val mode = _state.value.mode

                if (mode == DecodeMode.FILE) {
                    // File mode: check if it's an image first
                    val isImage = withContext(Dispatchers.IO) {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        opts.outWidth > 0 && opts.outHeight > 0
                    }
                    if (isImage) {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        _state.update {
                            it.copy(isLoading = false, decodedBytes = bytes,
                                isImageResult = true, imageInfo = "${opts.outWidth} × ${opts.outHeight}")
                        }
                    } else {
                        _state.update {
                            it.copy(isLoading = false, decodedBytes = bytes, isTextResult = false)
                        }
                    }
                } else {
                    // Text mode: decode as UTF-8
                    val text = String(bytes, Charsets.UTF_8)
                    val display = if (text.length > MAX_TEXT_DISPLAY) {
                        text.take(MAX_TEXT_DISPLAY) +
                            "\n\n... 文本过长已省略显示 (共 ${text.length} 字符)"
                    } else text
                    _state.update {
                        it.copy(isLoading = false, decodedText = display,
                            decodedBytes = bytes, isTextResult = true)
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = "出错了: ${e.message}") }
            }
        }
    }

    fun saveToFile(context: Context, uri: Uri) {
        val bytes = _state.value.decodedBytes ?: return
        viewModelScope.launch {
            try {
                FileUtils.writeBytes(context, uri, bytes)
                val name = FileUtils.getDisplayName(context, uri) ?: "file"
                _state.update { it.copy(savedPath = "已保存到 $name") }
            } catch (e: Exception) {
                _state.update { it.copy(error = "保存失败: ${e.message}") }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }
}
