package com.parzij.recurra.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.parzij.recurra.R
import com.parzij.recurra.ui.components.Logo
import com.parzij.recurra.ui.components.messageResource
import com.parzij.recurra.ui.session.UiError
import com.parzij.recurra.ui.theme.LightStatusBarIcons
import com.parzij.recurra.ui.theme.NavigationBarAppearance
import com.parzij.recurra.ui.theme.RecurraCream
import com.parzij.recurra.ui.theme.RecurraNavy
import com.parzij.recurra.ui.theme.RecurraPlum
import com.parzij.recurra.ui.theme.RecurraTheme
import com.parzij.recurra.ui.theme.RecurraWelcomeMint
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

private val SlowStartupTimeout = 8.seconds

@Composable
internal fun StartupScreen(
    phase: AuthSessionUi,
    error: UiError?,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
) {
    NavigationBarAppearance(darkBackground = true)
    LightStatusBarIcons()
    var attempt by remember { mutableIntStateOf(0) }
    var isSlow by remember(attempt) { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        delay(SlowStartupTimeout)
        isSlow = true
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(RecurraNavy, RecurraPlum)))
            .safeDrawingPadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Logo(
                modifier = Modifier.size(width = 216.dp, height = 54.dp),
                colorFilter = ColorFilter.tint(RecurraCream),
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.startup_tagline),
                style = MaterialTheme.typography.bodyLarge,
                color = RecurraCream,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            if (error == null) {
                val loading = stringResource(R.string.loading)
                CircularProgressIndicator(
                    modifier = Modifier.size(42.dp).semantics { stateDescription = loading },
                    color = RecurraWelcomeMint,
                    trackColor = RecurraCream.copy(alpha = 0.18f),
                    strokeWidth = 3.dp,
                )
            }
            if (error != null || isSlow) {
                if (error == null) Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(error?.messageResource() ?: R.string.startup_slow),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = RecurraCream,
                )
                TextButton(
                    enabled = canRetry,
                    onClick = {
                        attempt++
                        onRetry()
                    },
                ) {
                    Text(
                        stringResource(R.string.retry),
                        color = RecurraWelcomeMint.copy(alpha = if (canRetry) 1f else 0.5f),
                    )
                }
                if (phase is AuthSessionUi.LoadingProfile && canRetry) {
                    TextButton(onClick = onSignOut) {
                        Text(stringResource(R.string.profile_logout), color = RecurraCream)
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StartupScreenPreview() {
    RecurraTheme { StartupScreen(AuthSessionUi.Checking, null, true, {}, {}) }
}
