package com.base64.tool.ui.decode

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.base64.tool.util.Base64Utils
import com.base64.tool.util.ContentDetection
import com.base64.tool.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    val isFileResult: Boolean = false,
    val isImageResult: Boolean = false,
    val imageInfo: String = "",
    val detectedExt: String = "",
    val fileSize: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val savedPath: String? = null,
    val loadedFileUri: Uri? = null,
    val cachedImagePath: String? = null,
    val progressPercent: Int = 0,
    val elapsedSeconds: Float = 0f
)

class DecodeViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val MAX_TEXT_DISPLAY = 5000
    }

    private val app by lazy { getApplication<Application>() }
    private val _state = MutableStateFlow(DecodeUiState())
    val state: StateFlow<DecodeUiState> = _state.asStateFlow()

    private var loadedContent: String = ""
    private var loadedFileSize: Long = 0
    private var cachedOutputUri: Uri? = null
    private var decodeJob: Job? = null

    fun onInputChanged(text: String) {
        _state.update { it.copy(inputBase64 = text) }
    }

    fun onModeChanged(mode: DecodeMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun loadFileContent(context: Context, uri: Uri) {
        val name = FileUtils.getDisplayName(context, uri) ?: "unknown"
        val size = FileUtils.getSize(context, uri)

        if (_state.value.mode == DecodeMode.FILE) {
            // File mode: store URI only — never load content into memory
            loadedFileSize = size
            _state.update { it.copy(loadedFileName = name, loadedFileUri = uri, inputBase64 = "", error = null) }
            return
        }

        // Text mode: load content (with size check)
        if (size > 10_000_000) {
            _state.update { it.copy(error = "文件过大 (${FileUtils.formatSize(size)})，请使用文件模式解码") }
            return
        }
        try {
            loadedContent = FileUtils.readText(context, uri)
            _state.update { it.copy(loadedFileName = name, inputBase64 = "", loadedFileUri = null, error = null) }
        } catch (e: Exception) {
            _state.update { it.copy(error = "读取失败: ${e.message}") }
        }
    }

    fun decode(context: Context) {
        val current = _state.value

        // File mode with loaded URI: stream decode
        if (current.mode == DecodeMode.FILE && current.loadedFileUri != null) {
            decodeJob = viewModelScope.launch { decodeFromFile(context, current.loadedFileUri!!) }
            return
        }

        // Text mode or pasted input
        val input = loadedContent.ifEmpty { current.inputBase64 }
        if (input.isBlank()) {
            _state.update { it.copy(error = "请输入 Base64 文本或加载文件") }
            return
        }
        if (!Base64Utils.isValidBase64(input)) {
            _state.update { it.copy(error = "无效的 Base64 输入") }
            return
        }

        decodeJob = viewModelScope.launch {
            val startTime = System.currentTimeMillis()
            _state.update {
                it.copy(isLoading = true, error = null, isImageResult = false,
                    isFileResult = false, isTextResult = false, progressPercent = 0, elapsedSeconds = 0f)
            }
                    try {
                        val bytes = Base64Utils.decode(input)
                        val elapsed = (System.currentTimeMillis() - startTime) / 1000f
                        // Text mode: force UTF-8 text display
                        val text = String(bytes, Charsets.UTF_8)
                        val display = if (text.length > MAX_TEXT_DISPLAY) {
                            text.take(MAX_TEXT_DISPLAY) +
                                "\n\n... 文本过长已省略显示 (共 ${text.length} 字符)"
                        } else text
                        _state.update {
                            it.copy(isLoading = false, decodedText = display,
                                decodedBytes = bytes, isTextResult = true, elapsedSeconds = elapsed)
                        }
                    } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = "出错了: ${e.message}") }
            }
        }
    }

    private suspend fun decodeFromFile(context: Context, base64Uri: Uri) {
        val startTime = System.currentTimeMillis()
        val outFile = java.io.File(context.cacheDir, "decoded_tmp")
        outFile.parentFile?.mkdirs()
        outFile.createNewFile()
        val outUri = android.net.Uri.fromFile(outFile)

        _state.update {
            it.copy(isLoading = true, error = null, isImageResult = false,
                isFileResult = false, isTextResult = false, progressPercent = 0, elapsedSeconds = 0f)
        }

        try {
            Base64Utils.decodeStream(context, base64Uri, outUri, loadedFileSize) { _, _, pct ->
                _state.update { it.copy(progressPercent = pct) }
            }
            cachedOutputUri = outUri
            // Read sample for type detection only
            val sample = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(outUri)?.use { s ->
                    val buf = ByteArray(16384)
                    val n = s.read(buf)
                    buf.copyOfRange(0, n.coerceAtLeast(0))
                } ?: ByteArray(0)
            }
            val elapsed = (System.currentTimeMillis() - startTime) / 1000f
            showDecodedResult(sample, elapsed, true)
        } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, error = "出错了: ${e.message}") }
        }
    }

    private suspend fun showDecodedResult(sample: ByteArray, elapsed: Float, isLargeFile: Boolean) {
        val ext = ContentDetection.detectExtension(sample)
        val outSize: Long = if (cachedOutputUri != null) {
            java.io.File(cachedOutputUri!!.path!!).length()
        } else sample.size.toLong()
        val sizeStr = FileUtils.formatSize(outSize)
        val isImage = ext in listOf("jpg", "png", "gif", "webp", "bmp", "ico", "tiff")

        if (isLargeFile && isImage) {
            // Large image: decode preview from cached file (subsampled)
            val path = cachedOutputUri?.path ?: ""
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            opts.inJustDecodeBounds = false
            opts.inSampleSize = maxOf(1, (opts.outWidth.coerceAtLeast(1) * opts.outHeight.coerceAtLeast(1)) / (2048 * 2048))
            _state.update {
                it.copy(isLoading = false, decodedBytes = null,
                    isImageResult = true, imageInfo = "${opts.outWidth} × ${opts.outHeight}",
                    detectedExt = ext, elapsedSeconds = elapsed,
                    cachedImagePath = path)
            }
        } else if (isLargeFile) {
            _state.update {
                it.copy(isLoading = false, decodedBytes = null,
                    isFileResult = true, detectedExt = ext, fileSize = sizeStr,
                    elapsedSeconds = elapsed)
            }
        } else if (isImage) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(sample, 0, sample.size, opts)
            _state.update {
                it.copy(isLoading = false, decodedBytes = sample,
                    isImageResult = true, imageInfo = "${opts.outWidth} × ${opts.outHeight}",
                    detectedExt = ext, elapsedSeconds = elapsed)
            }
        } else if (sample.isEmpty() || ext.isEmpty()) {
            _state.update {
                it.copy(isLoading = false, decodedBytes = sample,
                    isFileResult = true, detectedExt = ext, fileSize = sizeStr,
                    elapsedSeconds = elapsed)
            }
        } else {
            _state.update {
                it.copy(isLoading = false, decodedBytes = sample,
                    isFileResult = true, detectedExt = ext, fileSize = sizeStr,
                    elapsedSeconds = elapsed)
            }
        }
    }

    fun cancelDecode() {
        decodeJob?.cancel()
        _state.update { it.copy(isLoading = false) }
    }

    fun saveToFile(context: Context, uri: Uri) {
        val src = cachedOutputUri
        if (src != null) {
            // Copy from cache file to destination
            viewModelScope.launch {
                try {
                    context.contentResolver.openInputStream(src)?.use { s ->
                        context.contentResolver.openOutputStream(uri)?.use { d ->
                            s.copyTo(d)
                        }
                    }
                    _state.update { it.copy(savedPath = "已保存") }
                } catch (e: Exception) {
                    _state.update { it.copy(error = "保存失败: ${e.message}") }
                }
            }
        } else {
            val bytes = _state.value.decodedBytes ?: return
            FileUtils.writeBytes(context, uri, bytes)
            _state.update { it.copy(savedPath = "已保存") }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun getSaveFileName(): String {
        val st = _state.value
        // Base name: strip .txt suffix from loaded filename
        val base = if (st.loadedFileName.endsWith(".txt", ignoreCase = true))
            st.loadedFileName.substring(0, st.loadedFileName.length - 4)
        else if (st.loadedFileName.isNotEmpty())
            st.loadedFileName
        else "decoded_file"
        // Add detected extension if present and not already in name
        val ext = st.detectedExt
        return if (ext.isNotEmpty() && !base.lowercase().endsWith(".$ext"))
            "$base.$ext"
        else base
    }
}
