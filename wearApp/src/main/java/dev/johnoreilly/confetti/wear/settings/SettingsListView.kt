package dev.johnoreilly.confetti.wear.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LteMobiledata
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalScrollCaptureInProgress
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnState
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import androidx.wear.compose.ui.tooling.preview.WearPreviewLargeRound
import androidx.wear.compose.ui.tooling.preview.WearPreviewSmallRound
import coil.compose.AsyncImage
import ee.schimke.composeai.preview.ScrollMode
import ee.schimke.composeai.preview.ScrollingPreview
import dev.johnoreilly.confetti.BuildConfig
import dev.johnoreilly.confetti.R
import dev.johnoreilly.confetti.wear.components.ScreenHeader
import dev.johnoreilly.confetti.wear.components.bodyTextModifier
import dev.johnoreilly.confetti.wear.preview.ConfettiPreviewScaffold
import dev.johnoreilly.confetti.wear.proto.NetworkDetail
import dev.johnoreilly.confetti.wear.proto.NetworkPreferences
import dev.johnoreilly.confetti.wear.proto.WearPreferences
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@Composable
fun SettingsListView(
    uiState: SettingsUiState,
    conferenceCleared: () -> Unit,
    onRefreshClick: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onEnableDeveloperMode: () -> Unit,
    updatePreferences: (WearPreferences) -> Unit,
    columnState: TransformingLazyColumnState = rememberTransformingLazyColumnState(),
    modifier: Modifier = Modifier,
) {
    val transformationSpec = rememberTransformationSpec()
    ScreenScaffold(
        modifier = modifier,
        scrollState = columnState,
        scrollIndicator = {
            if (!LocalScrollCaptureInProgress.current) {
                ScrollIndicator(columnState)
            }
        },
        edgeButton = {
            EdgeButton(
                onClick = onRefreshClick,
                buttonSize = EdgeButtonSize.Small,
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.settings_refresh),
                )
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = columnState,
            contentPadding = contentPadding,
        ) {
            item {
                ScreenHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ListHeaderDefaults.minimumTopListContentPadding
                        ),
                    text = stringResource(id = R.string.settings),
                    transformation = SurfaceTransformation(transformationSpec),
                )
            }

            item {
                // When the phone has chosen the conference the watch follows it, so a choice
                // made here would be undone: say where to change it instead.
                val setOnPhone = (uiState as? SettingsUiState.Success)?.conferenceSetOnPhone == true
                Button(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(
                            ButtonDefaults.minimumVerticalListContentPadding
                        ),
                    transformation = SurfaceTransformation(transformationSpec),
                    onClick = conferenceCleared,
                    enabled = !setOnPhone,
                    secondaryLabel = if (setOnPhone) {
                        { Text(stringResource(R.string.settings_change_on_phone)) }
                    } else {
                        null
                    },
                ) {
                    Text(stringResource(R.string.settings_change_conference))
                }
            }

            if (uiState is SettingsUiState.Success) {
                val wearPreferences = uiState.wearPreferences
                val networkPreferences = wearPreferences?.networkPreferences

                item {
                    val authUser = uiState.authUser
                    if (authUser == null) {
                        Button(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec)
                                .minimumVerticalContentPadding(
                                    ButtonDefaults.minimumVerticalListContentPadding
                                ),
                            transformation = SurfaceTransformation(transformationSpec),
                            onClick = onSignIn,
                        ) {
                            Text(stringResource(R.string.settings_sign_in))
                        }
                    } else if (uiState.signedInOnPhone) {
                        // Signed in through the phone: signing out here would be undone the next
                        // time the app starts, so it's done on the phone.
                        Button(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec)
                                .minimumVerticalContentPadding(
                                    ButtonDefaults.minimumVerticalListContentPadding
                                ),
                            transformation = SurfaceTransformation(transformationSpec),
                            icon = authUser.photoUrl?.let { photoUrl ->
                                { AsyncImage(model = photoUrl, contentDescription = null) }
                            },
                            onClick = {},
                            enabled = false,
                            secondaryLabel = {
                                Text(stringResource(R.string.settings_signed_in_on_phone))
                            },
                        ) {
                            Text(authUser.name.ifBlank { stringResource(R.string.settings_empty_name) })
                        }
                    } else {
                        val clickActionLabel = stringResource(R.string.settings_action_sign_out)
                        val chipContentDescription = stringResource(
                            R.string.settings_sign_out_chip_content_description,
                            authUser.name
                        )
                        Button(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec)
                                .minimumVerticalContentPadding(
                                    ButtonDefaults.minimumVerticalListContentPadding
                                )
                                .clearAndSetSemantics {
                                    contentDescription = chipContentDescription
                                    onClick(clickActionLabel) {
                                        onSignOut()
                                        true
                                    }
                                },
                            transformation = SurfaceTransformation(transformationSpec),
                            icon = authUser.photoUrl?.let { photoUrl ->
                                { AsyncImage(model = photoUrl, contentDescription = null) }
                            },
                            onClick = { onSignOut() }
                        ) {
                            Text(stringResource(R.string.settings_sign_out))
                        }
                    }
                }

                item {
                    SwitchButton(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(
                                ButtonDefaults.minimumVerticalListContentPadding
                            ),
                        transformation = SurfaceTransformation(transformationSpec),
                        label = { Text(stringResource(R.string.settings_allow_lte)) },
                        icon = {
                            androidx.wear.compose.material3.Icon(
                                imageVector = Icons.Default.LteMobiledata,
                                contentDescription = null
                            )
                        },
                        checked = networkPreferences?.allowLte ?: false,
                        onCheckedChange = {
                            if (wearPreferences != null) {
                                updatePreferences(
                                    wearPreferences.copy(
                                        networkPreferences = (wearPreferences.networkPreferences
                                            ?: NetworkPreferences()).copy(
                                            allowLte = it
                                        )
                                    )
                                )
                            }
                        },
                        enabled = wearPreferences != null
                    )
                }

                item {
                    Button(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(
                                ButtonDefaults.minimumVerticalListContentPadding
                            ),
                        transformation = SurfaceTransformation(transformationSpec),
                        label = {
                            Text(
                                when (wearPreferences?.showNetworks) {
                                    NetworkDetail.NETWORK_DETAIL_NETWORKS_AND_DATA -> stringResource(R.string.settings_show_networks_and_data)
                                    NetworkDetail.NETWORK_DETAIL_NETWORKS -> stringResource(R.string.settings_show_networks)
                                    else -> stringResource(R.string.settings_hide_networks)
                                }
                            )
                        },
                        icon = {
                            androidx.wear.compose.material3.Icon(
                                imageVector = Icons.Default.NetworkPing,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            if (wearPreferences != null) {
                                updatePreferences(
                                    wearPreferences.copy(
                                        showNetworks = when (wearPreferences.showNetworks) {
                                            NetworkDetail.NETWORK_DETAIL_NETWORKS_AND_DATA -> NetworkDetail.NETWORK_DETAIL_NETWORKS
                                            NetworkDetail.NETWORK_DETAIL_NETWORKS -> NetworkDetail.NETWORK_DETAIL_NONE
                                            else -> NetworkDetail.NETWORK_DETAIL_NETWORKS_AND_DATA
                                        }
                                    )
                                )
                            }
                        },
                        enabled = wearPreferences != null
                    )
                }

                item {
                    var developerModeCount by remember { mutableIntStateOf(0) }
                    Text(
                        modifier = bodyTextModifier(transformationSpec)
                            .padding(top = 10.dp)
                            .run {
                                if (!uiState.developerMode) {
                                    clickable {
                                        developerModeCount++
                                        if (developerModeCount > 8) {
                                            onEnableDeveloperMode()
                                        }
                                    }
                                } else {
                                    this
                                }
                            },
                        text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (uiState.developerMode) {
                    developerModeOptions(uiState, transformationSpec)
                }
            }
        }
    }
}

private fun TransformingLazyColumnScope.developerModeOptions(
    uiState: SettingsUiState.Success,
    transformationSpec: TransformationSpec,
) {
    val authUser = uiState.authUser

    item {
        ListSubHeader(
            modifier = Modifier
                .fillMaxWidth()
                .transformedHeight(this, transformationSpec),
            transformation = SurfaceTransformation(transformationSpec),
        ) {
            Text(
                text = "Developer Mode",
            )
        }
    }

    if (authUser != null) {
        item {
            Text(
                modifier = bodyTextModifier(transformationSpec),
                style = MaterialTheme.typography.labelSmall,
                text = "Email: ${authUser.email}"
            )
        }
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun SettingsListViewPreview() {
    ConfettiPreviewScaffold {
        SettingsListView(
            conferenceCleared = {},
            onSignIn = { },
            onSignOut = { },
            uiState = SettingsUiState.Success(),
            onRefreshClick = {},
            onEnableDeveloperMode = {},
            updatePreferences = {}
        )
    }
}

@WearPreviewLargeRound
@WearPreviewSmallRound
@ScrollingPreview(modes = [ScrollMode.END, ScrollMode.LONG])
@Composable
fun SettingsListViewLongPreview() {
    ConfettiPreviewScaffold {
        SettingsListView(
            conferenceCleared = {},
            onSignIn = { },
            onSignOut = { },
            uiState = SettingsUiState.Success(),
            onRefreshClick = {},
            onEnableDeveloperMode = {},
            updatePreferences = {}
        )
    }
}


/** Paired with a phone that chose the conference and shares its sign-in: both are managed there. */
@WearPreviewDevices
@Composable
fun SettingsListViewManagedByPhonePreview() {
    ConfettiPreviewScaffold {
        SettingsListView(
            conferenceCleared = {},
            onSignIn = { },
            onSignOut = { },
            uiState = SettingsUiState.Success(
                authUser = object : dev.johnoreilly.confetti.auth.User {
                    override val name = "John Doe"
                    override val email = "john.doe@example.com"
                    override val photoUrl = null
                    override val uid = "123"
                    override suspend fun token(forceRefresh: Boolean) = null
                },
                conferenceSetOnPhone = true,
                signedInOnPhone = true,
            ),
            onRefreshClick = {},
            onEnableDeveloperMode = {},
            updatePreferences = {}
        )
    }
}
