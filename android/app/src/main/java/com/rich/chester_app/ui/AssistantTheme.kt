package com.rich.chester_app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.colorResource
import com.rich.chester_app.R

@Composable
fun AssistantTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) {
        darkColorScheme(
            primary = colorResource(R.color.brand_primary),
            onPrimary = colorResource(R.color.brand_on_primary),
            secondary = colorResource(R.color.brand_secondary),
            background = colorResource(R.color.brand_background),
            surface = colorResource(R.color.brand_surface),
            onSurface = colorResource(R.color.brand_on_surface),
            outline = colorResource(R.color.brand_outline),
        )
    } else {
        lightColorScheme(
            primary = colorResource(R.color.brand_primary),
            onPrimary = colorResource(R.color.brand_on_primary),
            secondary = colorResource(R.color.brand_secondary),
            background = colorResource(R.color.brand_background),
            surface = colorResource(R.color.brand_surface),
            onSurface = colorResource(R.color.brand_on_surface),
            outline = colorResource(R.color.brand_outline),
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}
