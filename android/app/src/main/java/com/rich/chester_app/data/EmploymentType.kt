package com.rich.chester_app.data

import java.text.Normalizer
import java.util.Locale

private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val NON_ALPHANUMERIC = Regex("[^a-z0-9]+")

private val EMPLOYMENT_TYPE_ALIASES = mapOf(
    "full time" to "full_time",
    "fulltime" to "full_time",
    "permanent" to "full_time",
    "part time" to "part_time",
    "parttime" to "part_time",
    "contract" to "contract",
    "contractor" to "contract",
    "contractors" to "contract",
    "contract to hire" to "contract",
    "fixed term" to "contract",
    "freelance" to "freelance",
    "freelancer" to "freelance",
    "temporary" to "temporary",
    "temp" to "temporary",
    "internship" to "internship",
    "intern" to "internship",
    "internships" to "internship",
    "volunteer" to "volunteer",
    "volunteering" to "volunteer",
)

fun canonicalEmploymentType(value: String): String {
    val decomposed = Normalizer.normalize(
        value.trim().lowercase(Locale.ROOT),
        Normalizer.Form.NFD,
    )
    val normalized = NON_ALPHANUMERIC
        .replace(COMBINING_MARKS.replace(decomposed, ""), " ")
        .trim()
    if (normalized.isEmpty()) return ""
    return EMPLOYMENT_TYPE_ALIASES[normalized] ?: normalized.replace(' ', '_')
}

fun canonicalEmploymentTypes(values: List<String>): List<String> =
    values.map(::canonicalEmploymentType)
        .filter(String::isNotEmpty)
        .distinct()
