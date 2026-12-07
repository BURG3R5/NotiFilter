package co.adityarajput.notifilter.views.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.viewmodel.compose.viewModel
import co.adityarajput.notifilter.R
import co.adityarajput.notifilter.data.Cache
import co.adityarajput.notifilter.utils.Logger
import co.adityarajput.notifilter.utils.getFirst
import co.adityarajput.notifilter.utils.toReadableDateTime
import co.adityarajput.notifilter.viewmodels.NotificationDialogState
import co.adityarajput.notifilter.viewmodels.NotificationsViewModel
import co.adityarajput.notifilter.viewmodels.Provider
import co.adityarajput.notifilter.views.components.AppBar
import co.adityarajput.notifilter.views.components.ManageHistoryDialog
import co.adityarajput.notifilter.views.components.Tile

@Composable
fun NotificationsScreen(
    goBack: () -> Unit,
    viewModel: NotificationsViewModel = viewModel(factory = Provider.Factory),
) {
    val context = LocalContext.current
    val state = viewModel.state.collectAsState()

    Scaffold(
        topBar = {
            AppBar(stringResource(R.string.history), true, goBack) {
                IconButton({ viewModel.dialogState = NotificationDialogState.CLEAR_HISTORY }) {
                    Icon(
                        painterResource(R.drawable.clear_all),
                        stringResource(R.string.clear_history),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
    ) { paddingValues ->
        val notifications = state.value.notifications

        if (notifications == null || viewModel.allPackages.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        } else if (notifications.isEmpty() && state.value.query.isBlank()) {
            Box(
                Modifier
                    .padding(paddingValues)
                    .fillMaxSize(),
                Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.no_notifications),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            Column(
                Modifier
                    .padding(paddingValues)
                    .fillMaxSize(),
            ) {
                OutlinedTextField(
                    state.value.query,
                    viewModel::setQuery,
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimensionResource(R.dimen.padding_small))
                        .padding(top = dimensionResource(R.dimen.padding_small)),
                    placeholder = { Text(stringResource(R.string.search_history)) },
                    leadingIcon = { Icon(painterResource(R.drawable.search), null) },
                    trailingIcon = {
                        if (state.value.query.isNotEmpty())
                            IconButton({ viewModel.setQuery("") }) {
                                Icon(
                                    painterResource(R.drawable.close),
                                    stringResource(R.string.clear_search),
                                )
                            }
                    },
                    singleLine = true,
                )
                if (notifications.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxSize(), Alignment.Center) {
                        Text(
                            stringResource(R.string.no_search_results),
                            Modifier.padding(dimensionResource(R.dimen.padding_medium)),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                } else {
                    LazyColumn(
                        Modifier
                            .padding(dimensionResource(R.dimen.padding_small))
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        items(notifications, { it.id }) {
                            val intents = Cache.intents[it.data.hashCode()]

                            Tile(
                                it.title,
                                it.content,
                                it.appNameFrom(viewModel.allPackages).getFirst(30),
                                it.timestamp.toReadableDateTime(),
                                null,
                                {
                                    try {
                                        if (intents?.main != null) intents.launchMain() else {
                                            context.startActivity(
                                                context.packageManager.getLaunchIntentForPackage(
                                                    it.origin,
                                                ),
                                            )
                                        }
                                    } catch (e: Exception) {
                                        Logger.e("NotificationsScreen", "Error clicking $it", e)
                                    }
                                },
                                { viewModel.delete(it) },
                                {
                                    intents?.actions?.forEach { (title, intent) ->
                                        Text(
                                            title,
                                            Modifier
                                                .padding(horizontal = dimensionResource(R.dimen.padding_small))
                                                .padding(top = dimensionResource(R.dimen.padding_small))
                                                .weight(1f)
                                                .clickable { intent?.send() },
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                color = MaterialTheme.colorScheme.primary,
                                                textAlign = TextAlign.Center,
                                            ),
                                        )
                                    }
                                },
                                true,
                            )
                        }
                    }
                }
            }
        }
        if (viewModel.dialogState != null)
            ManageHistoryDialog(viewModel)
    }
}
