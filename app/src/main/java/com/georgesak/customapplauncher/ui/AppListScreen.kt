package com.georgesak.customapplauncher.ui

import android.content.ComponentName
import android.os.Process
import android.os.UserHandle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.georgesak.customapplauncher.AppItem
import com.georgesak.customapplauncher.AppListFilter
import com.georgesak.customapplauncher.R
import com.georgesak.customapplauncher.ui.theme.CustomAppLauncherTheme

private val AppIconSize = 40.dp
private val IconPlaceholderShape = RoundedCornerShape(10.dp)
private val DefaultBadgeShape = RoundedCornerShape(12.dp)
private const val APP_ROW_CONTENT_TYPE = "app_row"

@Composable
fun AppListScreen(
    apps: List<AppItem>,
    selectedPackageName: String?,
    selectedUserHandle: UserHandle? = null,
    isLoading: Boolean = false,
    notificationsEnabled: Boolean = true,
    getCachedIcon: (String) -> ImageBitmap? = { null },
    loadIcon: suspend (AppItem, Int) -> ImageBitmap? = { _, _ -> null },
    onSelectDefaultApp: (AppItem) -> Unit,
    onLaunchAppOnce: (AppItem) -> Unit = {},
    onClearDefaultApp: () -> Unit = {},
    onChangeHomeLauncherClick: () -> Unit = {},
    onEnableNotificationsClick: () -> Unit = {}
) {
    val focusManager = LocalFocusManager.current
    var filterText by rememberSaveable { mutableStateOf("") }
    val iconSizePx = with(LocalDensity.current) { AppIconSize.roundToPx() }
    val clickLabel = stringResource(R.string.action_set_default_and_launch)
    val longClickLabel = stringResource(R.string.action_launch_once)
    val defaultBadgeText = stringResource(R.string.default_app_badge)

    val matchesSelection = remember(selectedPackageName, selectedUserHandle) {
        { app: AppItem ->
            selectedPackageName != null &&
                app.packageName == selectedPackageName &&
                (selectedUserHandle == null || app.userHandle == selectedUserHandle)
        }
    }

    val filteredApps = remember(apps, selectedPackageName, selectedUserHandle, filterText) {
        AppListFilter.filterAndSort(
            apps = apps,
            selectedPackageName = selectedPackageName,
            query = filterText,
            packageNameSelector = { it.packageName },
            labelSelector = { it.label },
            isSelectedPredicate = matchesSelection
        )
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onChangeHomeLauncherClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.change_home_launcher),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (selectedPackageName != null) {
                    OutlinedButton(onClick = onClearDefaultApp) {
                        Text(
                            text = stringResource(R.string.clear_default_app),
                            maxLines = 1
                        )
                    }
                }
            }

            if (!notificationsEnabled) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.notifications_disabled_warning),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = onEnableNotificationsClick) {
                            Text(stringResource(R.string.enable_notifications))
                        }
                    }
                }
            }

            OutlinedTextField(
                value = filterText,
                onValueChange = { filterText = it },
                label = { Text(stringResource(R.string.filter_apps_label)) },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (filterText.isNotEmpty()) {
                        IconButton(onClick = { filterText = "" }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = stringResource(R.string.clear_filter_description)
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )

            Text(
                text = stringResource(R.string.picker_usage_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding()
            ) {
                when {
                    isLoading && apps.isEmpty() -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    filteredApps.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.empty_apps_list),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        )
                    }

                    else -> {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(
                                items = filteredApps,
                                key = { it.stableKey },
                                contentType = { APP_ROW_CONTENT_TYPE }
                            ) { app ->
                                AppRow(
                                    app = app,
                                    isSelected = matchesSelection(app),
                                    iconSizePx = iconSizePx,
                                    clickLabel = clickLabel,
                                    longClickLabel = longClickLabel,
                                    defaultBadgeText = defaultBadgeText,
                                    getCachedIcon = getCachedIcon,
                                    loadIcon = loadIcon,
                                    onSelectDefaultApp = onSelectDefaultApp,
                                    onLaunchAppOnce = onLaunchAppOnce,
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: AppItem,
    isSelected: Boolean,
    iconSizePx: Int,
    clickLabel: String,
    longClickLabel: String,
    defaultBadgeText: String,
    getCachedIcon: (String) -> ImageBitmap?,
    loadIcon: suspend (AppItem, Int) -> ImageBitmap?,
    onSelectDefaultApp: (AppItem) -> Unit,
    onLaunchAppOnce: (AppItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var iconBitmap by remember(app.stableKey, iconSizePx) {
        mutableStateOf(getCachedIcon(app.stableKey)?.takeIf { it.width == iconSizePx })
    }

    if (iconBitmap == null) {
        LaunchedEffect(app.stableKey, iconSizePx) {
            iconBitmap = loadIcon(app, iconSizePx)
        }
    }

    val containerColor =
        if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val contentColor =
        if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor)
            .combinedClickable(
                onClickLabel = clickLabel,
                onLongClickLabel = longClickLabel,
                onClick = { onSelectDefaultApp(app) },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLaunchAppOnce(app)
                }
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val bitmap = iconBitmap
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(AppIconSize)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(AppIconSize)
                    .clip(IconPlaceholderShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        Text(
            text = app.label,
            color = contentColor,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (isSelected) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = DefaultBadgeShape
            ) {
                Text(
                    text = defaultBadgeText,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun AppListScreenPreview() {
    val user = Process.myUserHandle()
    val sampleApps = listOf(
        AppItem(
            label = "Movie Poster",
            packageName = "com.georgesak.movieposter",
            componentName = ComponentName("com.georgesak.movieposter", "MainActivity"),
            userHandle = user
        ),
        AppItem(
            label = "Settings",
            packageName = "com.android.settings",
            componentName = ComponentName("com.android.settings", "Settings"),
            userHandle = user
        )
    )
    CustomAppLauncherTheme {
        AppListScreen(
            apps = sampleApps,
            selectedPackageName = "com.georgesak.movieposter",
            notificationsEnabled = false,
            onSelectDefaultApp = {}
        )
    }
}
