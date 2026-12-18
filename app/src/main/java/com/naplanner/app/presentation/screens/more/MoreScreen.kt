package com.naplanner.app.presentation.screens.more

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naplanner.app.R
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.AppSettings
import com.naplanner.app.presentation.navigation.Routes

@Composable
fun MoreScreen(container: AppContainer, onOpen: (String) -> Unit) {
    val settings by container.settings.flow.collectAsStateWithLifecycle(initialValue = AppSettings())

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        // Profile header
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        settings.userName.take(1).ifBlank { "?" }.uppercase(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        settings.userName.ifBlank { stringResource(R.string.nav_more) },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        stringResource(R.string.more_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.padding(12.dp))

        MoreRow(Icons.Rounded.History, stringResource(R.string.more_review)) { onOpen(Routes.REVIEW) }
        MoreRow(Icons.Rounded.Flag, stringResource(R.string.more_goals)) { onOpen(Routes.GOALS) }
        MoreRow(Icons.Rounded.EmojiEvents, stringResource(R.string.more_achievements)) { onOpen(Routes.ACHIEVEMENTS) }
        MoreRow(Icons.Rounded.Timeline, stringResource(R.string.more_monthly_report)) { onOpen(Routes.MONTHLY_REPORT) }
        MoreRow(Icons.Rounded.FlashOn, stringResource(R.string.more_focus)) { onOpen(Routes.FOCUS) }
        MoreRow(Icons.Rounded.Dashboard, stringResource(R.string.more_templates)) { onOpen(Routes.TEMPLATES) }
        MoreRow(Icons.Rounded.Storage, stringResource(R.string.more_data_backup)) { onOpen(Routes.EXPORT) }
        MoreRow(Icons.Rounded.Widgets, stringResource(R.string.more_widgets)) { onOpen(Routes.WIDGETS_GUIDE) }
        MoreRow(Icons.Rounded.Settings, stringResource(R.string.more_settings)) { onOpen(Routes.SETTINGS) }

        Spacer(Modifier.weight(1f))
        Text(
            stringResource(R.string.privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MoreRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, onClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .clickable { onClick() }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
