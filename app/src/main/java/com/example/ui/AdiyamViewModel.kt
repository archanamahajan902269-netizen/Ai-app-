package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.VoiceManager
import com.example.data.AdiyamRepository
import com.example.data.GeminiAiService
import com.example.data.ImageAspectOption
import com.example.model.AiLanguage
import com.example.model.AiMode
import com.example.model.AttachmentPayload
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.GameDesignSpec
import com.example.model.MessageRole
import com.example.model.MessageType
import com.example.model.ThemePreference
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "AdiyamViewModel"

enum class AppDestination {
    CHAT,
    VOICE,
    STUDIO,
    IMAGE_STUDIO,
    GAMING_ARCHITECT,
    SETTINGS
}

enum class VoicePhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(val bitmap: Bitmap, val prompt: String) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

sealed interface GameBlueprintUiState {
    data object Idle : GameBlueprintUiState
    data object Loading : GameBlueprintUiState
    data class Success(val spec: GameDesignSpec) : GameBlueprintUiState
    data class Error(val message: String) : GameBlueprintUiState
}

data class VoiceTurnPreview(
    val userText: String = "",
    val assistantText: String = ""
)

@OptIn(ExperimentalCoroutinesApi::class)
class AdiyamViewModel(
    private val repository: AdiyamRepository,
    private val aiService: GeminiAiService,
    private val voiceManager: VoiceManager
) : ViewModel() {

    private val _currentDestination = MutableStateFlow(AppDestination.CHAT)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _selectedMode = MutableStateFlow(AiMode.GENERAL)
    val selectedMode: StateFlow<AiMode> = _selectedMode.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(AiLanguage.AUTO)
    val selectedLanguage: StateFlow<AiLanguage> = _selectedLanguage.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<AttachmentPayload?>(null)
    val pendingAttachment: StateFlow<AttachmentPayload?> = _pendingAttachment.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isDictating = MutableStateFlow(false)
    val isDictating: StateFlow<Boolean> = _isDictating.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    // Session-scoped bitmap cache for in-chat generated images (kept out of Firestore 1MB limit)
    private val _inChatBitmaps = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val inChatBitmaps: StateFlow<Map<String, Bitmap>> = _inChatBitmaps.asStateFlow()

    // Voice Mode State
    private val _voicePhase = MutableStateFlow(VoicePhase.IDLE)
    val voicePhase: StateFlow<VoicePhase> = _voicePhase.asStateFlow()

    private val _voicePartialText = MutableStateFlow("")
    val voicePartialText: StateFlow<String> = _voicePartialText.asStateFlow()

    private val _voiceAmplitude = MutableStateFlow(0f)
    val voiceAmplitude: StateFlow<Float> = _voiceAmplitude.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _voiceLastTurn = MutableStateFlow(VoiceTurnPreview())
    val voiceLastTurn: StateFlow<VoiceTurnPreview> = _voiceLastTurn.asStateFlow()

    private val _voiceActive = MutableStateFlow(false)
    val voiceActive: StateFlow<Boolean> = _voiceActive.asStateFlow()

    // Dedicated Image Studio State
    private val _imageGenState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val imageGenState: StateFlow<ImageGenUiState> = _imageGenState.asStateFlow()

    private val _imageHistory = MutableStateFlow<List<Pair<String, Bitmap>>>(emptyList())
    val imageHistory: StateFlow<List<Pair<String, Bitmap>>> = _imageHistory.asStateFlow()

    // Gaming Architect State
    private val _gameBlueprintState = MutableStateFlow<GameBlueprintUiState>(GameBlueprintUiState.Idle)
    val gameBlueprintState: StateFlow<GameBlueprintUiState> = _gameBlueprintState.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var voiceJob: Job? = null

    val userProfile: StateFlow<UserProfile?> = repository.observeProfile()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.e(TAG, "Profile observe error", firestoreError ?: error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    val conversationsState: StateFlow<UiState<List<Conversation>>> = repository.observeConversations()
        .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            emit(UiState.Error(root.message ?: "Failed to load conversations."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val filteredConversations: StateFlow<List<Conversation>> = combine(
        conversationsState,
        _searchQuery
    ) { state, query ->
        val list = (state as? UiState.Success)?.data ?: emptyList()
        if (query.isBlank()) list
        else {
            val q = query.trim().lowercase()
            list.filter {
                it.title.lowercase().contains(q) ||
                    it.lastMessagePreview.lowercase().contains(q) ||
                    it.resolvedMode.title.lowercase().contains(q)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(convId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        emit(UiState.Error(root.message ?: "Failed to load messages."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Success(emptyList())
        )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile()
        }
        viewModelScope.launch {
            userProfile.collect { profile ->
                if (profile != null && _activeConversationId.value == null) {
                    _selectedLanguage.value = profile.resolvedLanguage
                }
            }
        }
    }

    fun navigateTo(destination: AppDestination) {
        if (_currentDestination.value == AppDestination.VOICE && destination != AppDestination.VOICE) {
            stopVoiceConversation()
        }
        _currentDestination.value = destination
    }

    fun showSnackbar(message: String) {
        _snackbarMessage.value = message
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearChatError() {
        _chatError.value = null
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateComposerText(text: String) {
        _composerText.value = text
    }

    fun setPendingAttachment(attachment: AttachmentPayload?) {
        _pendingAttachment.value = attachment
    }

    fun selectMode(mode: AiMode) {
        _selectedMode.value = mode
        val convId = _activeConversationId.value
        if (!convId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.updateConversationMeta(conversationId = convId, mode = mode)
            }
        }
    }

    fun selectLanguage(language: AiLanguage) {
        _selectedLanguage.value = language
        val convId = _activeConversationId.value
        if (!convId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.updateConversationMeta(conversationId = convId, language = language)
            }
        }
    }

    fun startNewChat(mode: AiMode = AiMode.GENERAL, starterPrompt: String = "") {
        activeGenerationJob?.cancel()
        stopSpeaking()
        _activeConversationId.value = null
        _selectedMode.value = mode
        _streamingText.value = ""
        _chatError.value = null
        _isGenerating.value = false
        _pendingAttachment.value = null
        _composerText.value = starterPrompt
        _currentDestination.value = AppDestination.CHAT
    }

    fun openConversation(conversation: Conversation) {
        activeGenerationJob?.cancel()
        stopSpeaking()
        _activeConversationId.value = conversation.id
        _selectedMode.value = conversation.resolvedMode
        _selectedLanguage.value = conversation.resolvedLanguage
        _streamingText.value = ""
        _chatError.value = null
        _isGenerating.value = false
        _pendingAttachment.value = null
        _currentDestination.value = AppDestination.CHAT
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameConversation(conversationId, newTitle)
                .onSuccess { showSnackbar("Conversation renamed") }
                .onFailure { showSnackbar(it.localizedMessage ?: "Rename failed") }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
                .onSuccess {
                    if (_activeConversationId.value == conversationId) {
                        _activeConversationId.value = null
                    }
                    showSnackbar("Conversation deleted")
                }
                .onFailure { showSnackbar(it.localizedMessage ?: "Delete failed") }
        }
    }

    fun clearAllConversations() {
        viewModelScope.launch {
            repository.clearAllConversations()
                .onSuccess {
                    _activeConversationId.value = null
                    _inChatBitmaps.value = emptyMap()
                    showSnackbar("All conversations cleared")
                }
                .onFailure { showSnackbar(it.localizedMessage ?: "Failed to clear history") }
        }
    }

    fun updateThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            repository.updatePreferences(themeMode = theme)
                .onFailure { showSnackbar(it.localizedMessage ?: "Failed to save theme") }
        }
    }

    fun updateDefaultLanguage(language: AiLanguage) {
        _selectedLanguage.value = language
        viewModelScope.launch {
            repository.updatePreferences(preferredLanguage = language)
                .onFailure { showSnackbar(it.localizedMessage ?: "Failed to save language") }
        }
    }

    fun updateVoicePreferences(
        autoSpeak: Boolean? = null,
        speechRate: Double? = null,
        autoListen: Boolean? = null
    ) {
        viewModelScope.launch {
            repository.updatePreferences(
                autoSpeakReplies = autoSpeak,
                speechRate = speechRate,
                autoListenVoice = autoListen
            ).onFailure { showSnackbar(it.localizedMessage ?: "Failed to save voice settings") }
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _isGenerating.value = false
        _streamingText.value = ""
    }

    fun sendChatMessage(overrideText: String? = null, isVoiceOrigin: Boolean = false) {
        val rawText = (overrideText ?: _composerText.value).trim()
        val attachment = _pendingAttachment.value
        if (rawText.isBlank() && attachment == null) return
        if (_isGenerating.value) return

        val promptToSend = if (rawText.isBlank() && attachment != null) {
            if (attachment.bitmap != null) "Analyze this image in detail and explain what you see."
            else "Summarize and explain this attached document."
        } else {
            rawText
        }

        val currentMode = _selectedMode.value
        val currentLang = _selectedLanguage.value
        val existingHistory = (messagesState.value as? UiState.Success)?.data ?: emptyList()

        if (overrideText == null) _composerText.value = ""
        _pendingAttachment.value = null
        _chatError.value = null
        _isGenerating.value = true
        _streamingText.value = ""

        activeGenerationJob = viewModelScope.launch {
            try {
                val convId = _activeConversationId.value ?: run {
                    val title = promptToSend.replace('\n', ' ').take(48)
                    val createResult = repository.createConversation(
                        title = title,
                        mode = currentMode,
                        language = currentLang,
                        preview = promptToSend
                    )
                    val newId = createResult.getOrElse { throw it }
                    _activeConversationId.value = newId
                    newId
                }

                val msgType = when {
                    currentMode == AiMode.IMAGE -> MessageType.IMAGE_PROMPT
                    attachment?.bitmap != null -> MessageType.IMAGE_ANALYSIS
                    isVoiceOrigin -> MessageType.VOICE
                    else -> MessageType.TEXT
                }

                repository.addMessage(
                    conversationId = convId,
                    role = MessageRole.USER,
                    text = promptToSend,
                    messageType = msgType,
                    attachmentName = attachment?.name,
                    attachmentMime = attachment?.mimeType
                ).getOrThrow()

                repository.updateConversationMeta(
                    conversationId = convId,
                    lastMessagePreview = promptToSend,
                    incrementCountBy = 1L
                )

                if (currentMode == AiMode.IMAGE) {
                    val bitmap = aiService.generateImage(
                        prompt = promptToSend,
                        aspectOption = ImageAspectOption.SQUARE,
                        referenceBitmap = attachment?.bitmap
                    )
                    val caption = "Generated image for: \"$promptToSend\""
                    val assistantMsgId = repository.addMessage(
                        conversationId = convId,
                        role = MessageRole.ASSISTANT,
                        text = caption,
                        messageType = MessageType.IMAGE_PROMPT
                    ).getOrThrow()
                    _inChatBitmaps.value = _inChatBitmaps.value + (assistantMsgId to bitmap)
                    _imageHistory.value = listOf(promptToSend to bitmap) + _imageHistory.value.take(11)
                    repository.updateConversationMeta(
                        conversationId = convId,
                        lastMessagePreview = caption,
                        incrementCountBy = 1L
                    )
                } else {
                    val reply = aiService.streamChatReply(
                        historyMessages = existingHistory,
                        userPrompt = promptToSend,
                        mode = currentMode,
                        language = currentLang,
                        attachment = attachment,
                        isVoiceMode = false
                    ) { accumulated ->
                        _streamingText.value = accumulated
                    }
                    if (reply.isBlank()) {
                        throw IllegalStateException("The AI returned an empty response. Please try again.")
                    }
                    val assistantMsgId = repository.addMessage(
                        conversationId = convId,
                        role = MessageRole.ASSISTANT,
                        text = reply,
                        messageType = if (isVoiceOrigin) MessageType.VOICE else MessageType.TEXT
                    ).getOrThrow()
                    repository.updateConversationMeta(
                        conversationId = convId,
                        lastMessagePreview = reply,
                        incrementCountBy = 1L
                    )
                    val profile = userProfile.value
                    if (profile?.autoSpeakReplies == true) {
                        speakMessage(assistantMsgId, reply)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI call timed out", e)
                _chatError.value = "Request timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                _chatError.value = e.localizedMessage ?: "Failed to get response from ADIYAM AI."
            } finally {
                _streamingText.value = ""
                _isGenerating.value = false
                activeGenerationJob = null
            }
        }
    }

    fun regenerateLastAssistantMessage() {
        val convId = _activeConversationId.value ?: return
        val messages = (messagesState.value as? UiState.Success)?.data ?: return
        val lastAssistantIndex = messages.indexOfLast { it.resolvedRole == MessageRole.ASSISTANT }
        if (lastAssistantIndex <= 0) return
        val lastAssistant = messages[lastAssistantIndex]
        val previousUser = messages.subList(0, lastAssistantIndex)
            .lastOrNull { it.resolvedRole == MessageRole.USER } ?: return
        val priorHistory = messages.subList(0, messages.indexOf(previousUser))

        if (_isGenerating.value) return
        _chatError.value = null
        _isGenerating.value = true
        _streamingText.value = ""

        activeGenerationJob = viewModelScope.launch {
            try {
                if (lastAssistant.resolvedType == MessageType.IMAGE_PROMPT && _selectedMode.value == AiMode.IMAGE) {
                    val bitmap = aiService.generateImage(prompt = previousUser.text)
                    _inChatBitmaps.value = _inChatBitmaps.value + (lastAssistant.id to bitmap)
                    showSnackbar("Image regenerated")
                } else {
                    val reply = aiService.streamChatReply(
                        historyMessages = priorHistory,
                        userPrompt = previousUser.text,
                        mode = _selectedMode.value,
                        language = _selectedLanguage.value,
                        isVoiceMode = false
                    ) { accumulated ->
                        _streamingText.value = accumulated
                    }
                    if (reply.isBlank()) throw IllegalStateException("Empty response received.")
                    repository.updateMessageText(convId, lastAssistant.id, reply).getOrThrow()
                    repository.updateConversationMeta(convId, lastMessagePreview = reply)
                }
            } catch (e: TimeoutCancellationException) {
                _chatError.value = "Regeneration timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Regenerate failed", e)
                _chatError.value = e.localizedMessage ?: "Failed to regenerate answer."
            } finally {
                _streamingText.value = ""
                _isGenerating.value = false
                activeGenerationJob = null
            }
        }
    }

    // --- Dictation inside Chat Composer ---
    fun toggleComposerDictation() {
        if (_isDictating.value) {
            voiceManager.stopListening()
            _isDictating.value = false
            return
        }
        stopSpeaking()
        _isDictating.value = true
        val baseText = _composerText.value.trim()
        voiceManager.startListening(
            language = _selectedLanguage.value,
            onPartial = { partial ->
                _composerText.value = if (baseText.isEmpty()) partial else "$baseText $partial"
            },
            onFinal = { finalText ->
                _composerText.value = if (baseText.isEmpty()) finalText else "$baseText $finalText"
                _isDictating.value = false
            },
            onError = { msg ->
                _isDictating.value = false
                showSnackbar(msg)
            }
        )
    }

    // --- Text-to-Speech ---
    fun speakMessage(messageId: String, text: String) {
        if (_speakingMessageId.value == messageId) {
            stopSpeaking()
            return
        }
        val rate = (userProfile.value?.speechRate ?: 1.0).toFloat()
        _speakingMessageId.value = messageId
        voiceManager.speak(
            text = text,
            preferredLanguage = _selectedLanguage.value,
            speechRate = rate,
            onComplete = {
                if (_speakingMessageId.value == messageId) {
                    _speakingMessageId.value = null
                }
            }
        )
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
        _speakingMessageId.value = null
    }

    fun testVoicePlayback() {
        val lang = _selectedLanguage.value
        val sample = when (lang) {
            AiLanguage.HINDI -> "नमस्ते! मैं ADIYAM AI हूँ। आपकी दुनिया, आपका एआई।"
            AiLanguage.MARATHI -> "नमस्कार! मी ADIYAM AI आहे. तुमचे जग, तुमचे एआय."
            else -> "Hello! I am ADIYAM AI. Your world, your AI."
        }
        speakMessage("settings_preview", sample)
    }

    // --- Dedicated Full-Screen Voice AI Conversation ---
    fun startVoiceConversation() {
        _voiceActive.value = true
        _voiceError.value = null
        beginVoiceListenTurn()
    }

    fun stopVoiceConversation() {
        _voiceActive.value = false
        voiceJob?.cancel()
        voiceJob = null
        voiceManager.stopListening()
        voiceManager.stopSpeaking()
        _voicePhase.value = VoicePhase.IDLE
        _voiceAmplitude.value = 0f
        _voicePartialText.value = ""
    }

    private fun beginVoiceListenTurn() {
        if (!_voiceActive.value) return
        voiceManager.stopSpeaking()
        _voiceError.value = null
        _voicePartialText.value = ""
        _voicePhase.value = VoicePhase.LISTENING

        voiceManager.startListening(
            language = _selectedLanguage.value,
            onPartial = { partial ->
                _voicePartialText.value = partial
            },
            onFinal = { spokenText ->
                _voicePartialText.value = spokenText
                _voiceAmplitude.value = 0f
                handleVoiceSpokenQuery(spokenText)
            },
            onRmsChanged = { level ->
                _voiceAmplitude.value = level
            },
            onError = { err ->
                _voiceAmplitude.value = 0f
                _voiceError.value = err
                _voicePhase.value = VoicePhase.IDLE
            }
        )
    }

    private fun handleVoiceSpokenQuery(spokenText: String) {
        voiceJob?.cancel()
        _voicePhase.value = VoicePhase.THINKING
        _voiceLastTurn.value = VoiceTurnPreview(userText = spokenText, assistantText = "")
        val history = (messagesState.value as? UiState.Success)?.data ?: emptyList()

        voiceJob = viewModelScope.launch {
            try {
                val convId = _activeConversationId.value ?: run {
                    val created = repository.createConversation(
                        title = spokenText.take(48),
                        mode = _selectedMode.value,
                        language = _selectedLanguage.value,
                        preview = spokenText
                    )
                    val newId = created.getOrElse { throw it }
                    _activeConversationId.value = newId
                    newId
                }

                repository.addMessage(
                    conversationId = convId,
                    role = MessageRole.USER,
                    text = spokenText,
                    messageType = MessageType.VOICE
                )
                repository.updateConversationMeta(convId, lastMessagePreview = spokenText, incrementCountBy = 1L)

                val reply = aiService.streamChatReply(
                    historyMessages = history,
                    userPrompt = spokenText,
                    mode = _selectedMode.value,
                    language = _selectedLanguage.value,
                    isVoiceMode = true
                ) { partialReply ->
                    _voiceLastTurn.value = VoiceTurnPreview(
                        userText = spokenText,
                        assistantText = partialReply
                    )
                }
                if (reply.isBlank()) throw IllegalStateException("Empty voice reply received.")

                repository.addMessage(
                    conversationId = convId,
                    role = MessageRole.ASSISTANT,
                    text = reply,
                    messageType = MessageType.VOICE
                )
                repository.updateConversationMeta(convId, lastMessagePreview = reply, incrementCountBy = 1L)

                _voicePhase.value = VoicePhase.SPEAKING
                val rate = (userProfile.value?.speechRate ?: 1.0).toFloat()
                voiceManager.speak(
                    text = reply,
                    preferredLanguage = _selectedLanguage.value,
                    speechRate = rate,
                    onComplete = {
                        if (_voiceActive.value && userProfile.value?.autoListenVoice == true) {
                            beginVoiceListenTurn()
                        } else {
                            _voicePhase.value = VoicePhase.IDLE
                        }
                    }
                )
            } catch (e: TimeoutCancellationException) {
                _voiceError.value = "Voice response timed out. Tap to try again."
                _voicePhase.value = VoicePhase.IDLE
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice AI error", e)
                _voiceError.value = e.localizedMessage ?: "Voice AI failed."
                _voicePhase.value = VoicePhase.IDLE
            }
        }
    }

    // --- Dedicated AI Image Studio ---
    fun generateStudioImage(
        prompt: String,
        styleSuffix: String,
        aspectOption: ImageAspectOption,
        referenceBitmap: Bitmap? = null
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return
        val fullPrompt = if (styleSuffix.isBlank()) cleanPrompt else "$cleanPrompt, $styleSuffix"

        viewModelScope.launch {
            _imageGenState.value = ImageGenUiState.Loading
            try {
                val bitmap = aiService.generateImage(
                    prompt = fullPrompt,
                    aspectOption = aspectOption,
                    referenceBitmap = referenceBitmap
                )
                _imageGenState.value = ImageGenUiState.Success(bitmap, cleanPrompt)
                _imageHistory.value = listOf(cleanPrompt to bitmap) + _imageHistory.value.take(11)
            } catch (e: TimeoutCancellationException) {
                _imageGenState.value = ImageGenUiState.Error("Image generation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Studio image generation failed", e)
                _imageGenState.value = ImageGenUiState.Error(
                    e.localizedMessage ?: "Image generation failed. Please try again."
                )
            }
        }
    }

    fun resetStudioImageState() {
        _imageGenState.value = ImageGenUiState.Idle
    }

    // --- Gaming AI Blueprint Architect ---
    fun generateGameBlueprint(concept: String, genre: String) {
        val clean = concept.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            _gameBlueprintState.value = GameBlueprintUiState.Loading
            try {
                val spec = aiService.generateGameBlueprint(
                    conceptPrompt = clean,
                    genreHint = genre,
                    language = _selectedLanguage.value
                )
                _gameBlueprintState.value = GameBlueprintUiState.Success(spec)
            } catch (e: TimeoutCancellationException) {
                _gameBlueprintState.value = GameBlueprintUiState.Error("Game blueprint generation timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Game blueprint generation failed", e)
                _gameBlueprintState.value = GameBlueprintUiState.Error(
                    e.localizedMessage ?: "Failed to generate game blueprint."
                )
            }
        }
    }

    fun continueGameInChat(spec: GameDesignSpec) {
        val summary = buildString {
            append("Let's expand my game **${spec.title}** (${spec.genre}).\n\n")
            append("Pitch: ${spec.pitch}\n")
            append("World: ${spec.worldSetting}\n")
            append("Engine: ${spec.recommendedEngine}\n\n")
            append("Help me design the detailed first playable level, core mechanics, and starter scripts.")
        }
        startNewChat(mode = AiMode.GAMING, starterPrompt = summary)
    }

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
        voiceJob?.cancel()
        voiceManager.release()
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                AdiyamViewModel(
                    repository = AdiyamRepository(appContext),
                    aiService = GeminiAiService(),
                    voiceManager = VoiceManager(appContext)
                )
            }
        }
    }
}
