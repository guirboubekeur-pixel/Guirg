package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.BoreholeAiExtractor
import com.example.ai.ImageUtils
import com.example.data.BoreholeRecord
import com.example.data.BoreholeRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class RecordFilter(val label: String) {
    ALL("الكل"),
    WITH_FLOW("بها تدفق"),
    WITH_AREA("بها مساحة"),
    WITH_COORDS("موثّقة بإحداثيات")
}

sealed interface RecordsUiState {
    data object Loading : RecordsUiState
    data class Success(val records: List<BoreholeRecord>) : RecordsUiState
    data class Error(val message: String) : RecordsUiState
}

data class DraftBoreholeItem(
    val localId: String,
    val record: BoreholeRecord
)

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Analyzing(val statusText: String) : ScanUiState
    data class Review(val drafts: List<DraftBoreholeItem>) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

class MainViewModel(
    private val userId: String,
    private val repository: BoreholeRepository,
    private val aiExtractor: BoreholeAiExtractor = BoreholeAiExtractor()
) : ViewModel() {

    val recordsState: StateFlow<RecordsUiState> = repository.observeBoreholes(userId)
        .map<List<BoreholeRecord>, RecordsUiState> { RecordsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(RecordsUiState.Error(rootError.message ?: "تعذّر تحميل سجل المناقب"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = RecordsUiState.Loading
        )

    private val _selectedImageUris = MutableStateFlow<List<Uri>>(emptyList())
    val selectedImageUris: StateFlow<List<Uri>> = _selectedImageUris.asStateFlow()

    private val _userHint = MutableStateFlow("")
    val userHint: StateFlow<String> = _userHint.asStateFlow()

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _activeFilter = MutableStateFlow(RecordFilter.ALL)
    val activeFilter: StateFlow<RecordFilter> = _activeFilter.asStateFlow()

    private val _selectedExportIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedExportIds: StateFlow<Set<String>> = _selectedExportIds.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var draftCounter = 0

    fun setUserHint(hint: String) {
        _userHint.value = hint
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setActiveFilter(filter: RecordFilter) {
        _activeFilter.value = filter
    }

    fun addImageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val combined = (_selectedImageUris.value + uris).distinct().take(6)
        _selectedImageUris.value = combined
        if (_scanState.value is ScanUiState.Error) {
            _scanState.value = ScanUiState.Idle
        }
    }

    fun removeImageUri(uri: Uri) {
        _selectedImageUris.value = _selectedImageUris.value.filterNot { it == uri }
    }

    fun clearSelectedImages() {
        _selectedImageUris.value = emptyList()
        if (_scanState.value !is ScanUiState.Review) {
            _scanState.value = ScanUiState.Idle
        }
    }

    fun analyzeSelectedImages(context: Context) {
        val uris = _selectedImageUris.value
        if (uris.isEmpty()) {
            _events.tryEmit("يرجى التقاط صورة أو اختيار صور أولاً.")
            return
        }
        viewModelScope.launch {
            _scanState.value = ScanUiState.Analyzing("جارٍ تجهيز الصور للتحليل…")
            val bitmaps = ImageUtils.loadScaledBitmaps(context.applicationContext, uris)
            if (bitmaps.isEmpty()) {
                _scanState.value = ScanUiState.Error("تعذّر قراءة الصور المحددة. يرجى اختيار صور صالحة.")
                return@launch
            }
            try {
                _scanState.value = ScanUiState.Analyzing("جارٍ استخلاص الأسماء والإحداثيات والتدفق والعمق…")
                val result = aiExtractor.extractBoreholes(
                    bitmaps = bitmaps,
                    userHint = _userHint.value,
                    onProgressText = { text ->
                        _scanState.value = ScanUiState.Analyzing(text)
                    }
                )
                result.fold(
                    onSuccess = { records ->
                        if (records.isEmpty()) {
                            _scanState.value = ScanUiState.Error(
                                "لم يتم العثور على بيانات مناقب واضحة في الصور. جرّب صورة أوضح أو إضاءة أفضل."
                            )
                        } else {
                            val drafts = records.map { rec ->
                                draftCounter += 1
                                DraftBoreholeItem(localId = "draft_$draftCounter", record = rec)
                            }
                            _scanState.value = ScanUiState.Review(drafts)
                            _events.tryEmit("تم استخلاص ${records.size} منقب بنجاح! راجع البيانات ثم احفظها.")
                        }
                    },
                    onFailure = { error ->
                        _scanState.value = ScanUiState.Error(
                            error.localizedMessage ?: "تعذّر تحليل الصور بالذكاء الاصطناعي."
                        )
                    }
                )
            } finally {
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun updateDraft(localId: String, updated: BoreholeRecord) {
        val current = _scanState.value as? ScanUiState.Review ?: return
        val newList = current.drafts.map { item ->
            if (item.localId == localId) item.copy(record = updated) else item
        }
        _scanState.value = ScanUiState.Review(newList)
    }

    fun removeDraft(localId: String) {
        val current = _scanState.value as? ScanUiState.Review ?: return
        val remaining = current.drafts.filterNot { it.localId == localId }
        _scanState.value = if (remaining.isEmpty()) ScanUiState.Idle else ScanUiState.Review(remaining)
    }

    fun discardDrafts() {
        _scanState.value = ScanUiState.Idle
    }

    fun saveSingleDraft(localId: String) {
        val current = _scanState.value as? ScanUiState.Review ?: return
        val target = current.drafts.firstOrNull { it.localId == localId } ?: return
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addBorehole(target.record.copy(sourceType = BoreholeRecord.SOURCE_AI_SCAN))
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    val remaining = current.drafts.filterNot { it.localId == localId }
                    _scanState.value = if (remaining.isEmpty()) {
                        _selectedImageUris.value = emptyList()
                        _userHint.value = ""
                        ScanUiState.Idle
                    } else {
                        ScanUiState.Review(remaining)
                    }
                    _events.tryEmit("تم حفظ المنقب في السجل بنجاح.")
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "تعذّر حفظ المنقب.")
                }
            )
        }
    }

    fun saveAllDrafts(onSaved: () -> Unit = {}) {
        val current = _scanState.value as? ScanUiState.Review ?: return
        if (current.drafts.isEmpty()) return
        viewModelScope.launch {
            _isSaving.value = true
            val toSave = current.drafts.map { it.record.copy(sourceType = BoreholeRecord.SOURCE_AI_SCAN) }
            val result = repository.addBoreholesBatch(toSave)
            _isSaving.value = false
            result.fold(
                onSuccess = { count ->
                    _scanState.value = ScanUiState.Idle
                    _selectedImageUris.value = emptyList()
                    _userHint.value = ""
                    _events.tryEmit("تم حفظ $count منقب في السجل بنجاح.")
                    onSaved()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "تعذّر حفظ المناقب.")
                }
            )
        }
    }

    fun addManualRecord(record: BoreholeRecord, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addBorehole(record.copy(sourceType = BoreholeRecord.SOURCE_MANUAL))
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit("تمت إضافة المنقب بنجاح.")
                    onComplete()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "تعذّر إضافة المنقب.")
                }
            )
        }
    }

    fun updateRecord(record: BoreholeRecord, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateBorehole(record)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _events.tryEmit("تم تحديث بيانات المنقب.")
                    onComplete()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "تعذّر تحديث البيانات.")
                }
            )
        }
    }

    fun deleteRecord(boreholeId: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteBorehole(boreholeId)
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _selectedExportIds.value = _selectedExportIds.value - boreholeId
                    _events.tryEmit("تم حذف السجل.")
                    onComplete()
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "تعذّر حذف السجل.")
                }
            )
        }
    }

    fun toggleExportSelection(boreholeId: String) {
        val current = _selectedExportIds.value
        _selectedExportIds.value = if (boreholeId in current) current - boreholeId else current + boreholeId
    }

    fun selectAllForExport(records: List<BoreholeRecord>) {
        _selectedExportIds.value = records.map { it.id }.toSet()
    }

    fun clearExportSelection() {
        _selectedExportIds.value = emptySet()
    }

    fun emitMessage(message: String) {
        _events.tryEmit(message)
    }
}
