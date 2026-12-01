package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppSettingsDoc
import com.example.ui.CommunityUiState
import com.example.ui.LocalAppStrings
import com.example.ui.theme.MonoFontFamily

@Composable
fun AdminControlSection(
    state: CommunityUiState,
    onUpdateLicense: (String, String, Int) -> Unit,
    onGenerateKey: (Int, String) -> Unit,
    onPublishTip: (String, String, String, Double, String, String, Boolean) -> Unit,
    onSaveSettings: (AppSettingsDoc) -> Unit,
    onSaveTelegramSecret: (String, String) -> Unit
) {
    val s = LocalAppStrings.current
    val clipboard = LocalClipboardManager.current

    var tipSport by rememberSaveable { mutableStateOf("FOOTBALL") }
    var tipTitle by rememberSaveable { mutableStateOf("") }
    var tipOdd by rememberSaveable { mutableStateOf("1.85") }
    var tipConf by rememberSaveable { mutableStateOf("Grau A+") }
    var tipSelections by rememberSaveable { mutableStateOf("") }
    var tipNote by rememberSaveable { mutableStateOf("") }
    var alsoTelegram by rememberSaveable { mutableStateOf(true) }

    var botToken by rememberSaveable(state.telegramSecret.botToken) {
        mutableStateOf(state.telegramSecret.botToken)
    }
    var channelId by rememberSaveable(state.telegramSecret.channelId) {
        mutableStateOf(state.telegramSecret.channelId)
    }

    var announcement by rememberSaveable(state.settings.globalAnnouncement) {
        mutableStateOf(state.settings.globalAnnouncement)
    }
    var chatEnabled by rememberSaveable(state.settings.chatEnabled) {
        mutableStateOf(state.settings.chatEnabled)
    }
    var tgJoinUrl by rememberSaveable(state.settings.telegramJoinUrl) {
        mutableStateOf(state.settings.telegramJoinUrl)
    }
    var supportContact by rememberSaveable(state.settings.supportContact) {
        mutableStateOf(state.settings.supportContact)
    }
    var copiedKeyCode by rememberSaveable { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Publish Official VIP Tip + Telegram Channel
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(s.adminPublishTipTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                OutlinedTextField(
                    value = tipTitle,
                    onValueChange = { tipTitle = it },
                    label = { Text(s.tipTitleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = tipSport,
                        onValueChange = { tipSport = it.uppercase() },
                        label = { Text(s.tipSportLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tipOdd,
                        onValueChange = { tipOdd = it },
                        label = { Text(s.tipOddLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                    OutlinedTextField(
                        value = tipConf,
                        onValueChange = { tipConf = it },
                        label = { Text(s.tipConfidenceLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                }
                OutlinedTextField(
                    value = tipSelections,
                    onValueChange = { tipSelections = it },
                    label = { Text(s.tipSelectionsLabel) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tipNote,
                    onValueChange = { tipNote = it },
                    label = { Text(s.tipNoteLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = alsoTelegram, onCheckedChange = { alsoTelegram = it })
                    Text(
                        text = s.alsoPostTelegramLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Button(
                    onClick = {
                        val oddVal = tipOdd.replace(',', '.').toDoubleOrNull() ?: 1.50
                        if (tipTitle.isNotBlank() && tipSelections.isNotBlank()) {
                            onPublishTip(tipSport, tipTitle, tipSelections, oddVal, tipConf, tipNote, alsoTelegram)
                            tipTitle = ""
                            tipSelections = ""
                            tipNote = ""
                        }
                    },
                    enabled = !state.isPublishingTip && tipTitle.isNotBlank() && tipSelections.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_publish_tip_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(s.publishTipButton, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2. Admin-Only Telegram Bot Configuration (stored in /admin_secrets/telegram)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(
                1.dp,
                if (state.telegramConfigured) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
            ),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    Column {
                        Text(s.adminTelegramConfigTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (state.telegramConfigured) s.adminTelegramConfigured else s.adminTelegramNotConfigured,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.telegramConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedTextField(
                    value = botToken,
                    onValueChange = { botToken = it },
                    label = { Text(s.telegramBotTokenLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_telegram_bot_token_input")
                )
                OutlinedTextField(
                    value = channelId,
                    onValueChange = { channelId = it },
                    label = { Text(s.telegramChannelIdLabel) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_telegram_channel_id_input")
                )
                Button(
                    onClick = { onSaveTelegramSecret(botToken, channelId) },
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_save_telegram_button")
                ) {
                    Text(s.saveTelegramBotButton, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 3. License Key Generator (sellable codes)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Text(s.adminKeysTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(7 to "7D", 30 to "30D", 90 to "90D", 365 to "1A").forEach { (days, tag) ->
                        OutlinedButton(
                            onClick = { onGenerateKey(days, "VIP $tag") },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_gen_key_${days}d")
                        ) {
                            Text("+$tag", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                state.adminKeys.take(12).forEach { key ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = key.code,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = if (key.redeemed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (key.redeemed) {
                                        "${key.durationDays}d • Usado por ${key.redeemedByEmail.orEmpty()}"
                                    } else {
                                        "${key.durationDays}d • Disponível"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!key.redeemed) {
                                TextButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(key.code))
                                        copiedKeyCode = key.code
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (copiedKeyCode == key.code) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                        contentDescription = s.copyCode,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (copiedKeyCode == key.code) s.copied else s.copyCode)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Users & License Expiry Manager
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.People, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("${s.adminUsersTitle} (${state.adminUsers.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                state.adminUsers.forEach { user ->
                    val activeLic = user.hasActiveLicense()
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${user.displayName} (${user.email})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            user.isAdminRole -> "ADMIN • Ilimitado"
                                            user.isBlockedAccount -> "BLOQUEADO"
                                            activeLic -> "Ativo • ${user.daysRemaining()}d (${user.formattedExpiryUtc()})"
                                            else -> "Sem licença ativa"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        color = when {
                                            user.isBlockedAccount -> MaterialTheme.colorScheme.error
                                            activeLic -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                if (user.isAdminRole) {
                                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }

                            if (!user.isAdminRole) {
                                val targetUid = user.uid.ifBlank { user.id }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        onClick = { onUpdateLicense(targetUid, "EXTEND", 7) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text("+7d", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                                    }
                                    Surface(
                                        onClick = { onUpdateLicense(targetUid, "EXTEND", 30) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text("+30d", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                                    }
                                    Surface(
                                        onClick = { onUpdateLicense(targetUid, "EXTEND", 90) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text("+90d", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                                    }
                                    Surface(
                                        onClick = { onUpdateLicense(targetUid, "REVOKE", 0) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer
                                    ) {
                                        Text("Revogar", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                                    }
                                    Surface(
                                        onClick = { onUpdateLicense(targetUid, if (user.isBlockedAccount) "UNBLOCK" else "BLOCK", 0) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            text = if (user.isBlockedAccount) "Ativar" else "Bloquear",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Global App Controls
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    Text(s.adminGlobalControlTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                OutlinedTextField(
                    value = announcement,
                    onValueChange = { announcement = it },
                    label = { Text(s.globalAnnouncementLabel) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.chatEnabledToggle, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = chatEnabled, onCheckedChange = { chatEnabled = it })
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                OutlinedTextField(
                    value = tgJoinUrl,
                    onValueChange = { tgJoinUrl = it },
                    label = { Text(s.telegramJoinUrlLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = supportContact,
                    onValueChange = { supportContact = it },
                    label = { Text(s.supportContactLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onSaveSettings(
                            AppSettingsDoc(
                                globalAnnouncement = announcement,
                                chatEnabled = chatEnabled,
                                telegramJoinUrl = tgJoinUrl,
                                supportContact = supportContact
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_save_settings_button")
                ) {
                    Text(s.saveSettingsButton, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
