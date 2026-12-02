package com.parzij.recurra.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal fun Modifier.screenContentWidth() =
    fillMaxWidth().wrapContentWidth().widthIn(max = 720.dp).fillMaxWidth()
