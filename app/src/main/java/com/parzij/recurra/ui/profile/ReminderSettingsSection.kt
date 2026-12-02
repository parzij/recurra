package com.parzij.recurra.ui.profile

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.parzij.recurra.R
import com.parzij.recurra.notification.REMINDER_CHANNEL
import com.parzij.recurra.ui.theme.RecurraPlum
import com.parzij.recurra.ui.theme.RecurraRed

@Composable
internal fun ReminderSettingsSection(model: ReminderSettingsViewModel) {
    val state by model.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        model.refreshAvailability()
        if (granted) model.enabled(true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.refreshAvailability() }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.reminders_settings_title), color = RecurraPlum)
        val settings = state.settings
        if (settings != null) {
            ReminderSwitch(R.string.reminders_enabled, settings.enabled, !state.saving) { enable ->
                if (enable && Build.VERSION.SDK_INT >= 33 &&
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS,
                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else model.enabled(enable)
            }
            ReminderSwitch(R.string.reminders_three_days, settings.threeDays, !state.saving, model::threeDays)
            ReminderSwitch(R.string.reminders_one_day, settings.oneDay, !state.saving, model::oneDay)
        }
        if (!state.systemAvailable) {
            Text(stringResource(R.string.reminders_blocked), color = RecurraPlum)
            TextButton(onClick = {
                val screen = if (settings?.enabled == true) {
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, REMINDER_CHANNEL)
                } else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                context.startActivity(screen.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text(stringResource(R.string.reminders_system_settings)) }
        }
        if (state.error) {
            Text(stringResource(R.string.reminders_settings_error), color = RecurraRed)
            TextButton(onClick = model::retry) { Text(stringResource(R.string.retry)) }
        }
    }
}

@Composable
private fun ReminderSwitch(label: Int, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val text = stringResource(label)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f))
        Switch(checked, onChange, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = RecurraPlum),
            modifier = Modifier.semantics { contentDescription = text })
    }
}
