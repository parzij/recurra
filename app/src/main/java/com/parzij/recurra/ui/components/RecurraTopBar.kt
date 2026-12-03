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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.parzij.recurra.R
import com.parzij.recurra.ui.theme.OnestFontFamily
import java.time.LocalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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
    compact: Boolean = false,
) {
    val title =
        when (screen) {
            TopBarScreen.Home -> homeGreeting(userName)
            TopBarScreen.Calendar -> stringResource(R.string.calendar_title)
            TopBarScreen.Profile -> stringResource(R.string.profile_title)
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = dimensionResource(R.dimen.screen_margin))
                .padding(top = if (compact) 16.dp else 30.dp)
    ) {
        Logo()
        Spacer(Modifier.height(if (compact) 12.dp else 25.dp))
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

@Composable
private fun homeGreeting(userName: String): String {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val hour by produceState(LocalTime.now().hour, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                value = LocalTime.now().hour
                delay(60_000L - Math.floorMod(System.currentTimeMillis(), 60_000L))
            }
        }
    }
    val greeting = stringResource(
        when (hour) {
            in 5..11 -> R.string.home_greeting_morning
            in 12..17 -> R.string.home_greeting_day
            in 18..22 -> R.string.home_greeting_evening
            else -> R.string.home_greeting_night
        },
    )
    val name = userName.trim()
    return if (name.isEmpty()) greeting else stringResource(R.string.home_greeting_with_name, greeting, name)
}
