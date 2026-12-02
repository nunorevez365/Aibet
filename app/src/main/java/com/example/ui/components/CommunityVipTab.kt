package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppSettingsDoc
import com.example.data.ChatMessageDoc
import com.example.data.VipTipDoc
import com.example.quant.SportMode
import com.example.ui.CommunityUiState
import com.example.ui.LocalAppStrings
import com.example.ui.QuantFormatters
import com.example.ui.theme.MonoFontFamily
import com.example.ui.tr
import kotlinx.coroutines.delay

@Composable
fun CommunityVipTab(
    state: CommunityUiState,
    onSignOut: () -> Unit,
    onRedeemKey: (String) -> Unit,
    onRefresh: () -> Unit,
    onSendChat: (String) -> Unit,
    onAdminUpdateLicense: (String, String, Int) -> Unit,
    onAdminGenerateKey: (Int, String) -> Unit,
    onAdminPublishTip: (String, String, String, Double, String, String, Boolean) -> Unit,
    onAdminUpdateTipStatus: (String, String) -> Unit,
    onAdminDeleteTip: (String) -> Unit,
    onAdminDeleteChat: (String) -> Unit,
    onAdminSaveSettings: (AppSettingsDoc) -> Unit,
    onAdminSaveTelegramSecret: (String, String) -> Unit
) {
    val s = LocalAppStrings.current
    var subTab by rememberSaveable { mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("vip_community_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "vip_header") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.vipHeaderTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = s.vipHeaderSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("vip_refresh_button")
                        ) {
                            if (state.isBusy || state.isProfileLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = s.refreshStatus,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VipSubTabChip(
                            label = s.subTabFeed,
                            selected = subTab == 0,
                            testTag = "vip_subtab_feed",
                            onClick = { subTab = 0 },
                            modifier = Modifier.weight(1f)
                        )
                        VipSubTabChip(
                            label = s.subTabAccount,
                            selected = subTab == 1,
                            testTag = "vip_subtab_account",
                            onClick = { subTab = 1 },
                            modifier = Modifier.weight(1f)
                        )
                        if (state.isAdmin) {
                            VipSubTabChip(
                                label = s.subTabAdmin,
                                selected = subTab == 2,
                                testTag = "vip_subtab_admin",
                                onClick = { subTab = 2 },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (!state.statusError.isNullOrBlank()) {
            item(key = "vip_error_banner") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = state.statusError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        when {
            subTab == 2 && state.isAdmin -> {
                item(key = "admin_panel_section") {
                    AdminControlSection(
                        state = state,
                        onUpdateLicense = onAdminUpdateLicense,
                        onGenerateKey = onAdminGenerateKey,
                        onPublishTip = onAdminPublishTip,
                        onSaveSettings = onAdminSaveSettings,
                        onSaveTelegramSecret = onAdminSaveTelegramSecret
                    )
                }
            }
            subTab == 1 -> {
                item(key = "account_and_license_section") {
                    AccountAndLicenseSection(
                        state = state,
                        onSignOut = onSignOut,
                        onRedeemKey = onRedeemKey
                    )
                }
            }
            else -> {
                item(key = "vip_tips_header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Campaign,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${s.officialTipsTitle} (${state.vipTips.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                if (state.vipTips.isEmpty()) {
                    item(key = "vip_tips_empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = s.noTipsYet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(state.vipTips, key = { "tip_${it.id}" }) { tip ->
                        VipOfficialTipCard(
                            tip = tip,
                            isAdmin = state.isAdmin,
                            onUpdateStatus = { newStatus -> onAdminUpdateTipStatus(tip.id, newStatus) },
                            onDelete = { onAdminDeleteTip(tip.id) }
                        )
                    }
                }

                item(key = "vip_chat_card") {
                    VipChatSectionCard(
                        messages = state.chatMessages,
                        chatEnabled = state.settings.chatEnabled,
                        canSend = state.hasActiveLicense && (state.settings.chatEnabled || state.isAdmin),
                        isAdmin = state.isAdmin,
                        onSend = onSendChat,
                        onDeleteMessage = onAdminDeleteChat
                    )
                }
            }
        }
    }
}

fun openExternalContactOrLink(context: Context, raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return false
    val resolvedUrl = when {
        trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true) -> trimmed
        trimmed.startsWith("wa.me/", ignoreCase = true) || trimmed.startsWith("chat.whatsapp.com/", ignoreCase = true) || trimmed.startsWith("t.me/", ignoreCase = true) -> "https://$trimmed"
        trimmed.startsWith("@") && trimmed.length > 2 -> "https://t.me/${trimmed.removePrefix("@")}"
        trimmed.contains("@") && trimmed.contains(".") && !trimmed.contains(" ") -> "mailto:$trimmed"
        else -> {
            val digits = trimmed.filter { it.isDigit() }
            if (digits.length >= 9) "https://wa.me/$digits" else ""
        }
    }
    if (resolvedUrl.isBlank()) return false
    return runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(resolvedUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    }.getOrDefault(false)
}

fun resolveCommunityGroupLabel(url: String, isEn: Boolean): String {
    val lower = url.lowercase()
    return when {
        lower.contains("whatsapp") || lower.contains("wa.me") ->
            if (isEn) "Join WhatsApp Group" else "Entrar no Grupo WhatsApp"
        lower.contains("t.me") || lower.contains("telegram") ->
            if (isEn) "Open Telegram Channel" else "Abrir Canal Telegram"
        else ->
            if (isEn) "Open Community Group" else "Abrir Grupo da Comunidade"
    }
}

@Composable
fun GlobalAnnouncementCard(
    text: String,
    supportContact: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val hasAnnouncement = text.isNotBlank()
    val hasSupport = supportContact.isNotBlank()
    if (!hasAnnouncement && !hasSupport) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("global_announcement_banner"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hasAnnouncement) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Campaign,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
            if (hasSupport) {
                Surface(
                    onClick = {
                        if (!openExternalContactOrLink(context, supportContact)) {
                            clipboard.setText(AnnotatedString(supportContact))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("topbar_private_chat_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tr(
                                    "Chat Privado • Pedir Código / Suporte",
                                    "Private Chat • Request Code / Support"
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = tr("Abrir chat privado", "Open private chat"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VipSubTabChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VipOfficialTipCard(
    tip: VipTipDoc,
    isAdmin: Boolean,
    onUpdateStatus: (String) -> Unit,
    onDelete: () -> Unit
) {
    val s = LocalAppStrings.current
    val clipboard = LocalClipboardManager.current
    val whatsAppPublisher = LocalWhatsAppTipPublisher.current
    var copiedTip by remember(tip.id) { mutableStateOf(false) }

    LaunchedEffect(copiedTip) {
        if (copiedTip) {
            delay(2_200L)
            copiedTip = false
        }
    }

    val resolvedSport = remember(tip.sport) {
        val norm = tip.sport.uppercase()
        when {
            norm.contains("BASKET") || norm.contains("NBA") -> SportMode.BASKETBALL
            norm.contains("TENNIS") || norm.contains("TÉNIS") -> SportMode.TENNIS
            norm.contains("HOCKEY") || norm.contains("NHL") -> SportMode.HOCKEY
            norm.contains("NFL") || norm.contains("AMERICANO") -> SportMode.AMERICAN_FOOTBALL
            norm.contains("BASEBALL") || norm.contains("MLB") -> SportMode.BASEBALL
            norm.contains("MMA") || norm.contains("UFC") -> SportMode.MMA
            else -> SportMode.FOOTBALL
        }
    }

    val statusColor = when (tip.status.uppercase()) {
        "WON" -> MaterialTheme.colorScheme.primary
        "LOST" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = statusColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "${tip.sport} • ${tip.status}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    if (tip.sentToTelegram) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = s.sentToTelegramBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "@${QuantFormatters.odd(tip.combinedOdd)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = tip.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = tip.selectionsText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (tip.note.isNotBlank()) {
                Text(
                    text = tip.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${tip.confidenceLabel} • ${tip.formattedCreatedAt()}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Community Copy & WhatsApp Share actions (available to all licensed users)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val copyText = buildString {
                            appendLine("🏆 *TIP VIP • ${tip.title}*")
                            appendLine("🏅 ${tip.sport} • Odd @${QuantFormatters.odd(tip.combinedOdd)}")
                            appendLine()
                            appendLine(tip.selectionsText.trim())
                            if (tip.note.isNotBlank()) {
                                appendLine()
                                appendLine("📝 ${tip.note.trim()}")
                            }
                            appendLine()
                            append("⚡ _BetQuant AI Comunidade VIP_")
                        }
                        clipboard.setText(AnnotatedString(copyText))
                        copiedTip = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("vip_tip_copy_${tip.id}"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (copiedTip) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (copiedTip) tr("Copiada!", "Copied!") else tr("Copiar Tip", "Copy Tip"),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (whatsAppPublisher != null) {
                    OutlinedButton(
                        onClick = {
                            whatsAppPublisher(
                                WhatsAppTipDraft(
                                    sport = resolvedSport,
                                    competition = tip.sport,
                                    matchTitle = tip.title,
                                    selectionLabel = tip.selectionsText,
                                    odd = tip.combinedOdd,
                                    stake = 0.0,
                                    gradeLabel = tip.confidenceLabel,
                                    note = tip.note
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("vip_tip_whatsapp_${tip.id}"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "WhatsApp",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isAdmin) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { onUpdateStatus("WON") }) {
                        Text("WON", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { onUpdateStatus("LOST") }) {
                        Text("LOST", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { onUpdateStatus("OPEN") }) {
                        Text("OPEN", color = MaterialTheme.colorScheme.secondary)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete tip",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VipChatSectionCard(
    messages: List<ChatMessageDoc>,
    chatEnabled: Boolean,
    canSend: Boolean,
    isAdmin: Boolean,
    onSend: (String) -> Unit,
    onDeleteMessage: (String) -> Unit
) {
    val s = LocalAppStrings.current
    var draft by rememberSaveable { mutableStateOf("") }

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
                Icon(
                    imageVector = Icons.Filled.Forum,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "${s.communityChatTitle} (${messages.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (!chatEnabled && !isAdmin) {
                Text(
                    text = s.chatReadOnlyNotice,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            messages.takeLast(25).forEach { msg ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = if (msg.isAdminAuthor) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = msg.authorName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (msg.isAdminAuthor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                )
                                if (msg.isAdminAuthor) {
                                    Text(
                                        text = s.adminBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                text = msg.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (isAdmin) {
                            IconButton(
                                onClick = { onDeleteMessage(msg.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete message",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (canSend) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text(s.chatInputHint, style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vip_chat_input")
                    )
                    Button(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSend(draft)
                                draft = ""
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("vip_chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = s.sendButton,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AccountAndLicenseSection(
    state: CommunityUiState,
    onSignOut: () -> Unit,
    onRedeemKey: (String) -> Unit
) {
    val s = LocalAppStrings.current
    var keyCode by rememberSaveable { mutableStateOf("") }
    val user = state.currentUser

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(
                1.dp,
                if (state.hasActiveLicense) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            ),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (state.isAdmin) Icons.Filled.AdminPanelSettings else Icons.Filled.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = user?.displayName.orEmpty().ifBlank { "Google Account" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = user?.email.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (state.hasActiveLicense) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = when {
                                state.isAdmin -> s.adminBadge
                                state.isBlocked -> s.accountBlockedBadge
                                state.hasActiveLicense -> s.licenseActiveBadge
                                else -> s.licenseExpiredBadge
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (state.hasActiveLicense) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = s.cloudConnectedBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (user != null && !user.isAdminRole) {
                    Text(
                        text = when {
                            user.isBlockedAccount -> s.accountBlockedBadge
                            user.hasActiveLicense() ->
                                "${String.format(s.daysRemainingFormat, user.daysRemaining())} • ${s.expiresAtLabel}: ${user.formattedExpiryUtc()}"
                            else -> s.licenseExpiredBadge
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = MonoFontFamily,
                        color = if (user.hasActiveLicense()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Text(
                    text = s.redeemKeyTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = keyCode,
                        onValueChange = { keyCode = it.uppercase() },
                        placeholder = { Text(s.redeemKeyHint) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vip_redeem_key_input")
                    )
                    Button(
                        onClick = {
                            if (keyCode.isNotBlank()) {
                                onRedeemKey(keyCode)
                                keyCode = ""
                            }
                        },
                        enabled = !state.isBusy && keyCode.isNotBlank(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("vip_redeem_key_button")
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(s.redeemKeyButton, maxLines = 1)
                    }
                }

                val accountContext = LocalContext.current
                val accountClipboard = LocalClipboardManager.current
                val isEnAccount = s.language == com.example.ui.AppLanguage.EN
                val supportUrl = state.settings.supportContact.trim()
                val groupUrl = state.settings.telegramJoinUrl.trim()

                if (supportUrl.isNotBlank() || groupUrl.isNotBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    if (supportUrl.isNotBlank()) {
                        Button(
                            onClick = {
                                if (!openExternalContactOrLink(accountContext, supportUrl)) {
                                    accountClipboard.setText(AnnotatedString(supportUrl))
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("account_private_chat_button")
                        ) {
                            Icon(Icons.Filled.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tr("Falar no Chat Privado (Pedir Código)", "Open Private Chat (Get Code)"),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (groupUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                if (!openExternalContactOrLink(accountContext, groupUrl)) {
                                    accountClipboard.setText(AnnotatedString(groupUrl))
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("account_group_link_button")
                        ) {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = resolveCommunityGroupLabel(groupUrl, isEnAccount),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("vip_logout_button")
                ) {
                    Text(s.logoutButton)
                }
            }
        }
    }
}

@Composable
fun LicenseLockOverlay(
    state: CommunityUiState,
    onSignOut: () -> Unit,
    onRedeemKey: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val s = LocalAppStrings.current
    val isEn = s.language == com.example.ui.AppLanguage.EN
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val groupUrl = state.settings.telegramJoinUrl.trim()
    val supportUrl = state.settings.supportContact.trim()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(44.dp)
        )
        Text(
            text = s.licenseLockedTitle,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = s.licenseLockedSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!state.statusError.isNullOrBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    text = state.statusError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        AccountAndLicenseSection(
            state = state,
            onSignOut = onSignOut,
            onRedeemKey = onRedeemKey
        )

        if (supportUrl.isNotBlank()) {
            Button(
                onClick = {
                    if (!openExternalContactOrLink(context, supportUrl)) {
                        clipboard.setText(AnnotatedString(supportUrl))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("license_private_chat_button")
            ) {
                Icon(Icons.Filled.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tr("Falar Privado no WhatsApp • Pedir Código", "Private WhatsApp Chat • Request Code"),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (groupUrl.isNotBlank()) {
            Button(
                onClick = {
                    if (!openExternalContactOrLink(context, groupUrl)) {
                        clipboard.setText(AnnotatedString(groupUrl))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("license_open_telegram_button")
            ) {
                Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = resolveCommunityGroupLabel(groupUrl, isEn),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OutlinedButton(
            onClick = onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("license_refresh_button")
        ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(s.refreshStatus)
        }
    }
}
