package com.rich.chester_app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rich.chester_app.R
import com.rich.chester_app.data.CustomRoleDraft
import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchDraft
import com.rich.chester_app.data.CustomSearchRun
import com.rich.chester_app.data.JobSearchResponse
import com.rich.chester_app.data.RoleDefinition
import com.rich.chester_app.data.RoleDefinition.Companion.fallbackRoles
import com.rich.chester_app.data.SearchJob
import com.rich.chester_app.data.canonicalEmploymentTypes
import com.rich.chester_app.ui.components.ScreenContentPadding
import com.rich.chester_app.ui.components.ScreenErrorWithRetry
import com.rich.chester_app.ui.components.ScreenMessage
import com.rich.chester_app.ui.components.SwipeNavigationBox
import java.util.Locale

internal enum class SearchSection {
    SEARCH,
    SAVED,
}

@Composable
fun SearchJobsScreen(
    response: JobSearchResponse?,
    loading: Boolean,
    error: Boolean,
    hasSearched: Boolean,
    roles: List<RoleDefinition>,
    language: String,
    rolesLoadFailed: Boolean,
    searches: List<CustomSearch>,
    loadingSearches: Boolean,
    searchesError: Boolean,
    runningSearchId: String?,
    runsBySearch: Map<String, List<CustomSearchRun>>,
    loadingRunsId: String?,
    runsErrorId: String?,
    queuedJobIds: Set<String>,
    queueingJobId: String?,
    onCreateCustomRole: (CustomRoleDraft) -> Unit,
    onSearch: (String, String, String, String, String, Boolean) -> Unit,
    onSaveCustomSearch: (CustomSearchDraft) -> Unit,
    onRefreshSearches: () -> Unit,
    onDeleteCustomSearch: (String) -> Unit,
    onToggleCustomSearch: (CustomSearch, Boolean) -> Unit,
    onRunCustomSearch: (String) -> Unit,
    onLoadCustomSearchRuns: (String) -> Unit,
    onQueueJob: (SearchJob, String, String, String, String, String, Boolean) -> Unit,
    onQueueSavedSearchJob: (SearchJob, CustomSearch) -> Unit,
    onOpenJob: (String, String) -> Unit,
    selectedSectionName: String,
    onSectionChange: (String) -> Unit,
    onNavigateToPreviousTopLevel: () -> Unit,
    onNavigateToNextTopLevel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedSection = SearchSection.entries
        .firstOrNull { it.name == selectedSectionName }
        ?: SearchSection.SEARCH

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedSection.ordinal) {
            Tab(
                selected = selectedSection == SearchSection.SEARCH,
                onClick = { onSectionChange(SearchSection.SEARCH.name) },
                icon = { Icon(Icons.Filled.Search, contentDescription = null) },
                text = { Text(stringResource(R.string.search_tab_search)) },
            )
            Tab(
                selected = selectedSection == SearchSection.SAVED,
                onClick = { onSectionChange(SearchSection.SAVED.name) },
                icon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                text = {
                    Text(
                        if (searches.isEmpty()) {
                            stringResource(R.string.search_tab_saved)
                        } else {
                            stringResource(R.string.search_tab_saved_count, searches.size)
                        },
                    )
                },
            )
        }
        SwipeNavigationBox(
            onSwipeLeft = {
                when (selectedSection) {
                    SearchSection.SEARCH -> onSectionChange(SearchSection.SAVED.name)
                    SearchSection.SAVED -> onNavigateToNextTopLevel()
                }
            },
            onSwipeRight = {
                when (selectedSection) {
                    SearchSection.SEARCH -> onNavigateToPreviousTopLevel()
                    SearchSection.SAVED -> onSectionChange(SearchSection.SEARCH.name)
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            AnimatedContent(
                targetState = selectedSection,
                transitionSpec = {
                    if (targetState.ordinal > initialState.ordinal) {
                        slideInHorizontally { it } togetherWith
                            slideOutHorizontally { -it }
                    } else {
                        slideInHorizontally { -it } togetherWith
                            slideOutHorizontally { it }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "search_sections",
            ) { section ->
                when (section) {
                    SearchSection.SEARCH -> SearchJobsContent(
                        response = response,
                        loading = loading,
                        error = error,
                        hasSearched = hasSearched,
                        roles = roles,
                        language = language,
                        rolesLoadFailed = rolesLoadFailed,
                        onCreateCustomRole = onCreateCustomRole,
                        onSearch = onSearch,
                        onSaveCustomSearch = onSaveCustomSearch,
                        queuedJobIds = queuedJobIds,
                        queueingJobId = queueingJobId,
                        onQueueJob = onQueueJob,
                        onOpenJob = onOpenJob,
                        onSavedSearchCreated = {
                            onSectionChange(SearchSection.SAVED.name)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    SearchSection.SAVED -> CustomSearchesScreen(
                        searches = searches,
                        loading = loadingSearches,
                        error = searchesError,
                        roles = roles,
                        language = language,
                        runningSearchId = runningSearchId,
                        runsBySearch = runsBySearch,
                        loadingRunsId = loadingRunsId,
                        runsErrorId = runsErrorId,
                        queuedJobIds = queuedJobIds,
                        queueingJobId = queueingJobId,
                        onRefresh = onRefreshSearches,
                        onSave = onSaveCustomSearch,
                        onDelete = onDeleteCustomSearch,
                        onToggle = onToggleCustomSearch,
                        onRun = onRunCustomSearch,
                        onLoadRuns = onLoadCustomSearchRuns,
                        onOpenJob = onOpenJob,
                        onQueueJob = onQueueSavedSearchJob,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchJobsContent(
    response: JobSearchResponse?,
    loading: Boolean,
    error: Boolean,
    hasSearched: Boolean,
    roles: List<RoleDefinition>,
    language: String,
    rolesLoadFailed: Boolean,
    onCreateCustomRole: (CustomRoleDraft) -> Unit,
    onSearch: (String, String, String, String, String, Boolean) -> Unit,
    onSaveCustomSearch: (CustomSearchDraft) -> Unit,
    queuedJobIds: Set<String>,
    queueingJobId: String?,
    onQueueJob: (SearchJob, String, String, String, String, String, Boolean) -> Unit,
    onOpenJob: (String, String) -> Unit,
    onSavedSearchCreated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sortedRoles = remember(roles, language) {
        (roles.ifEmpty { fallbackRoles() }).sortedBy { it.label(language).lowercase(Locale.ROOT) }
    }
    var role by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var workplace by rememberSaveable { mutableStateOf("all") }
    var location by rememberSaveable { mutableStateOf("") }
    var employmentType by rememberSaveable { mutableStateOf("") }
    var selectedProvider by rememberSaveable { mutableStateOf("all") }
    var sortBy by rememberSaveable { mutableStateOf("newest") }
    var excludeEnglish by rememberSaveable { mutableStateOf(false) }
    var roleMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var providersExpanded by rememberSaveable { mutableStateOf(false) }
    var showCustomRoleDialog by rememberSaveable { mutableStateOf(false) }
    var showSaveCustomSearchDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(sortedRoles) {
        if (role.isNotBlank() && sortedRoles.none { it.id == role }) {
            role = ""
        }
    }
    val currentRole = sortedRoles.firstOrNull { it.id == role }
    val locationOptions = response?.availableLocations.orEmpty()
    val employmentOptions = canonicalEmploymentTypes(
        response?.availableEmploymentTypes.orEmpty(),
    )
    val knownProviders = (
        listOf(
            "all",
            "remotive",
            "arbeitnow",
            "remoteok",
            "himalayas",
            "jobicy",
            "getonbrd",
            "adzuna",
        ) + response?.providerStatus?.map { it.provider }.orEmpty()
        ).distinct()
    val selectedProviderLabel = if (selectedProvider == "all") {
        stringResource(R.string.search_provider_all_sources)
    } else {
        searchProviderDisplayName(selectedProvider)
    }
    val allEmploymentLabel = stringResource(R.string.search_filter_all)
    val selectedEmploymentLabel = if (employmentType.isBlank()) {
        allEmploymentLabel
    } else {
        employmentTypeLabel(employmentType)
    }

    val runSearch = {
        onSearch(
            currentRole?.id.orEmpty(),
            query.trim(),
            workplace,
            countryLocationQuery(location),
            employmentType,
            excludeEnglish,
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = ScreenContentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            val providerDropdownOptions = knownProviders.map { provKey ->
                val label = if (provKey == "all") {
                    stringResource(R.string.search_provider_all_sources)
                } else {
                    searchProviderDisplayName(provKey)
                }
                provKey to label
            }
            val sortOptions = listOf(
                "newest" to stringResource(R.string.search_sort_newest),
                "oldest" to stringResource(R.string.search_sort_oldest),
                "default" to stringResource(R.string.search_sort_default),
            )
            val selectedSortLabel = sortOptions.firstOrNull { it.first == sortBy }?.second
                ?: stringResource(R.string.search_sort_newest)

            SearchFormContent(
                query = query,
                onQueryChange = { query = it.take(MAX_QUERY_LENGTH) },
                currentRole = currentRole,
                availableRoles = sortedRoles,
                language = language,
                roleMenuExpanded = roleMenuExpanded,
                onRoleMenuExpandedChange = { roleMenuExpanded = it },
                onRoleSelected = {
                    role = it
                    roleMenuExpanded = false
                    employmentType = ""
                },
                onShowCustomRoleDialog = {
                    roleMenuExpanded = false
                    showCustomRoleDialog = true
                },
                rolesLoadFailed = rolesLoadFailed,
                workplace = workplace,
                onWorkplaceChange = { workplace = it },
                location = location,
                onLocationChange = { location = it.take(MAX_LOCATION_LENGTH) },
                locationOptions = locationOptions,
                onEmploymentTypeChange = { employmentType = it },
                employmentOptions = employmentOptions,
                selectedEmploymentLabel = selectedEmploymentLabel,
                selectedProviderLabel = selectedProviderLabel,
                providerDropdownOptions = providerDropdownOptions,
                onProviderSelected = { selectedProvider = it },
                excludeEnglish = excludeEnglish,
                onExcludeEnglishChange = { excludeEnglish = it },
                selectedSortLabel = selectedSortLabel,
                sortOptions = sortOptions,
                onSortSelected = { sortBy = it },
                loading = loading,
                onRunSearch = runSearch,
                onSaveCustomSearch = { showSaveCustomSearchDialog = true },
            )
        }

        if (error) {
            item {
                ScreenErrorWithRetry(
                    message = stringResource(R.string.search_error),
                    retryText = stringResource(R.string.search_retry),
                    loading = loading,
                    onRetry = runSearch,
                )
            }
        }

        if (response != null) {
            val baseResults = if (excludeEnglish) {
                response.results.filterNot(::requiresEnglishOrIsEnglish)
            } else {
                response.results
            }
            val filteredResults = if (selectedProvider == "all") {
                baseResults
            } else {
                baseResults.filter { job ->
                    job.source.equals(selectedProvider, ignoreCase = true) ||
                        job.sources.any {
                            it.name.equals(selectedProvider, ignoreCase = true)
                        }
                }
            }
            val sortedResults = when (sortBy) {
                "oldest" -> filteredResults.sortedBy { it.publishedAt.ifBlank { "9999" } }
                "default" -> filteredResults
                else -> filteredResults.sortedByDescending { it.publishedAt.ifBlank { "" } }
            }

            item {
                SearchProviderSummaryCard(
                    result = response,
                    resultCount = sortedResults.size,
                    providersExpanded = providersExpanded,
                    onToggleExpanded = { providersExpanded = !providersExpanded },
                )
            }
            if (sortedResults.isEmpty()) {
                item {
                    ScreenMessage(stringResource(R.string.search_empty))
                }
            } else {
                items(sortedResults, key = SearchJob::id) { job ->
                    SearchJobCard(
                        job = job,
                        queued = job.id in queuedJobIds,
                        queueing = queueingJobId == job.id,
                        onOpenListing = {
                            onOpenJob(job.url, job.title)
                        },
                        onOpenApplication = {
                            onOpenJob(job.applicationUrl, job.title)
                        },
                        onQueueJob = {
                            onQueueJob(
                                job,
                                job.role.ifBlank { currentRole?.id.orEmpty() },
                                query.trim(),
                                workplace,
                                countryLocationQuery(location),
                                employmentType,
                                excludeEnglish,
                            )
                        },
                    )
                }
            }
        } else if (!loading && !error && !hasSearched) {
            item {
                ScreenMessage(stringResource(R.string.search_not_started))
            }
        }
    }

    if (showCustomRoleDialog) {
        CustomRoleDialog(
            onDismiss = { showCustomRoleDialog = false },
            onCreate = { draft ->
                showCustomRoleDialog = false
                onCreateCustomRole(draft)
            },
        )
    }

    if (showSaveCustomSearchDialog) {
        val initialDraftSearch = CustomSearch(
            id = "",
            name = listOfNotNull(
                currentRole?.label(language),
                query.trim().takeIf(String::isNotBlank),
            ).joinToString(" - "),
            role = currentRole?.id.orEmpty(),
            query = query.trim(),
            workplace = workplace,
            location = countryLocationQuery(location),
            employmentType = employmentType,
            excludeEnglish = excludeEnglish,
            maxResults = 40,
            intervalHours = 6,
            enabled = true,
        )
        CustomSearchFormDialog(
            initial = initialDraftSearch,
            roles = sortedRoles,
            language = language,
            onDismiss = { showSaveCustomSearchDialog = false },
            onSave = { draft ->
                showSaveCustomSearchDialog = false
                onSaveCustomSearch(draft)
                onSavedSearchCreated()
            },
        )
    }
}


private const val MAX_QUERY_LENGTH = 120
private const val MAX_LOCATION_LENGTH = 120
