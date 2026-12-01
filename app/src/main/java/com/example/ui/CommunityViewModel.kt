package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppSettingsDoc
import com.example.data.ChatMessageDoc
import com.example.data.FirebaseCommunityRepository
import com.example.data.LicenseKeyDoc
import com.example.data.TelegramSecretDoc
import com.example.data.UserAccountDoc
import com.example.data.VipTipDoc
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CommunityUiState(
    val isProfileLoading: Boolean = true,
    val currentUser: UserAccountDoc? = null,
    val settings: AppSettingsDoc = AppSettingsDoc(),
    val telegramSecret: TelegramSecretDoc = TelegramSecretDoc(),
    val vipTips: List<VipTipDoc> = emptyList(),
    val chatMessages: List<ChatMessageDoc> = emptyList(),
    val adminUsers: List<UserAccountDoc> = emptyList(),
    val adminKeys: List<LicenseKeyDoc> = emptyList(),
    val isBusy: Boolean = false,
    val isPublishingTip: Boolean = false,
    val statusError: String? = null
) {
    val isAdmin: Boolean get() = currentUser?.isAdminRole == true
    val isBlocked: Boolean get() = currentUser?.isBlockedAccount == true
    val hasActiveLicense: Boolean get() = currentUser?.hasActiveLicense() == true
    val telegramConfigured: Boolean get() = telegramSecret.isConfigured
    val isLockedByLicense: Boolean
        get() = !isProfileLoading && !hasActiveLicense
}

/**
 * Authenticated per-user ViewModel keyed by currentUserId.
 * Instantiated ONLY inside key(uid) after Google Sign-In succeeds.
 */
class CommunityViewModel(
    private val repository: FirebaseCommunityRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(CommunityUiState())
    val uiState: StateFlow<CommunityUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var licensedStreamsJob: Job? = null
    private var adminStreamsJob: Job? = null

    init {
        bootstrapSession()
    }

    fun bootstrapSession() {
        val firebaseUser = Firebase.auth.currentUser
        if (firebaseUser == null || firebaseUser.uid != currentUserId) {
            _uiState.update { it.copy(isProfileLoading = false) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isProfileLoading = true, statusError = null) }
            val ensured = repository.ensureUserProfile(firebaseUser)
            ensured.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isProfileLoading = false,
                        statusError = err.localizedMessage ?: "Erro ao sincronizar perfil Firebase."
                    )
                }
            }
            startCoreListeners()
        }
    }

    private fun startCoreListeners() {
        // 1. Real-time user profile & license state listener
        viewModelScope.launch {
            repository.observeCurrentUser(currentUserId)
                .catch { error ->
                    val fsErr = FirebaseCommunityRepository.unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    val root = fsErr ?: error
                    Log.w(TAG, "User profile stream error", root)
                    _uiState.update {
                        it.copy(
                            isProfileLoading = false,
                            statusError = root.localizedMessage ?: "Erro ao observar licença."
                        )
                    }
                }
                .collect { userDoc ->
                    _uiState.update {
                        it.copy(
                            isProfileLoading = false,
                            currentUser = userDoc,
                            statusError = null
                        )
                    }
                    syncRoleScopedListeners(userDoc)
                }
        }

        // 2. Real-time global app settings listener (public telegram link, announcement, chat toggle)
        viewModelScope.launch {
            repository.observeGlobalSettings()
                .catch { error ->
                    val fsErr = FirebaseCommunityRepository.unwrapFirestoreError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Global settings stream error", fsErr ?: error)
                }
                .collect { settingsDoc ->
                    _uiState.update { it.copy(settings = settingsDoc) }
                }
        }
    }

    private fun syncRoleScopedListeners(userDoc: UserAccountDoc?) {
        val licensed = userDoc?.hasActiveLicense() == true
        val admin = userDoc?.isAdminRole == true

        if (licensed) {
            if (licensedStreamsJob?.isActive != true) {
                licensedStreamsJob = viewModelScope.launch {
                    launch {
                        repository.observeVipTips()
                            .catch { error ->
                                val fsErr = FirebaseCommunityRepository.unwrapFirestoreError(error)
                                if (fsErr == null && error is CancellationException) throw error
                                Log.w(TAG, "VIP tips stream error", fsErr ?: error)
                            }
                            .collect { tips ->
                                _uiState.update { it.copy(vipTips = tips) }
                            }
                    }
                    launch {
                        repository.observeChatMessages()
                            .catch { error ->
                                val fsErr = FirebaseCommunityRepository.unwrapFirestoreError(error)
                                if (fsErr == null && error is CancellationException) throw error
                                Log.w(TAG, "VIP chat stream error", fsErr ?: error)
                            }
                            .collect { msgs ->
                                _uiState.update { it.copy(chatMessages = msgs) }
                            }
                    }
                }
            }
        } else {
            licensedStreamsJob?.cancel()
            licensedStreamsJob = null
            _uiState.update { it.copy(vipTips = emptyList(), chatMessages = emptyList()) }
        }

        if (admin) {
            if (adminStreamsJob?.isActive != true) {
                adminStreamsJob = viewModelScope.launch {
                    launch {
                        repository.observeAllUsers()
                            .catch { error ->
                                val fsErr = FirebaseCommunityRepository.unwrapFirestoreError(error)
                                if (fsErr == null && error is CancellationException) throw error
                                Log.w(TAG, "Admin users stream error", fsErr ?: error)
                            }
                            .collect { users ->
                                _uiState.update { it.copy(adminUsers = users) }
                            }
                    }
                    launch {
                        repository.observeAllLicenseKeys()
                            .catch { error ->
                                val fsErr = FirebaseCommunityRepository.unwrapFirestoreError(error)
                                if (fsErr == null && error is CancellationException) throw error
                                Log.w(TAG, "Admin keys stream error", fsErr ?: error)
                            }
                            .collect { keys ->
                                _uiState.update { it.copy(adminKeys = keys) }
                            }
                    }
                    launch {
                        repository.observeTelegramSecret()
                            .catch { error ->
                                val fsErr = FirebaseCommunityRepository.unwrapFirestoreError(error)
                                if (fsErr == null && error is CancellationException) throw error
                                Log.w(TAG, "Admin Telegram secret stream error", fsErr ?: error)
                            }
                            .collect { secret ->
                                _uiState.update { it.copy(telegramSecret = secret) }
                            }
                    }
                }
            }
        } else {
            adminStreamsJob?.cancel()
            adminStreamsJob = null
            _uiState.update {
                it.copy(
                    adminUsers = emptyList(),
                    adminKeys = emptyList(),
                    telegramSecret = TelegramSecretDoc()
                )
            }
        }
    }

    fun redeemLicenseKey(code: String, isEn: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusError = null) }
            val result = repository.redeemLicenseKey(code)
            _uiState.update { it.copy(isBusy = false) }
            result.onSuccess { days ->
                val msg = if (isEn) "License activated (+${days}d)!" else "Licença ativada com sucesso (+${days} dias)!"
                _messages.tryEmit(msg)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: if (isEn) "Invalid license key." else "Código de licença inválido."
                _uiState.update { it.copy(statusError = msg) }
                _messages.tryEmit(msg)
            }
        }
    }

    fun sendChatMessage(message: String, isEn: Boolean = false) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val result = repository.sendChatMessage(
                authorName = user.displayName,
                isAdmin = user.isAdminRole,
                rawMessage = message
            )
            result.onFailure { err ->
                _messages.tryEmit(
                    err.localizedMessage ?: if (isEn) "Failed to send message." else "Erro ao enviar mensagem."
                )
            }
        }
    }

    fun adminUpdateUserLicense(targetUid: String, operation: String, days: Int = 30, isEn: Boolean = false) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            val result = repository.adminUpdateUserLicense(targetUid, operation, days)
            result.onSuccess {
                _messages.tryEmit(if (isEn) "User license updated!" else "Licença do utilizador atualizada!")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Erro ao atualizar licença.")
            }
        }
    }

    fun adminGenerateKey(days: Int, planLabel: String, isEn: Boolean = false) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            val result = repository.adminGenerateLicenseKey(days, planLabel)
            result.onSuccess { code ->
                _messages.tryEmit(if (isEn) "Key generated: $code" else "Código gerado: $code")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Erro ao gerar código.")
            }
        }
    }

    fun adminPublishTip(
        sport: String,
        title: String,
        selectionsText: String,
        combinedOdd: Double,
        confidenceLabel: String,
        note: String,
        sendToTelegram: Boolean,
        isEn: Boolean = false
    ) {
        val st = _uiState.value
        val user = st.currentUser
        if (!st.isAdmin || user == null) {
            _messages.tryEmit(if (isEn) "Admin access required." else "Acesso Admin necessário para publicar Tips VIP.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isPublishingTip = true) }
            val result = repository.adminPublishVipTip(
                authorName = user.displayName,
                sport = sport,
                title = title,
                selectionsText = selectionsText,
                combinedOdd = combinedOdd,
                confidenceLabel = confidenceLabel,
                note = note,
                sendToTelegram = sendToTelegram,
                telegramSecret = st.telegramSecret,
                publicChannelUrl = st.settings.telegramJoinUrl
            )
            _uiState.update { it.copy(isPublishingTip = false) }
            result.onSuccess { outcome ->
                val msg = when {
                    sendToTelegram && outcome.telegramSent ->
                        if (isEn) "Published to VIP apps + Telegram Channel!" else "Tip publicada nas apps VIP + Canal Telegram!"
                    sendToTelegram && !outcome.telegramSent ->
                        if (isEn) "Published to VIP apps (Telegram: ${outcome.telegramError})" else "Publicada na app VIP (Telegram: ${outcome.telegramError})"
                    else ->
                        if (isEn) "Official VIP Tip published!" else "Tip Oficial VIP publicada em tempo real!"
                }
                _messages.tryEmit(msg)
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Erro ao publicar Tip.")
            }
        }
    }

    fun adminUpdateTipStatus(tipId: String, status: String) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            repository.adminUpdateTipStatus(tipId, status).onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Erro.")
            }
        }
    }

    fun adminDeleteTip(tipId: String) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            repository.adminDeleteTip(tipId).onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Erro.")
            }
        }
    }

    fun adminDeleteChat(msgId: String) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            repository.adminDeleteChatMessage(msgId).onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Erro.")
            }
        }
    }

    fun adminSaveSettings(settings: AppSettingsDoc, isEn: Boolean = false) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            repository.adminSaveGlobalSettings(settings)
                .onSuccess {
                    _messages.tryEmit(if (isEn) "Global controls synced to all apps!" else "Controlo global sincronizado em todas as apps!")
                }
                .onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Erro ao guardar definições.")
                }
        }
    }

    fun adminSaveTelegramSecret(botToken: String, channelId: String, isEn: Boolean = false) {
        if (!_uiState.value.isAdmin) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = repository.adminSaveTelegramSecret(botToken, channelId)
            _uiState.update { it.copy(isBusy = false) }
            result.onSuccess { verify ->
                val msg = if (verify.sent) {
                    if (isEn) "Telegram Bot saved (${verify.error})!" else "Bot Telegram validado e guardado (${verify.error})!"
                } else {
                    if (isEn) "Saved, but Bot check failed: ${verify.error}" else "Guardado, mas teste do Bot falhou: ${verify.error}"
                }
                _messages.tryEmit(msg)
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Erro ao guardar Bot Telegram.")
            }
        }
    }

    fun detachListenersBeforeSignOut() {
        licensedStreamsJob?.cancel()
        licensedStreamsJob = null
        adminStreamsJob?.cancel()
        adminStreamsJob = null
    }

    override fun onCleared() {
        super.onCleared()
        detachListenersBeforeSignOut()
    }

    private companion object {
        const val TAG = "CommunityVM"
    }
}
