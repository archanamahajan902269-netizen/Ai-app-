package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.data.signOut
import com.example.model.ThemePreference
import com.example.model.UiState
import com.example.ui.AdiyamViewModel
import com.example.ui.AppDestination
import com.example.ui.screens.AdiyamSidebarContent
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.GamingArchitectScreen
import com.example.ui.screens.ImageStudioScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VoiceModeScreen
import com.example.ui.theme.AdiyamTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            AdiyamAppRoot()
        }
    }
}

@Composable
private fun AdiyamAppRoot() {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AdiyamTheme(darkTheme = true) {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        key(user.uid) {
            AuthenticatedAdiyamShell(user = user)
        }
    }
}

@Composable
private fun AuthenticatedAdiyamShell(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AdiyamViewModel = viewModel(
        key = user.uid,
        factory = AdiyamViewModel.provideFactory(context)
    )

    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val currentDestination by viewModel.currentDestination.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val filteredConversations by viewModel.filteredConversations.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val isDictating by viewModel.isDictating.collectAsStateWithLifecycle()
    val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
    val inChatBitmaps by viewModel.inChatBitmaps.collectAsStateWithLifecycle()

    val voicePhase by viewModel.voicePhase.collectAsStateWithLifecycle()
    val voicePartialText by viewModel.voicePartialText.collectAsStateWithLifecycle()
    val voiceAmplitude by viewModel.voiceAmplitude.collectAsStateWithLifecycle()
    val voiceLastTurn by viewModel.voiceLastTurn.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()

    val imageGenState by viewModel.imageGenState.collectAsStateWithLifecycle()
    val imageHistory by viewModel.imageHistory.collectAsStateWithLifecycle()
    val gameBlueprintState by viewModel.gameBlueprintState.collectAsStateWithLifecycle()

    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (userProfile?.resolvedTheme ?: ThemePreference.SYSTEM) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val totalChats = (conversationsState as? UiState.Success)?.data?.size ?: 0

    AdiyamTheme(darkTheme = useDarkTheme) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = currentDestination != AppDestination.VOICE,
            drawerContent = {
                AdiyamSidebarContent(
                    conversations = filteredConversations,
                    activeConversationId = activeConversationId,
                    currentDestination = currentDestination,
                    searchQuery = searchQuery,
                    userProfile = userProfile,
                    fallbackName = user.displayName ?: "ADIYAM User",
                    fallbackEmail = user.email ?: "",
                    fallbackPhotoUrl = user.photoUrl?.toString(),
                    onSearchChange = viewModel::updateSearchQuery,
                    onNewChat = { viewModel.startNewChat() },
                    onSelectConversation = viewModel::openConversation,
                    onRenameConversation = viewModel::renameConversation,
                    onDeleteConversation = viewModel::deleteConversation,
                    onNavigate = viewModel::navigateTo,
                    onCloseDrawer = { scope.launch { drawerState.close() } }
                )
            }
        ) {
            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background
            ) { _ ->
                Box(modifier = Modifier.fillMaxSize()) {
                    Crossfade(targetState = currentDestination, label = "destination") { dest ->
                        when (dest) {
                            AppDestination.CHAT -> ChatScreen(
                                messagesState = messagesState,
                                selectedMode = selectedMode,
                                selectedLanguage = selectedLanguage,
                                composerText = composerText,
                                pendingAttachment = pendingAttachment,
                                isGenerating = isGenerating,
                                streamingText = streamingText,
                                chatError = chatError,
                                isDictating = isDictating,
                                speakingMessageId = speakingMessageId,
                                inChatBitmaps = inChatBitmaps,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onNewChat = { viewModel.startNewChat() },
                                onOpenVoiceMode = { viewModel.navigateTo(AppDestination.VOICE) },
                                onOpenImageStudio = { viewModel.navigateTo(AppDestination.STUDIO) },
                                onSelectMode = viewModel::selectMode,
                                onSelectLanguage = viewModel::selectLanguage,
                                onComposerChange = viewModel::updateComposerText,
                                onAttachmentSelected = viewModel::setPendingAttachment,
                                onSendMessage = { viewModel.sendChatMessage() },
                                onStopGeneration = viewModel::stopGeneration,
                                onRegenerate = viewModel::regenerateLastAssistantMessage,
                                onStarterClick = { mode, prompt ->
                                    viewModel.selectMode(mode)
                                    viewModel.sendChatMessage(overrideText = prompt)
                                },
                                onToggleDictation = viewModel::toggleComposerDictation,
                                onSpeakMessage = viewModel::speakMessage,
                                onDismissError = viewModel::clearChatError,
                                onNotify = viewModel::showSnackbar
                            )

                            AppDestination.VOICE -> VoiceModeScreen(
                                phase = voicePhase,
                                partialText = voicePartialText,
                                amplitude = voiceAmplitude,
                                lastTurn = voiceLastTurn,
                                voiceError = voiceError,
                                selectedLanguage = selectedLanguage,
                                onSelectLanguage = viewModel::selectLanguage,
                                onStartVoice = viewModel::startVoiceConversation,
                                onStopVoice = viewModel::stopVoiceConversation,
                                onBack = { viewModel.navigateTo(AppDestination.CHAT) }
                            )

                            AppDestination.STUDIO -> StudioScreen(
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenImageStudio = { viewModel.navigateTo(AppDestination.IMAGE_STUDIO) },
                                onOpenGamingArchitect = { viewModel.navigateTo(AppDestination.GAMING_ARCHITECT) },
                                onLaunchModeChat = { mode -> viewModel.startNewChat(mode = mode) },
                                onBack = { viewModel.navigateTo(AppDestination.CHAT) }
                            )

                            AppDestination.IMAGE_STUDIO -> ImageStudioScreen(
                                uiState = imageGenState,
                                history = imageHistory,
                                onGenerate = viewModel::generateStudioImage,
                                onNotify = viewModel::showSnackbar,
                                onBack = { viewModel.navigateTo(AppDestination.STUDIO) }
                            )

                            AppDestination.GAMING_ARCHITECT -> GamingArchitectScreen(
                                uiState = gameBlueprintState,
                                onGenerateBlueprint = viewModel::generateGameBlueprint,
                                onContinueInChat = viewModel::continueGameInChat,
                                onBack = { viewModel.navigateTo(AppDestination.STUDIO) }
                            )

                            AppDestination.SETTINGS -> SettingsScreen(
                                userProfile = userProfile,
                                fallbackName = user.displayName ?: "ADIYAM User",
                                fallbackEmail = user.email ?: "",
                                fallbackPhotoUrl = user.photoUrl?.toString(),
                                conversationCount = totalChats,
                                onSelectTheme = viewModel::updateThemePreference,
                                onSelectLanguage = viewModel::updateDefaultLanguage,
                                onUpdateAutoSpeak = { viewModel.updateVoicePreferences(autoSpeak = it) },
                                onUpdateSpeechRate = { viewModel.updateVoicePreferences(speechRate = it) },
                                onUpdateAutoListen = { viewModel.updateVoicePreferences(autoListen = it) },
                                onTestVoice = viewModel::testVoicePlayback,
                                onClearAllChats = viewModel::clearAllConversations,
                                onSignOut = {
                                    viewModel.stopVoiceConversation()
                                    viewModel.stopSpeaking()
                                    signOut(credentialManager, scope)
                                },
                                onBack = { viewModel.navigateTo(AppDestination.CHAT) }
                            )
                        }
                    }
                }
            }
        }
    }
}
