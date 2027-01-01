package com.rich.chester_app.backend

import java.text.Normalizer
import java.util.Locale

data class AdzunaCountry(
    val code: String,
    val nameSpanish: String,
    val nameEnglish: String,
) {
    fun displayName(locale: Locale): String =
        if (locale.language.equals("es", ignoreCase = true)) nameSpanish else nameEnglish

    fun displayLabel(locale: Locale): String =
        "${code.uppercase(Locale.ROOT)} - ${displayName(locale)}"
}

/**
 * Countries of the Americas ordered from Canada to Argentina. Adzuna expects
 * the two-letter code, but configuration and search inputs also accept full
 * country names.
 */
object AdzunaCountries {
    const val ALL = "all"

    val allAmericas: List<AdzunaCountry> = listOf(
        AdzunaCountry("ca", "Canadá", "Canada"),
        AdzunaCountry("us", "Estados Unidos", "United States"),
        AdzunaCountry("mx", "México", "Mexico"),
        AdzunaCountry("gt", "Guatemala", "Guatemala"),
        AdzunaCountry("bz", "Belice", "Belize"),
        AdzunaCountry("sv", "El Salvador", "El Salvador"),
        AdzunaCountry("hn", "Honduras", "Honduras"),
        AdzunaCountry("ni", "Nicaragua", "Nicaragua"),
        AdzunaCountry("cr", "Costa Rica", "Costa Rica"),
        AdzunaCountry("pa", "Panamá", "Panama"),
        AdzunaCountry("bs", "Bahamas", "Bahamas"),
        AdzunaCountry("cu", "Cuba", "Cuba"),
        AdzunaCountry("jm", "Jamaica", "Jamaica"),
        AdzunaCountry("ht", "Haití", "Haiti"),
        AdzunaCountry("do", "República Dominicana", "Dominican Republic"),
        AdzunaCountry("ag", "Antigua y Barbuda", "Antigua and Barbuda"),
        AdzunaCountry("kn", "San Cristóbal y Nieves", "Saint Kitts and Nevis"),
        AdzunaCountry("dm", "Dominica", "Dominica"),
        AdzunaCountry("lc", "Santa Lucía", "Saint Lucia"),
        AdzunaCountry("vc", "San Vicente y las Granadinas", "Saint Vincent and the Grenadines"),
        AdzunaCountry("bb", "Barbados", "Barbados"),
        AdzunaCountry("gd", "Granada", "Grenada"),
        AdzunaCountry("tt", "Trinidad y Tobago", "Trinidad and Tobago"),
        AdzunaCountry("co", "Colombia", "Colombia"),
        AdzunaCountry("ve", "Venezuela", "Venezuela"),
        AdzunaCountry("gy", "Guyana", "Guyana"),
        AdzunaCountry("sr", "Surinam", "Suriname"),
        AdzunaCountry("ec", "Ecuador", "Ecuador"),
        AdzunaCountry("pe", "Perú", "Peru"),
        AdzunaCountry("br", "Brasil", "Brazil"),
        AdzunaCountry("bo", "Bolivia", "Bolivia"),
        AdzunaCountry("py", "Paraguay", "Paraguay"),
        AdzunaCountry("cl", "Chile", "Chile"),
        AdzunaCountry("uy", "Uruguay", "Uruguay"),
        AdzunaCountry("ar", "Argentina", "Argentina"),
    )

    /** Mainland countries used by the configuration selector. */
    val principalCountries: List<AdzunaCountry> = allAmericas.filter { country ->
        country.code in setOf(
            "ca", "us", "mx", "gt", "sv", "hn", "ni", "cr", "pa",
            "co", "ve", "ec", "pe", "bo", "br", "py", "cl", "uy", "ar",
        )
    }

    /** Markets supported by the Adzuna jobs API. */
    val adzunaMarketCodes: List<String> = listOf(
        "at", "au", "be", "br", "ca", "ch", "de", "es", "fr", "gb",
        "ie", "in", "it", "mx", "nl", "nz", "pl", "sg", "us", "za",
    )

    fun isAll(value: String): Boolean {
        val normalized = value.trim().lowercase(Locale.ROOT)
        return normalized == ALL || normalized in setOf("todos", "todo", "any")
    }

    fun resolve(value: String): AdzunaCountry? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        if (" - " in trimmed) return resolve(trimmed.substringBefore(" - "))
        findByCode(trimmed)?.let { return it }
        val normalized = normalizeName(trimmed)
        return allAmericas.firstOrNull { country ->
            normalizeName(country.nameSpanish) == normalized ||
                normalizeName(country.nameEnglish) == normalized
        }
    }

    private fun findByCode(value: String): AdzunaCountry? {
        val code = value.trim().lowercase(Locale.ROOT)
        return allAmericas.firstOrNull { it.code == code }
    }

    private fun normalizeName(value: String): String {
        val decomposed = Normalizer.normalize(
            value.lowercase(Locale.ROOT),
            Normalizer.Form.NFKD,
        )
        return decomposed
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
    }
}
