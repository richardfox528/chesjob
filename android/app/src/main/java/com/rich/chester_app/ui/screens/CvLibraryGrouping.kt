package com.rich.chester_app.ui.screens

import com.rich.chester_app.data.CvMetadata
import com.rich.chester_app.data.RoleDefinition

internal data class CvLibraryLanguageGroup(
    val language: String,
    val cvs: List<CvMetadata>,
)

internal data class CvLibraryRoleGroup(
    val role: String,
    val totalCount: Int,
    val languageGroups: List<CvLibraryLanguageGroup>,
)

/**
 * Groups saved CVs by role and then by language so a paired Spanish/English
 * upload stays visibly organized in the library.
 */
internal fun groupCvsByRoleAndLanguage(
    cvs: List<CvMetadata>,
    roles: List<RoleDefinition>,
): List<CvLibraryRoleGroup> {
    val roleOrder = roles
        .mapIndexed { index, role -> role.id to index }
        .toMap()
    return cvs
        .groupBy { it.role.ifBlank { "general" } }
        .toList()
        .sortedWith(
            compareBy(
                { [roleId, _] -> roleOrder[roleId] ?: Int.MAX_VALUE },
                { [roleId, _] -> roleId },
            ),
        )
        .map { [roleId, roleCvs] ->
            val languageGroups = roleCvs
                .groupBy { if (it.language == "en") "en" else "es" }
                .toList()
                .sortedBy { [language, _] -> if (language == "es") 0 else 1 }
                .map { [language, items] ->
                    CvLibraryLanguageGroup(
                        language = language,
                        cvs = items.sortedWith(
                            compareBy(
                                { it.filename.lowercase() },
                                { it.cvId },
                            ),
                        ),
                    )
                }
            CvLibraryRoleGroup(
                role = roleId,
                totalCount = roleCvs.size,
                languageGroups = languageGroups,
            )
        }
}
