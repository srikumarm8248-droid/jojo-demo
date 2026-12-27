package com.widgetverse.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.widgetverse.app.data.WidgetDatabase
import com.widgetverse.app.data.WidgetDesignEntity
import com.widgetverse.app.file.ValidationResult
import com.widgetverse.app.file.WidgetFileRepository
import com.widgetverse.app.file.WidgetFileValidator
import com.widgetverse.app.model.WidgetFileDocument
import com.widgetverse.app.widget.WidgetPinHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingImportPreview(
    val document: WidgetFileDocument,
    val sourceLabel: String
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = WidgetDatabase.getInstance(application).widgetDao()
    private val repository = WidgetFileRepository(application, dao)

    val savedDesigns: StateFlow<List<WidgetDesignEntity>> = dao.observeAllDesigns()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _pendingPreview = MutableStateFlow<PendingImportPreview?>(null)
    val pendingPreview: StateFlow<PendingImportPreview?> = _pendingPreview.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _showManualPinGuide = MutableStateFlow(false)
    val showManualPinGuide: StateFlow<Boolean> = _showManualPinGuide.asStateFlow()

    fun handleIncomingUri(uri: Uri, sourceLabel: String = "Widget file") {
        viewModelScope.launch {
            when (val result = repository.importFromUri(uri)) {
                is ValidationResult.Valid -> {
                    _pendingPreview.value = PendingImportPreview(result.document, sourceLabel)
                }
                is ValidationResult.Invalid -> {
                    _errorMessage.value = result.userMessage
                }
            }
        }
    }

    fun openSampleFile(fileName: String) {
        viewModelScope.launch {
            when (val result = repository.importFromAssetSample(fileName)) {
                is ValidationResult.Valid -> {
                    _pendingPreview.value = PendingImportPreview(result.document, "Sample: $fileName")
                }
                is ValidationResult.Invalid -> {
                    _errorMessage.value = result.userMessage
                }
            }
        }
    }

    fun previewSavedDesign(entity: WidgetDesignEntity) {
        try {
            val doc = WidgetFileValidator.json.decodeFromString<WidgetFileDocument>(entity.documentJson)
            _pendingPreview.value = PendingImportPreview(doc, "Saved design")
        } catch (_: Exception) {
            _errorMessage.value = "Could not open this saved design."
        }
    }

    fun dismissPreview() {
        _pendingPreview.value = null
    }

    fun savePendingDesign() {
        val preview = _pendingPreview.value ?: return
        viewModelScope.launch {
            repository.saveDesign(preview.document)
            _pendingPreview.value = null
            _statusMessage.value = "Saved \"${preview.document.name}\"."
        }
    }

    fun saveAndAddToHomeScreen() {
        val preview = _pendingPreview.value ?: return
        viewModelScope.launch {
            repository.saveDesign(preview.document)
            _pendingPreview.value = null
            val pinned = WidgetPinHelper.requestPinToHomeScreen(getApplication())
            if (pinned) {
                _statusMessage.value = "Confirm the popup to add \"${preview.document.name}\" to your home screen."
            } else {
                _showManualPinGuide.value = true
            }
        }
    }

    fun addSavedDesignToHomeScreen(entity: WidgetDesignEntity) {
        viewModelScope.launch {
            // Touch updatedAtMillis so it becomes the latest design for the next pinned widget
            dao.upsertDesign(entity.copy(updatedAtMillis = System.currentTimeMillis()))
            val pinned = WidgetPinHelper.requestPinToHomeScreen(getApplication())
            if (pinned) {
                _statusMessage.value = "Confirm the popup to add \"${entity.name}\" to your home screen."
            } else {
                _showManualPinGuide.value = true
            }
        }
    }

    fun deleteDesign(entity: WidgetDesignEntity) {
        viewModelScope.launch {
            dao.deleteDesign(entity.id)
            _statusMessage.value = "Deleted \"${entity.name}\"."
        }
    }

    fun prepareShareUri(designId: String, onReady: (Uri) -> Unit) {
        viewModelScope.launch {
            val uri = repository.createShareUri(designId)
            if (uri != null) {
                onReady(uri)
            } else {
                _errorMessage.value = "Could not export this widget file."
            }
        }
    }

    fun exportToSafUri(designId: String, targetUri: Uri) {
        viewModelScope.launch {
            val ok = repository.writeExportToUri(designId, targetUri)
            _statusMessage.value = if (ok) {
                "Exported .wvjson file."
            } else {
                "Could not save the exported file."
            }
        }
    }

    fun dismissError() {
        _errorMessage.value = null
    }

    fun dismissStatus() {
        _statusMessage.value = null
    }

    fun dismissManualPinGuide() {
        _showManualPinGuide.value = false
    }
}
