package com.rich.chester_app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.rich.chester_app.R
import com.rich.chester_app.data.canonicalEmploymentType
import java.util.Locale

@Composable
internal fun employmentTypeLabel(value: String): String {
    return when (val canonical = canonicalEmploymentType(value)) {
        "full_time" -> stringResource(R.string.search_employment_full_time)
        "part_time" -> stringResource(R.string.search_employment_part_time)
        "contract" -> stringResource(R.string.search_employment_contract)
        "freelance" -> stringResource(R.string.search_employment_freelance)
        "temporary" -> stringResource(R.string.search_employment_temporary)
        "internship" -> stringResource(R.string.search_employment_internship)
        "volunteer" -> stringResource(R.string.search_employment_volunteer)
        else -> {
            val fallback = canonical.replace('_', ' ').ifBlank { value.trim() }
            fallback.replaceFirstChar { char ->
                if (char.isLowerCase()) char.titlecase(Locale.ROOT) else char.toString()
            }
        }
    }
}
