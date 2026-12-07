package co.adityarajput.notifilter.viewmodels

import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.adityarajput.notifilter.data.Cache
import co.adityarajput.notifilter.data.Repository
import co.adityarajput.notifilter.data.models.App
import co.adityarajput.notifilter.data.models.Notification
import co.adityarajput.notifilter.utils.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NotificationsViewModel(
    val repository: Repository,
    packageManager: PackageManager,
) : ViewModel() {
    data class State(val notifications: List<Notification>? = null, val query: String = "")

    private val query = MutableStateFlow("")
    private val packages = MutableStateFlow<List<App>>(emptyList())

    val allPackages: List<App> get() = packages.value

    val state: StateFlow<State> =
        combine(repository.history(), query, packages) { notifications, query, apps ->
            State(
                notifications.filter { it.matchesQuery(query, apps) },
                query,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), State())

    var dialogState by mutableStateOf<NotificationDialogState?>(null)

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                packages.value = Cache.getAllPackages(packageManager)
            }
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun delete(notification: Notification) {
        viewModelScope.launch {
            Logger.d("NotificationsViewModel", "Deleting $notification")
            repository.delete(notification)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            Logger.d("NotificationsViewModel", "Deleting all notifications")
            repository.deleteNotifications()
        }
    }
}

enum class NotificationDialogState { CLEAR_HISTORY }
