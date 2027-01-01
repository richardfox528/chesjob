package com.rich.chester_app.capture

import java.util.Locale

/**
 * Placeholder and empty-option heuristics shared by form control
 * classification and value checks.
 */
internal object FormPlaceholderValues {
    private val PLACEHOLDER_PREFIXES = listOf(
        "select",
        "choose",
        "pick",
        "seleccione",
        "selecciona",
        "seleccionar",
        "elige",
        "elegir",
        "escoge",
        "escoger",
        "none",
        "ninguno",
        "ninguna",
        "option",
        "opción",
        "opcion",
        "--",
        "- ",
        "...",
    )

    private val DROPDOWN_PLACEHOLDER_PREFIXES = listOf(
        "select ",
        "choose ",
        "pick ",
        "seleccione ",
        "selecciona ",
        "seleccionar ",
        "elige ",
        "elegir ",
        "escoge ",
        "escoger ",
        "selecione ",
    )

    private val TEXT_PLACEHOLDER_PREFIXES = listOf(
        "enter ",
        "type ",
        "write ",
        "input ",
        "e.g",
        "eg.",
        "ej.",
        "ejemplo",
        "example",
        "placeholder",
        "your ",
        "tu ",
        "ingresa",
        "ingrese",
        "escribe",
        "digita",
        "digite",
        "captura",
        "john doe",
        "jane doe",
        "juan perez",
        "search ",
        "buscar ",
        "find ",
        "por favor",
        "opcional",
        "optional",
        "cuentanos",
        "describe ",
        "responde",
        "respuesta",
        "introduce",
        "indica ",
        "solo ",
        "sólo ",
    )
    private val EMAIL_PLACEHOLDER_LOCAL_PARTS = setOf(
        "you",
        "your",
        "tu",
        "name",
        "nombre",
        "email",
        "correo",
        "user",
        "usuario",
        "example",
        "ejemplo",
        "john",
        "jane",
        "juan",
        "test",
        "placeholder",
        "micorreo",
        "tucorreo",
        "tunombre",
    )
    private val EMAIL_PATTERN = Regex("[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}")

    private val EXACT_PLACEHOLDER_VALUES = setOf(
        "nombre",
        "nombres",
        "apellido",
        "apellidos",
        "nombre completo",
        "nombre y apellido",
        "nombre y apellidos",
        "correo",
        "correo electronico",
        "email",
        "email address",
        "password",
        "contrasena",
        "date",
        "fecha",
        "time",
        "hora",
        "url",
        "website",
        "search",
        "buscar",
        "number",
        "numero",
        "message",
        "mensaje",
        "cover letter",
        "carta de presentacion",
        "phone",
        "phone number",
        "telefono",
        "telefono movil",
        "full name",
        "first name",
        "last name",
        "ciudad",
        "pais",
        "direccion",
        "city",
        "country",
        "address",
        "you@example.com",
        "your@example.com",
        "name@example.com",
        "email@example.com",
        "user@example.com",
        "you@email.com",
        "name@email.com",
        "example@example.com",
        "john.doe@example.com",
        "jane.doe@example.com",
        "yourname@example.com",
        "youremail@example.com",
        "correo@ejemplo.com",
        "nombre@ejemplo.com",
        "tu@correo.com",
        "dd/mm/yyyy",
        "dd/mm/aaaa",
        "mm/dd/yyyy",
        "mm/dd/aaaa",
        "yyyy-mm-dd",
        "aaaa-mm-dd",
        "yyyy/mm/dd",
        "aaaa/mm/dd",
        "dd-mm-yyyy",
        "dd-mm-aaaa",
        "mm-dd-yyyy",
        "mm-dd-aaaa",
        "day/month/year",
        "dia/mes/ano",
        "year/month/day",
        "ano/mes/dia",
    )

    fun isPlaceholder(value: String): Boolean {
        val raw = value.trim().lowercase(Locale.ROOT)
        val normalized = FormHeuristics.normalize(value)
        if (normalized.isEmpty()) return true
        if (normalized in EXACT_PLACEHOLDER_VALUES) return true
        if (looksLikeEmailPlaceholder(raw)) return true
        if (FormFieldHints.looksLikeDatePlaceholder(raw) ||
            FormFieldHints.looksLikeDatePlaceholder(normalized) ||
            FormFieldHints.looksLikeTimePlaceholder(raw) ||
            FormFieldHints.looksLikeTimePlaceholder(normalized)
        ) {
            return true
        }
        return PLACEHOLDER_PREFIXES.any { prefix ->
            normalized == prefix.trim() || normalized.startsWith(prefix)
        } || TEXT_PLACEHOLDER_PREFIXES.any { prefix ->
            normalized.startsWith(prefix)
        }
    }

    fun startsWithDropdownPlaceholder(normalized: String): Boolean =
        DROPDOWN_PLACEHOLDER_PREFIXES.any { prefix ->
            normalized == prefix.trim() || normalized.startsWith(prefix)
        } || isDropdownPlaceholder(normalized)

    fun isDropdownPlaceholder(normalized: String): Boolean {
        if (normalized.isEmpty()) return false
        if (startsWithDropdownPrefix(normalized)) return true
        val tokens = listOf(
            "selecciona",
            "seleccione",
            "seleccionar",
            "elige",
            "elegir",
            "escoge",
            "escoger",
            "choose",
            "select",
            "pick",
        )
        return tokens.any { token ->
            normalized == token ||
                normalized.startsWith("$token ") ||
                normalized.contains(" $token ")
        } || normalized.startsWith("--") ||
                normalized.contains("-- selecc") ||
                normalized.contains("-- elig") ||
                normalized.contains("-- choose") ||
                normalized.contains("-- select")
    }

    private fun startsWithDropdownPrefix(normalized: String): Boolean =
        DROPDOWN_PLACEHOLDER_PREFIXES.any { prefix ->
            normalized == prefix.trim() || normalized.startsWith(prefix)
        }

    private fun looksLikeEmailPlaceholder(raw: String): Boolean {
        if (!EMAIL_PATTERN.matches(raw)) return false
        val local = raw.substringBefore('@')
        val domain = raw.substringAfter('@')
        if (local in EMAIL_PLACEHOLDER_LOCAL_PARTS) return true
        if (local.startsWith("your") ||
            local.startsWith("you.") ||
            local.startsWith("tu.") ||
            local.startsWith("tucorreo") ||
            local.startsWith("micorreo") ||
            local.startsWith("ejemplo") ||
            local.startsWith("placeholder")
        ) {
            return true
        }
        return domain.startsWith("ejemplo.") ||
            domain.startsWith("placeholder.") ||
            domain.startsWith("dominio.")
    }
}
