package com.rich.chester_app.backend

import com.rich.chester_app.data.RoleDefinition

class RoleRegistry(private val repository: VacancyRepository? = null) {
    private var customRoles: List<RoleDefinition> = emptyList()

    init {
        if (repository != null) reload()
    }

    fun reload() {
        customRoles = repository?.listCustomRoles().orEmpty()
    }

    fun listRoles(): List<RoleDefinition> = PREDEFINED_ROLES + customRoles

    fun resolve(value: String): RoleDefinition? {
        if (value.isBlank()) return null
        val key = normalizeRoleText(value)
        listRoles().firstOrNull { normalizeRoleText(it.id) == key }?.let { return it }
        return listRoles().firstOrNull { it.matches(value) }
    }

    fun require(value: String): RoleDefinition =
        resolve(value) ?: throw IllegalArgumentException("Role '$value' is not supported.")

    fun createCustom(
        roleId: String = "",
        profession: String,
        displayNameEs: String = "",
        displayNameEn: String = "",
        category: String = "",
        searchQuery: String = "",
        keywords: List<String> = emptyList(),
        aliases: List<String> = emptyList(),
    ): RoleDefinition {
        val base = roleId.trim().ifEmpty { displayNameEn.trim() }
            .ifEmpty { displayNameEs.trim() }
            .ifEmpty { profession }
        val slug = slugifyRole(base)
        if (slug.isEmpty() || !ROLE_ID_PATTERN.matches(slug)) {
            throw IllegalArgumentException(
                "Role id must contain 2-40 lowercase letters, digits, or hyphens " +
                    "and start with a letter.",
            )
        }
        if (resolve(slug) != null) {
            throw IllegalArgumentException("Role '$slug' already exists.")
        }
        val professionClean = trimCollapse(profession).take(80)
        if (professionClean.length < 2 ||
            !Regex("[A-Za-zÁÉÍÓÚáéíóúÑñ]").containsMatchIn(professionClean)
        ) {
            throw IllegalArgumentException(
                "A custom role needs a real profession or occupational area.",
            )
        }
        val searchClean = if (searchQuery.isNotBlank()) {
            trimCollapse(searchQuery).take(120)
        } else {
            professionClean
        }
        if (searchClean.length < 2) {
            throw IllegalArgumentException("The search query for the custom role is too short.")
        }
        val displayEs = trimCollapse(displayNameEs).take(80).ifEmpty { professionClean }
        val displayEn = trimCollapse(displayNameEn).take(80).ifEmpty { displayEs }
        val categoryClean = trimCollapse(category).take(50).ifEmpty { "profession" }
        if (!Regex("[A-Za-zÁÉÍÓÚáéíóúÑñ0-9 _-]+").matches(categoryClean)) {
            throw IllegalArgumentException("Role category contains unsupported characters.")
        }
        var keywordItems = keywords.map { it.trim() }
            .map { trimCollapse(it).take(60) }
            .filter { it.isNotEmpty() }
            .distinct()
        if (keywordItems.isEmpty()) keywordItems = listOf(searchClean)
        if (keywordItems.size > 20) {
            throw IllegalArgumentException("A custom role can define at most 20 keywords.")
        }
        val aliasItems = aliases.map { trimCollapse(it).take(60) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(20)
        val role = RoleDefinition(
            id = slug,
            displayNameEs = displayEs,
            displayNameEn = displayEn,
            profession = professionClean,
            category = categoryClean,
            searchQuery = searchClean,
            keywords = keywordItems,
            aliases = aliasItems,
            custom = true,
        )
        repository?.saveCustomRole(role)
        customRoles = if (customRoles.any { it.id == role.id }) {
            customRoles.map { if (it.id == role.id) role else it }
        } else {
            customRoles + role
        }
        return role
    }

}
