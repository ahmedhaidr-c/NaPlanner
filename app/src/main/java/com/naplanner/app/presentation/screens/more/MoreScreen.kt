package com.naplanner.app.presentation.screens.more

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.naplanner.app.presentation.components.NaDivider
import com.naplanner.app.presentation.components.SettingGroupCard
import com.naplanner.app.presentation.components.SettingRow
import com.naplanner.app.presentation.navigation.Routes
import com.naplanner.app.presentation.theme.NaDimens
import com.naplanner.app.presentation.theme.extended

/**
 * Profile — the personal hub of the app: identity card, then grouped
 * destinations (Planning / Reflection / Data / General). Replaces the old
 * flat "More" list with scannable sections; every route stays identical.
 */
@Composable
fun MoreScreen(container: AppContainer, onOpen: (String) -> Unit) {
    val settings by container.settings.flow.collectAsStateWithLifecycle(initialValue = AppSettings())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = NaDimens.ScreenPadding,
            end = NaDimens.ScreenPadding,
            top = NaDimens.SpacingMD,
            bottom = NaDimens.SpacingXXXL
        ),
        verticalArrangement = Arrangement.spacedBy(NaDimens.CardInnerSpacing)
    ) {
        item(key = "identity") {
            // Identity card: avatar, name, brand tagline
            androidx.compose.material3.Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(NaDimens.RadiusCard),
                color = MaterialTheme.colorScheme.surface,
                border = androidx.compose.foundation.BorderStroke(
                    NaDimens.StrokeThin,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(NaDimens.CardPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(64.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            settings.userName.take(1).ifBlank { "?" }.uppercase(),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.width(NaDimens.SpacingLG))
                    Column {
                        Text(
                            settings.userName.ifBlank { stringResource(R.string.nav_profile) },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            stringResource(R.string.brand_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "planning_group") {
            SettingGroupCard(title = stringResource(R.string.profile_section_planning)) {
                SettingRow(
                    icon = Icons.Rounded.FlashOn,
                    title = stringResource(R.string.more_focus),
                    onClick = { onOpen(Routes.FOCUS) },
                    tint = MaterialTheme.colorScheme.primary
                )
                NaDivider()
                SettingRow(
                    icon = Icons.Rounded.Folder,
                    title = stringResource(R.string.more_templates),
                    onClick = { onOpen(Routes.TEMPLATES) }
                )
            }
        }

        item(key = "reflection_group") {
            SettingGroupCard(title = stringResource(R.string.profile_section_reflection)) {
                SettingRow(
                    icon = Icons.Rounded.History,
                    title = stringResource(R.string.more_review),
                    onClick = { onOpen(Routes.REVIEW) },
                    tint = MaterialTheme.extended.info
                )
                NaDivider()
                SettingRow(
                    icon = Icons.Rounded.Timeline,
                    title = stringResource(R.string.more_monthly_report),
                    onClick = { onOpen(Routes.MONTHLY_REPORT) },
                    tint = MaterialTheme.extended.info
                )
                NaDivider()
                SettingRow(
                    icon = Icons.Rounded.TrendingUp,
                    title = stringResource(R.string.more_goals),
                    onClick = { onOpen(Routes.GOALS) },
                    tint = MaterialTheme.extended.success
                )
                NaDivider()
                SettingRow(
                    icon = Icons.Rounded.EmojiEvents,
                    title = stringResource(R.string.more_achievements),
                    onClick = { onOpen(Routes.ACHIEVEMENTS) },
                    tint = MaterialTheme.extended.warning
                )
            }
        }

        item(key = "data_group") {
            SettingGroupCard(title = stringResource(R.string.profile_section_data)) {
                SettingRow(
                    icon = Icons.Rounded.Storage,
                    title = stringResource(R.string.more_data_backup),
                    onClick = { onOpen(Routes.EXPORT) },
                    tint = MaterialTheme.colorScheme.secondary
                )
                NaDivider()
                SettingRow(
                    icon = Icons.Rounded.Widgets,
                    title = stringResource(R.string.more_widgets),
                    onClick = { onOpen(Routes.WIDGETS_GUIDE) },
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
        }

        item(key = "general_group") {
            SettingGroupCard(title = stringResource(R.string.profile_section_general)) {
                SettingRow(
                    icon = Icons.Rounded.Settings,
                    title = stringResource(R.string.more_settings),
                    onClick = { onOpen(Routes.SETTINGS) }
                )
                NaDivider()
                SettingRow(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.about_naplanner),
                    onClick = { onOpen(Routes.SETTINGS) },
                    subtitle = stringResource(R.string.privacy_note)
                )
            }
        }
    }
}
