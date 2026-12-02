package com.parzij.recurra.ui.components

import androidx.compose.ui.res.dimensionResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.parzij.recurra.R
import com.parzij.recurra.ui.theme.OnestFontFamily

enum class TopBarScreen {
    Home,
    Calendar,
    Profile,
}

@Composable
fun RecurraTopBar(
    screen: TopBarScreen,
    modifier: Modifier = Modifier,
    userName: String = "",
) {
    val name = userName.trim()
    val title =
        when (screen) {
            TopBarScreen.Home ->
                if (name.isEmpty()) {
                    stringResource(R.string.home_greeting_without_name)
                } else {
                    stringResource(R.string.home_greeting, name)
                }
            TopBarScreen.Calendar -> stringResource(R.string.calendar_title)
            TopBarScreen.Profile -> stringResource(R.string.profile_title)
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = dimensionResource(R.dimen.screen_margin))
                .padding(top = 30.dp)
    ) {
        Logo()
        Spacer(Modifier.height(25.dp))
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth(),
            style =
                MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = OnestFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp,
                ),
            color = colorResource(R.color.black),
            textAlign = TextAlign.Start,
        )
    }
}
