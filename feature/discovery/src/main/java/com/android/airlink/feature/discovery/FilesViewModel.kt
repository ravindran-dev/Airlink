package com.android.airlink.feature.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FilesState(
    /** Folders that haven't been read yet are missing. */
    val folders: Map<Folder, List<DeviceFile>> = emptyMap(),
    val open: Folder? = null,
    val selected: Set<String> = emptySet(),
    /** Null while not searching. */
    val search: String? = null
) {
    val isBrowsing: Boolean get() = open != null || search != null

    val visibleFiles: List<DeviceFile> = when {
        search != null -> (open?.let { folders[it].orEmpty() } ?: folders.values.flatten().distinctBy { it.uri })
            .filter { it.name.contains(search.trim(), ignoreCase = true) }
            .sortedByDescending { it.modifiedMs }
        else -> open?.let { folders[it] }.orEmpty()
    }

    val selectedFiles: List<DeviceFile> get() = folders.values.flatten().distinctBy { it.uri }.filter { it.uri in selected }
}

@HiltViewModel
class FilesViewModel @Inject constructor(private val deviceFiles: DeviceFiles) : ViewModel() {

    private val _state = MutableStateFlow(FilesState())
    val state: StateFlow<FilesState> = _state.asStateFlow()

    private var loading: Job? = null

    /** Reads the folders again, because files and permissions can change while the app is away. */
    fun refresh() {
        loading?.cancel()
        loading = viewModelScope.launch {
            Folder.entries.forEach { folder ->
                val files = deviceFiles.list(folder)
                _state.update { it.copy(folders = it.folders + (folder to files)) }
            }
            _state.update { state ->
                val existing = state.folders.values.flatten().mapTo(mutableSetOf()) { it.uri }
                state.copy(selected = state.selected.filterTo(mutableSetOf()) { it in existing })
            }
        }
    }

    fun open(folder: Folder) = _state.update { it.copy(open = folder, search = null) }

    fun search(text: String?) = _state.update { it.copy(search = text) }

    fun toggle(uri: String) = _state.update {
        it.copy(selected = if (uri in it.selected) it.selected - uri else it.selected + uri)
    }

    fun clearSelection() = _state.update { it.copy(selected = emptySet()) }

    fun close() = _state.update { it.copy(open = null, search = null, selected = emptySet()) }
}
