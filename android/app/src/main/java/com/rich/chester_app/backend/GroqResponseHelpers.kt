package com.rich.chester_app.backend

import com.rich.chester_app.data.RoleDefinition
import org.json.JSONObject

internal fun groqTextField(data: JSONObject, name: String, limit: Int): String {
    val value = data.opt(name) as? String ?: return ""
    return value.trim().take(limit)
}

internal fun resolveGroqRole(
    rawRole: String,
    position: String,
    roles: List<RoleDefinition>,
): String {
    val candidate = rawRole.trim()
    if (candidate.isNotEmpty()) {
        val key = normalizeRoleText(candidate)
        roles.firstOrNull { role ->
            normalizeRoleText(role.id) == key || role.matches(candidate)
        }?.let { return it.id }
        val slugKey = key.replace(" ", "-")
        roles.firstOrNull { role ->
            normalizeRoleText(role.id) == normalizeRoleText(slugKey)
        }?.let { return it.id }
    }
    val positionKey = normalizeRoleText(position)
    if (positionKey.isNotEmpty()) {
        var bestRole = ""
        var bestScore = 0
        roles.forEach { role ->
            var score = 0
            role.allTerms().forEach { term ->
                val normalizedTerm = normalizeRoleText(term)
                if (normalizedTerm.isNotEmpty() && normalizedTerm in positionKey) {
                    score = maxOf(score, normalizedTerm.length)
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestRole = role.id
            }
        }
        if (bestRole.isNotEmpty()) return bestRole
    }
    return ""
}
