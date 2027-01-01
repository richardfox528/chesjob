package com.rich.chester_app.backend

import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.CustomRoleDraft
import com.rich.chester_app.data.RoleDefinition

fun LocalBackendEngine.listRoles(): List<RoleDefinition> {
    roleRegistry.reload()
    return roleRegistry.listRoles()
}

fun LocalBackendEngine.createCustomRole(draft: CustomRoleDraft): RoleDefinition {
    val role = roleRegistry.createCustom(
        profession = draft.profession,
        displayNameEs = draft.displayNameEs,
        displayNameEn = draft.displayNameEn,
        searchQuery = draft.searchQuery,
        keywords = draft.keywords,
        aliases = draft.aliases,
    )
    return role
}

fun LocalBackendEngine.listCvs(): List<CvMetadata> = cvLibrary.listMetadata()

fun LocalBackendEngine.analyzeCv(
    excerpt: String,
    filename: String,
    role: String,
    preferredLanguage: String,
    sha256: String,
): CvAnalysisResult = cvAnalysis.analyze(
    excerpt = excerpt,
    filename = filename,
    role = role,
    preferredLanguage = preferredLanguage,
    sha256 = sha256,
)

fun LocalBackendEngine.upsertCv(metadata: CvMetadata): CvMetadata =
    cvLibrary.upsertMetadata(metadata)

fun LocalBackendEngine.deleteCv(cvId: String) {
    if (!cvLibrary.delete(cvId)) {
        throw BackendApiException(404, "CV was not found.")
    }
}
