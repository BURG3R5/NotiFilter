package co.adityarajput.notifilter.views.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import co.adityarajput.notifilter.R
import co.adityarajput.notifilter.data.models.Action
import co.adityarajput.notifilter.data.models.Any
import co.adityarajput.notifilter.data.models.App
import co.adityarajput.notifilter.data.models.Filter
import co.adityarajput.notifilter.data.models.FilterSort
import co.adityarajput.notifilter.data.models.applySort
import co.adityarajput.notifilter.data.models.groupByApp
import co.adityarajput.notifilter.services.NotificationListener
import co.adityarajput.notifilter.services.Preferences
import co.adityarajput.notifilter.utils.getFirst
import co.adityarajput.notifilter.utils.getToggleString
import co.adityarajput.notifilter.utils.isGranted
import co.adityarajput.notifilter.utils.permissionsRequired
import co.adityarajput.notifilter.viewmodels.FilterDialogState
import co.adityarajput.notifilter.viewmodels.FiltersViewModel
import co.adityarajput.notifilter.viewmodels.Provider
import co.adityarajput.notifilter.views.components.AppBar
import co.adityarajput.notifilter.views.components.ManageFilterDialog
import co.adityarajput.notifilter.views.components.MissingPermissionsDialog
import co.adityarajput.notifilter.views.components.Tile
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

@Composable
fun FiltersScreen(
    goToUpsertFilterScreen: (String) -> Unit,
    goToNotificationsScreen: () -> Unit,
    goToSettingsScreen: () -> Unit,
    viewModel: FiltersViewModel = viewModel(factory = Provider.Factory),
) {
    val context = LocalContext.current
    val state = viewModel.state.collectAsState()
    var hasPermissions by remember(state.value.filters) {
        mutableStateOf(context.isGranted(permissionsRequired(state.value.filters ?: listOf())))
    }
    var showMissingPermissionsDialog by remember {
        mutableStateOf(Preferences.showMissingPermissionsDialog)
    }
    var isAdjustingPriorities by remember { mutableStateOf(false) }
    var isListenerServiceInitialized by remember {
        mutableStateOf(NotificationListener.isServiceInitialized)
    }

    val visibleFilters = remember(state.value.filters, viewModel.query, viewModel.sort) {
        state.value.filters.orEmpty()
            .filter { it.matchesQuery(viewModel.query) }
            .applySort(viewModel.sort)
    }

    val listState = rememberLazyListState()

    // Changing the order or the search term should show the top of the new list.
    LaunchedEffect(viewModel.sort, viewModel.query) {
        if (visibleFilters.isNotEmpty()) listState.scrollToItem(0)
    }

    LaunchedEffect(Unit) {
        while (!isListenerServiceInitialized) {
            isListenerServiceInitialized = NotificationListener.isServiceInitialized
            delay(1.seconds)
        }
    }

    Scaffold(
        topBar = {
            AppBar(stringResource(R.string.app_name), false) {
                SortMenu(viewModel.sort) {
                    viewModel.updateSort(it)
                    isAdjustingPriorities = false
                }
                IconButton(goToSettingsScreen) {
                    Icon(
                        painterResource(R.drawable.settings),
                        stringResource(R.string.settings),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(goToNotificationsScreen) {
                    Icon(
                        painterResource(R.drawable.history),
                        stringResource(R.string.history),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                { goToUpsertFilterScreen("null") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) { Icon(painterResource(R.drawable.add), stringResource(R.string.add_filter)) }
        },
    ) { paddingValues ->
        if (state.value.filters == null) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        } else if (!isListenerServiceInitialized) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text(
                    AnnotatedString.fromHtml(
                        stringResource(R.string.listener_uninitialized),
                        TextLinkStyles(
                            SpanStyle(
                                MaterialTheme.colorScheme.primary,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                    ),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else if (state.value.filters!!.isEmpty()) {
            Box(
                Modifier.fillMaxSize(),
                Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.no_filters),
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
                    viewModel.query,
                    {
                        viewModel.updateQuery(it)
                        isAdjustingPriorities = false
                    },
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = dimensionResource(R.dimen.padding_small))
                        .padding(top = dimensionResource(R.dimen.padding_small)),
                    placeholder = { Text(stringResource(R.string.search_filters)) },
                    leadingIcon = { Icon(painterResource(R.drawable.search), null) },
                    trailingIcon = {
                        if (viewModel.query.isNotEmpty())
                            IconButton({
                                viewModel.updateQuery("")
                                isAdjustingPriorities = false
                            }) {
                                Icon(
                                    painterResource(R.drawable.close),
                                    stringResource(R.string.clear_search),
                                )
                            }
                    },
                    singleLine = true,
                )
                if (visibleFilters.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxSize(), Alignment.Center) {
                        Text(
                            stringResource(R.string.no_filter_search_results),
                            Modifier.padding(dimensionResource(R.dimen.padding_medium)),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                } else {
                    FilterList(
                        visibleFilters,
                        viewModel.sort,
                        viewModel,
                        goToUpsertFilterScreen,
                        isAdjustingPriorities,
                        { isAdjustingPriorities = false },
                        { isAdjustingPriorities = true },
                        listState,
                        Modifier
                            .padding(dimensionResource(R.dimen.padding_small))
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
            }
        }
        if (viewModel.selectedFilter != null && viewModel.dialogState != null)
            ManageFilterDialog(viewModel)
        if (!hasPermissions.all { it.value } && showMissingPermissionsDialog) {
            MissingPermissionsDialog(
                hasPermissions.filter { !it.value }.keys,
                { showMissingPermissionsDialog = false },
                {
                    Preferences.showMissingPermissionsDialog = false
                    showMissingPermissionsDialog = false
                },
            )
        }
    }
}

@Composable
private fun SortMenu(current: FilterSort, onSelect: (FilterSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton({ expanded = true }) {
            Icon(
                painterResource(R.drawable.sort),
                stringResource(R.string.sort_filters),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        DropdownMenu(expanded, { expanded = false }) {
            FilterSort.entries.forEach { option ->
                DropdownMenuItem(
                    { Text(option.label()) },
                    {
                        expanded = false
                        onSelect(option)
                    },
                    trailingIcon = {
                        if (option == current)
                            Icon(painterResource(R.drawable.check), null)
                    },
                )
            }
        }
    }
}

@Composable
private fun FilterSort.label() = stringResource(
    when (this) {
        FilterSort.PRIORITY -> R.string.sort_priority
        FilterSort.APP -> R.string.sort_app
        FilterSort.NEWEST -> R.string.sort_newest
        FilterSort.OLDEST -> R.string.sort_oldest
        FilterSort.ACTION -> R.string.sort_action
    },
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilterList(
    filters: List<Filter>,
    sort: FilterSort,
    viewModel: FiltersViewModel,
    goToUpsertFilterScreen: (String) -> Unit,
    isAdjustingPriorities: Boolean,
    stopAdjustingPriorities: () -> Unit,
    startAdjustingPriorities: () -> Unit,
    state: LazyListState,
    modifier: Modifier = Modifier,
) {
    LazyColumn(state = state, modifier = modifier) {
        if (sort == FilterSort.APP) {
            filters.groupByApp().forEach { group ->
                stickyHeader(key = "app_${group.app.packageName}") {
                    AppGroupHeader(group.app, group.filters.size)
                }
                items(group.filters, key = { it.id }) { filter ->
                    FilterItem(
                        filter,
                        viewModel,
                        goToUpsertFilterScreen,
                        isAdjustingPriorities,
                        stopAdjustingPriorities,
                        startAdjustingPriorities,
                        grouped = true,
                    )
                }
            }
        } else {
            items(filters, key = { it.id }) { filter ->
                FilterItem(
                    filter,
                    viewModel,
                    goToUpsertFilterScreen,
                    isAdjustingPriorities,
                    stopAdjustingPriorities,
                    startAdjustingPriorities,
                    grouped = false,
                )
            }
        }
        item { Box(Modifier.height(100.dp)) {} }
    }
}

@Composable
private fun AppGroupHeader(app: App, count: Int) {
    Surface(
        Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(R.dimen.padding_medium),
                    vertical = dimensionResource(R.dimen.padding_small),
                ),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            Text(
                if (app == Any) stringResource(R.string.any_app) else app.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                pluralStringResource(R.plurals.filter, count, count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FilterItem(
    filter: Filter,
    viewModel: FiltersViewModel,
    goToUpsertFilterScreen: (String) -> Unit,
    isAdjustingPriorities: Boolean,
    stopAdjustingPriorities: () -> Unit,
    startAdjustingPriorities: () -> Unit,
    grouped: Boolean,
) {
    var dropdownExpanded by remember { mutableStateOf(false) }
    var dropdownOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        Modifier.pointerInput(Unit) {
            detectTapGestures(
                onLongPress = { position ->
                    dropdownOffset = position
                    viewModel.selectedFilter = filter
                    dropdownExpanded = true
                },
            )
        },
    ) {
        Tile(
            filter.title,
            filter.action.verb(),
            if (grouped) stringResource(filter.regexTarget.description ?: R.string.expression)
            else if (filter.app == Any) stringResource(R.string.any_app)
            else filter.app.name.getFirst(30),
            if (!filter.enabled) stringResource(R.string.filter_disabled)
            else if (!filter.historyEnabled) stringResource(R.string.history_disabled)
            else pluralStringResource(R.plurals.hit, filter.hits, filter.hits),
            filter.schedule.description,
            buttons = {
                IconButton({ viewModel.updatePriority(filter, true) }) {
                    Icon(
                        painterResource(R.drawable.up),
                        stringResource(R.string.move_up),
                    )
                }
                IconButton({ viewModel.updatePriority(filter, false) }) {
                    Icon(
                        painterResource(R.drawable.down),
                        stringResource(R.string.move_down),
                    )
                }
                IconButton(stopAdjustingPriorities) {
                    Icon(
                        painterResource(R.drawable.check),
                        stringResource(R.string.save),
                    )
                }
            },
            expanded = isAdjustingPriorities,
            dividerBetweenTitleAndContent = true,
        )
        Box(
            Modifier
                .offset {
                    IntOffset(
                        dropdownOffset.x.roundToInt(),
                        dropdownOffset.y.roundToInt(),
                    )
                }
                .size(1.dp),
        ) {
            DropdownMenu(
                dropdownExpanded,
                {
                    viewModel.selectedFilter = null
                    dropdownExpanded = false
                },
            ) {
                DropdownMenuItem(
                    { Text(stringResource(R.string.edit_filter)) },
                    {
                        dropdownExpanded = false
                        goToUpsertFilterScreen(Json.encodeToString(filter))
                    },
                    leadingIcon = {
                        Icon(
                            painterResource(R.drawable.edit),
                            stringResource(R.string.edit_filter),
                        )
                    },
                )
                DropdownMenuItem(
                    { Text(stringResource(R.string.execute_filter_manually)) },
                    {
                        dropdownExpanded = false
                        NotificationListener.instance.executeFilterOnActiveNotifications(
                            filter,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painterResource(R.drawable.play_circle),
                            stringResource(R.string.execute_filter_manually),
                        )
                    },
                )
                DropdownMenuItem(
                    {
                        Text(
                            stringResource(
                                R.string.toggle_filter,
                                filter.enabled.getToggleString(),
                            ),
                        )
                    },
                    {
                        dropdownExpanded = false
                        viewModel.dialogState = FilterDialogState.TOGGLE_FILTER
                    },
                    leadingIcon = {
                        Icon(
                            if (filter.enabled) painterResource(R.drawable.archive)
                            else painterResource(R.drawable.unarchive),
                            stringResource(
                                R.string.toggle_filter,
                                filter.enabled.getToggleString(),
                            ),
                        )
                    },
                )
                DropdownMenuItem(
                    {
                        Text(
                            stringResource(
                                R.string.toggle_history,
                                filter.historyEnabled.getToggleString(),
                            ),
                        )
                    },
                    {
                        dropdownExpanded = false
                        viewModel.dialogState = FilterDialogState.TOGGLE_HISTORY
                    },
                    leadingIcon = {
                        Icon(
                            painterResource(R.drawable.manage_history),
                            stringResource(
                                R.string.toggle_history,
                                filter.historyEnabled.getToggleString(),
                            ),
                        )
                    },
                )
                DropdownMenuItem(
                    { Text(stringResource(R.string.rearrange_filters)) },
                    {
                        dropdownExpanded = false
                        viewModel.updateSort(FilterSort.PRIORITY)
                        viewModel.normalizePriorities()
                        startAdjustingPriorities()
                    },
                    leadingIcon = {
                        Icon(
                            painterResource(R.drawable.format_line_spacing),
                            stringResource(R.string.rearrange_filters),
                        )
                    },
                )
                if (filter.action is Action.REPLACE)
                    DropdownMenuItem(
                        { Text(stringResource(R.string.configure_notifications)) },
                        {
                            dropdownExpanded = false
                            NotificationListener.createReplaceNotificationChannel(
                                filter.id,
                                true,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painterResource(R.drawable.notification_settings),
                                stringResource(R.string.configure_notifications),
                            )
                        },
                    )
                DropdownMenuItem(
                    { Text(stringResource(R.string.delete_filter)) },
                    {
                        dropdownExpanded = false
                        viewModel.dialogState = FilterDialogState.DELETE
                    },
                    colors = MenuDefaults.itemColors(
                        textColor = MaterialTheme.colorScheme.tertiary,
                        leadingIconColor = MaterialTheme.colorScheme.tertiary,
                    ),
                    leadingIcon = {
                        Icon(
                            painterResource(R.drawable.delete),
                            stringResource(R.string.delete_filter),
                        )
                    },
                )
            }
        }
    }
}
