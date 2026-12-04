package sy.medpro.watani.ui.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import sy.medpro.watani.data.LibraryEnvelope
import sy.medpro.watani.data.LibraryItem
import sy.medpro.watani.data.WataniRepository

data class LibraryUiState(
    val isLoading: Boolean = false,
    val library: LibraryEnvelope? = null,
    val error: String? = null,
    val downloadingIds: Set<String> = emptySet(),
    // Book-download fix: live progress per item (0f..1f) so a slow
    // download shows a percentage instead of an endless spinner,
    // and the last failure message per item instead of silent return
    // to the download button.
    val downloadingProgress: Map<String, Float> = emptyMap(),
    val downloadErrors: Map<String, String> = emptyMap()
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = WataniRepository(application)

    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    init {
        loadLibrary()
    }

    fun loadLibrary() {
        viewModelScope.launch {
            // Cache-first (cache audit fix F3, 1.2.45): a stored
            // library.json is served IMMEDIATELY — the tab used to
            // sit behind a full-screen spinner while fetchLibrary
            // burned three network attempts with backoff before
            // ever reading the disk copy, although a complete index
            // was already on the device. The fetch below then runs
            // as the background refresh: its success replaces the
            // cached copy, its failure stays silent while one is
            // on screen (the error wall only appears with no cache).
            // 1.2.70 O7: the cache is read BEFORE any state update —
            // the old order set isLoading=true first and only then
            // read the disk, so a device WITH a cache still flashed
            // one full-screen loading frame (the audit's flicker).
            // Now the seed and the loading flag land in ONE update:
            // cache present ⇒ content, never loading; cache absent
            // ⇒ the only path that may show a loading state.
            val cached = repository.getLibraryEnvelope()
            _state.update {
                if (cached != null) {
                    it.copy(isLoading = false, error = null, library = cached)
                } else {
                    it.copy(isLoading = true, error = null)
                }
            }
            val result = repository.fetchLibrary()
            result.fold(
                onSuccess = { envelope ->
                    _state.update { it.copy(isLoading = false, library = envelope) }
                    // Phase-3 §4.4: schedule the one-time migration of
                    // legacy PLAIN HLS trees to the encrypted layout.
                    // It runs off the UI path (repository switches to
                    // IO) and never inside a downloaded-state check —
                    // isItemDownloaded is called from derivedStateOf in
                    // the UI and must stay a cheap read.
                    val allItems = envelope?.subjects.orEmpty()
                        .flatMap { (it.books.orEmpty()) + (it.videos.orEmpty()) }
                    if (allItems.isNotEmpty()) {
                        viewModelScope.launch {
                            repository.migratePlainHlsTrees(allItems)
                            _state.update { it }
                        }
                    }
                },
                onFailure = { error ->
                    // Silent while a cached index is on screen (F3):
                    // a failed background refresh never replaces
                    // working content with an error wall.
                    if (_state.value.library == null) {
                        _state.update { it.copy(isLoading = false, error = error.localizedMessage ?: "تعذر تحميل المكتبة") }
                    }
                }
            )
        }
    }

    fun downloadItem(item: LibraryItem) {
        val id = item.id ?: item.fileUrl ?: ""
        viewModelScope.launch {
            _state.update {
                it.copy(
                    downloadingIds = it.downloadingIds + id,
                    downloadingProgress = it.downloadingProgress + (id to 0f),
                    downloadErrors = it.downloadErrors - id
                )
            }
            val result = repository.downloadLibraryItem(item) { p ->
                _state.update { st -> st.copy(downloadingProgress = st.downloadingProgress + (id to p)) }
            }
            _state.update {
                it.copy(
                    downloadingIds = it.downloadingIds - id,
                    downloadingProgress = it.downloadingProgress - id,
                    downloadErrors = if (result.success) it.downloadErrors - id
                        else it.downloadErrors + (id to (result.errorMessage ?: "تعذر التحميل — أعد المحاولة."))
                )
            }
        }
    }

    fun deleteItem(item: LibraryItem) {
        viewModelScope.launch {
            repository.deleteLibraryItem(item)
            _state.update { it }
        }
    }

    fun isItemDownloaded(item: LibraryItem): Boolean {
        return repository.isLibraryItemDownloaded(item)
    }
    fun getLocalFile(item: LibraryItem): java.io.File {
        return repository.getLibraryFile(item)
    }

    /** Local SRT side-car for a downloaded video, or null when not downloaded. */
    fun getSubtitleFile(item: LibraryItem): java.io.File? {
        return repository.getLibrarySubtitleFileIfExists(item)
    }

    suspend fun openItem(item: LibraryItem): Result<java.io.File> {
        return repository.openLibraryItem(item)
    }

    fun closeItem(item: LibraryItem) {
        repository.closeLibraryItem(item)
    }
}
