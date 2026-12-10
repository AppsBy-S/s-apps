package io.github.appsbys.pdf.ui

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.appsbys.pdf.R
import io.github.appsbys.pdf.data.PageCache
import io.github.appsbys.pdf.data.PasswordRequiredException
import io.github.appsbys.pdf.data.PdfDocument
import io.github.appsbys.pdf.data.RecentFile
import io.github.appsbys.pdf.data.RecentFiles
import io.github.appsbys.pdf.data.displayName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.FileNotFoundException

sealed interface ViewerState {
    data object Closed : ViewerState
    data class Loading(val uri: Uri) : ViewerState
    data class NeedsPassword(val uri: Uri, val name: String, val wrong: Boolean) : ViewerState
    data class Ready(
        val uri: Uri,
        val name: String,
        val document: PdfDocument,
        val cache: PageCache,
        val initialPage: Int,
    ) : ViewerState
    data class Failed(val uri: Uri, @StringRes val message: Int) : ViewerState
}

class PdfViewModel(app: Application) : AndroidViewModel(app) {
    private val recentFiles = RecentFiles(app)

    var recents by mutableStateOf(recentFiles.load())
        private set

    var viewer by mutableStateOf<ViewerState>(ViewerState.Closed)
        private set

    private var openJob: Job? = null

    fun refreshRecents() {
        recents = recentFiles.load()
    }

    fun open(uri: Uri, password: String? = null) {
        val context = getApplication<Application>()
        // Keeps access for the recent list when the source allows it (always true for the file picker).
        recentFiles.keepPermission(uri)
        openJob?.cancel()
        closeDocument()
        viewer = ViewerState.Loading(uri)
        openJob = viewModelScope.launch {
            val name = displayName(context, uri)
            viewer = try {
                val document = PdfDocument.open(context, uri, password)
                val lastPage = recentFiles.find(uri)?.lastPage?.coerceIn(0, (document.pageCount - 1).coerceAtLeast(0)) ?: 0
                recentFiles.put(RecentFile(uri, name, document.pageCount, lastPage, System.currentTimeMillis()))
                refreshRecents()
                ViewerState.Ready(uri, name, document, PageCache(), lastPage)
            } catch (e: PasswordRequiredException) {
                if (PdfDocument.supportsPasswords) {
                    ViewerState.NeedsPassword(uri, name, wrong = password != null)
                } else {
                    ViewerState.Failed(uri, R.string.error_password_unsupported)
                }
            } catch (e: FileNotFoundException) {
                forget(uri)
                ViewerState.Failed(uri, R.string.error_not_found)
            } catch (e: SecurityException) {
                forget(uri)
                ViewerState.Failed(uri, R.string.error_not_found)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                ViewerState.Failed(uri, R.string.error_invalid)
            }
        }
    }

    fun submitPassword(password: String) {
        val state = viewer as? ViewerState.NeedsPassword ?: return
        open(state.uri, password = password)
    }

    fun onPageChanged(page: Int) {
        val state = viewer as? ViewerState.Ready ?: return
        recentFiles.updatePage(state.uri, page)
    }

    fun close() {
        openJob?.cancel()
        closeDocument()
        viewer = ViewerState.Closed
        refreshRecents()
    }

    fun forget(uri: Uri) {
        recentFiles.remove(uri)
        refreshRecents()
    }

    fun clearRecents() {
        recentFiles.clear()
        refreshRecents()
    }

    private fun closeDocument() {
        val state = viewer as? ViewerState.Ready ?: return
        state.cache.clear()
        // Not viewModelScope: the document must be closed even when the ViewModel is cleared.
        closeScope.launch { state.document.close() }
    }

    override fun onCleared() {
        closeDocument()
    }

    private companion object {
        val closeScope = CoroutineScope(Dispatchers.IO)
    }
}
