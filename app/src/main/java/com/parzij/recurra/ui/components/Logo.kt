package com.parzij.recurra.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.parzij.recurra.R

@Composable
internal fun Logo(modifier: Modifier = Modifier, colorFilter: ColorFilter? = null) {
    Image(
        painter = painterResource(id = R.drawable.logo_recurra),
        contentDescription = stringResource(id = R.string.app_name),
        modifier = modifier.size(width = 153.dp, height = 38.dp),
        colorFilter = colorFilter,
    )
}
