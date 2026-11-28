package com.omega.kurmanjitranslator

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TranslatorState(
    val uri: Uri? = null,
    val fileName: String = "",
    val arabic: Boolean = true,
    val english: Boolean = true,
    val busy: Boolean = false,
    val transcript: String? = null,
    val arabicSrt: String? = null,
    val englishSrt: String? = null,
    val error: String? = null
)

class TranslatorViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(TranslatorState())
    val state: StateFlow<TranslatorState> = _state.asStateFlow()
    private val repository = TranslationRepository(app)

    fun setFile(uri: Uri) {
        val name = getApplication<Application>().contentResolver.query(uri, null, null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else "Selected media" }
            ?: "Selected media"
        _state.value = _state.value.copy(uri = uri, fileName = name, error = null)
    }

    fun toggleArabic() { _state.value = _state.value.copy(arabic = !_state.value.arabic) }
    fun toggleEnglish() { _state.value = _state.value.copy(english = !_state.value.english) }

    fun translate() {
        val current = _state.value
        val uri = current.uri ?: return
        viewModelScope.launch {
            _state.value = current.copy(busy = true, error = null)
            runCatching {
                withContext(Dispatchers.IO) { repository.translate(uri, current.arabic, current.english) }
            }.onSuccess { result ->
                _state.value = _state.value.copy(
                    busy = false, transcript = result.transcript,
                    arabicSrt = result.arabicSrt, englishSrt = result.englishSrt
                )
            }.onFailure { e ->
                _state.value = _state.value.copy(busy = false, error = e.message ?: "حدث خطأ غير معروف")
            }
        }
    }
}
