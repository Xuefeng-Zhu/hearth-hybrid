package com.frankzhu.hearthhybrid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frankzhu.hearthhybrid.ai.OnDeviceStatus
import com.frankzhu.hearthhybrid.ui.HearthUiState
import com.frankzhu.hearthhybrid.ui.WeatherLocationMode
import com.frankzhu.hearthhybrid.ui.components.HearthIcons
import com.frankzhu.hearthhybrid.ui.theme.HearthTheme

@Composable
fun SettingsScreen(
    state: HearthUiState,
    onToggleKeepOnDevice: (Boolean) -> Unit,
    onSelectWeatherMode: (WeatherLocationMode) -> Unit,
    onSaveWeatherCity: (String) -> Unit,
    onToggleShowEmail: (Boolean) -> Unit,
) {
    val colors = HearthTheme.colors
    var cityInput by rememberSaveable { mutableStateOf(state.weatherCityLabel) }

    LaunchedEffect(state.weatherCityLabel) {
        if (cityInput.isBlank() && state.weatherCityLabel.isNotBlank()) {
            cityInput = state.weatherCityLabel
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "settings_intro") {
            Column(
                modifier = Modifier.padding(bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Settings",
                    fontFamily = FontFamily.Serif,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.text,
                )
                Text(
                    text = "Configure hybrid routing, weather location, and workspace preferences on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            }
        }

        // 1. Routing
        item(key = "settings_routing") {
            SettingsCard(
                icon = HearthIcons.Route,
                title = "Routing",
            ) {
                SettingsOptionRow(
                    label = "Smart hybrid",
                    selected = !state.keepOnDevice,
                    onClick = { onToggleKeepOnDevice(false) },
                )
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                SettingsOptionRow(
                    label = "Keep on device",
                    selected = state.keepOnDevice,
                    onClick = { onToggleKeepOnDevice(true) },
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (state.keepOnDevice) {
                        "Runs every prompt strictly on this device and disables cloud tools."
                    } else {
                        "Private low-complexity notes stay on device; complex private prompts are redacted locally before cloud inference."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            }
        }

        // 2. On-device AI
        item(key = "settings_on_device_ai") {
            val statusLabel = when (state.onDeviceStatus) {
                OnDeviceStatus.AVAILABLE -> "Ready on device"
                OnDeviceStatus.DOWNLOADABLE -> "Download available"
                OnDeviceStatus.DOWNLOADING -> state.downloadProgressLabel ?: "Downloading…"
                OnDeviceStatus.UNAVAILABLE -> "Unavailable"
                OnDeviceStatus.UNKNOWN -> "Checking…"
            }
            val statusDot = when (state.onDeviceStatus) {
                OnDeviceStatus.AVAILABLE -> colors.badgeDeviceFg
                OnDeviceStatus.DOWNLOADING -> colors.badgeCloudFg
                OnDeviceStatus.DOWNLOADABLE, OnDeviceStatus.UNAVAILABLE -> colors.badgeRedactedFg
                OnDeviceStatus.UNKNOWN -> colors.muted
            }

            SettingsCard(
                icon = HearthIcons.Sparkle,
                title = "On-device AI",
            ) {
                SettingsReadOnlyRow(
                    label = "Gemini Nano",
                    value = statusLabel,
                    dotColor = statusDot,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Without an on-device model, Hearth uses the cloud and redacts private details first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            }
        }

        // 3. Sprite sync
        item(key = "settings_sprite_sync") {
            val spriteConnected = state.isOnline && state.spriteError == null
            val spriteStatusLabel = when {
                state.isLoadingSprite -> "Checking…"
                spriteConnected -> "Connected"
                else -> "Offline / Local"
            }
            val spriteDot = when {
                state.isLoadingSprite -> colors.muted
                spriteConnected -> colors.badgeDeviceFg
                else -> colors.muted
            }

            SettingsCard(
                icon = HearthIcons.Cloud,
                title = "Sprite sync",
            ) {
                SettingsReadOnlyRow(
                    label = "Backend connection",
                    value = spriteStatusLabel,
                    dotColor = spriteDot,
                )
                if (!state.spriteDeviceLabel.isNullOrBlank()) {
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    SettingsReadOnlyRow(
                        label = "Registered device",
                        value = state.spriteDeviceLabel,
                        dotColor = null,
                    )
                }
            }
        }

        // 4. Weather location
        item(key = "settings_weather_location") {
            SettingsCard(
                icon = HearthIcons.Sun,
                title = "Weather location",
            ) {
                SettingsOptionRow(
                    label = "Use my location",
                    selected = state.weatherMode == WeatherLocationMode.LOCATION,
                    onClick = { onSelectWeatherMode(WeatherLocationMode.LOCATION) },
                )
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                SettingsOptionRow(
                    label = "City",
                    selected = state.weatherMode == WeatherLocationMode.CITY,
                    onClick = { onSelectWeatherMode(WeatherLocationMode.CITY) },
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "e.g. Seattle or London",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.muted,
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.text),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.fieldSurface,
                            unfocusedContainerColor = colors.fieldSurface,
                            focusedBorderColor = colors.focus,
                            unfocusedBorderColor = colors.fieldBorder,
                            cursorColor = colors.accent,
                        ),
                    )
                    Button(
                        onClick = { onSaveWeatherCity(cityInput) },
                        enabled = !state.isGeocodingCity,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentFill,
                            contentColor = colors.onSolid,
                        ),
                    ) {
                        if (state.isGeocodingCity) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.8.dp,
                                color = colors.onSolid,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = if (state.isGeocodingCity) "Saving…" else "Save",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                if (state.weatherGeocodeError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.weatherGeocodeError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.dangerFg,
                    )
                } else if (state.weatherMode == WeatherLocationMode.CITY && state.weatherCityLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.weatherCityLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.badgeDeviceFg,
                    )
                }
            }
        }

        // 5. Email
        item(key = "settings_email") {
            SettingsCard(
                icon = HearthIcons.Mail,
                title = "Email",
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleShowEmail(!state.showEmail) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Show Inbox and email drafts",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.text,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = state.showEmail,
                        onCheckedChange = onToggleShowEmail,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onSolid,
                            checkedTrackColor = colors.accentFill,
                            uncheckedThumbColor = colors.paper,
                            uncheckedTrackColor = colors.controlBorder,
                            uncheckedBorderColor = colors.fieldBorder,
                        ),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "This only hides email in this app. The server setting is unchanged.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = HearthTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.paper,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Surface(
                    color = colors.accentLight,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.text,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = HearthTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.accent,
                unselectedColor = colors.muted,
            ),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.selectionText else colors.text,
        )
    }
}

@Composable
private fun SettingsReadOnlyRow(
    label: String,
    value: String,
    dotColor: Color?,
) {
    val colors = HearthTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.secondaryText,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(dotColor, CircleShape),
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = dotColor ?: colors.text,
            )
        }
    }
}
