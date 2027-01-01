package com.rich.chester_app.backend

import com.rich.chester_app.data.CustomSearch
import com.rich.chester_app.data.CustomSearchRun

fun LocalBackendEngine.listCustomSearches(): List<CustomSearch> =
    components().customSearchService.listSearches()

fun LocalBackendEngine.createCustomSearch(search: CustomSearch): CustomSearch {
    val record = components().customSearchService.create(search)
    components().scheduler.refreshCustomSearch(record)
    return record
}

fun LocalBackendEngine.updateCustomSearch(search: CustomSearch): CustomSearch {
    val record = components().customSearchService.update(search.id, search)
        ?: throw BackendApiException(404, "Custom search was not found.")
    components().scheduler.refreshCustomSearch(record)
    return record
}

fun LocalBackendEngine.deleteCustomSearch(searchId: String) {
    if (!components().customSearchService.delete(searchId)) {
        throw BackendApiException(404, "Custom search was not found.")
    }
    components().scheduler.removeCustomSearch(searchId)
}

fun LocalBackendEngine.runCustomSearch(searchId: String): CustomSearchRun {
    val service = components().customSearchService
    val run = try {
        service.run(searchId)
    } catch (exception: NoSuchElementException) {
        throw BackendApiException(404, exception.message.orEmpty())
    }
    service.get(searchId)?.let { components().scheduler.refreshCustomSearch(it) }
    return run
}

fun LocalBackendEngine.listCustomSearchRuns(
    searchId: String,
    limit: Int = 20,
): List<CustomSearchRun> {
    return try {
        components().customSearchService.listRuns(searchId, limit = limit)
    } catch (exception: NoSuchElementException) {
        throw BackendApiException(404, exception.message.orEmpty())
    }
}
