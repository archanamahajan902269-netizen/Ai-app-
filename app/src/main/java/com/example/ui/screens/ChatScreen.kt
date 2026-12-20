package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.asImageBitmap
import com.example.core.MediaHelper
import com.example.model.AiLanguage
import com.example.model.AiMode
import com.example.model.AttachmentPayload
import com.example.model.ChatMessage
import com.example.model.MessageRole
import com.example.model.MessageType
import com.example.model.UiState
import com.example.ui.components.AdiyamLogoMark
import com.example.ui.components.AttachmentBadge
import com.example.ui.components.MessageActionRow
import com.example.ui.components.RichMarkdownContent
import com.example.ui.components.TypingIndicator
import com.example.ui.components.icon
import com.example.ui.theme.AdiyamGradient
import com.example.ui.theme.AdiyamGradientHorizontal
import kotlinx.coroutines.launch

private data class StarterPrompt(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val mode: AiMode
)

private val STARTER_PROMPTS = listOf(
    StarterPrompt(
        title = "हिंदी · मराठी · English",
        subtitle = "Explain AI in Marathi simply",
        prompt = "कृत्रिम बुद्धिमत्ता (AI) म्हणजे काय? सोप्या मराठीत उदाहरणासह सांगा.",
        mode = AiMode.STUDY
    ),
    StarterPrompt(
        title = "Design a 3D Game",
        subtitle = "Sky island RPG concept & missions",
        prompt = "Help me design a 3D open-world fantasy game set on floating crystal islands with 3 characters and starter missions.",
        mode = AiMode.GAMING
    ),
    StarterPrompt(
        title = "Code Assistant",
        subtitle = "Write a clean Kotlin coroutine helper",
        prompt = "Write a clean Kotlin coroutine retry helper with exponential backoff and explain how it works.",
        mode = AiMode.CODING
    ),
    StarterPrompt(
        title = "Math Problem Solver",
        subtitle = "Solve step by step with proof",
        prompt = "Solve step by step: 2x² - 7x + 3 = 0 using both factoring and the quadratic formula.",
        mode = AiMode.MATH
    ),
    StarterPrompt(
        title = "Generate AI Art",
        subtitle = "Futuristic city at sunset",
        prompt = "A breathtaking futuristic eco-city with glowing blue and purple sky bridges at golden sunset, cinematic 3D render",
        mode = AiMode.IMAGE
    ),
    StarterPrompt(
        title = "Story & Content",
        subtitle = "Write a short sci-fi story in Hindi",
        prompt = "एक छोटे विज्ञान-कथा (sci-fi story) हिंदी में लिखो जो चाँद पर रहने वाले एक दोस्त के बारे में हो।",
        mode = AiMode.STORY
    )
)

@Composable
fun ChatScreen(
    messagesState: UiState<List<ChatMessage>>,
    selectedMode: AiMode,
    selectedLanguage: AiLanguage,
    composerText: String,
    pendingAttachment: AttachmentPayload?,
    isGenerating: Boolean,
    streamingText: String,
    chatError: String?,
    isDictating: Boolean,
    speakingMessageId: String?,
    inChatBitmaps: Map<String, Bitmap>,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onOpenVoiceMode: () -> Unit,
    onOpenImageStudio: () -> Unit,
    onSelectMode: (AiMode) -> Unit,
    onSelectLanguage: (AiLanguage) -> Unit,
    onComposerChange: (String) -> Unit,
    onAttachmentSelected: (AttachmentPayload?) -> Unit,
    onSendMessage: () -> Unit,
    onStopGeneration: () -> Unit,
    onRegenerate: () -> Unit,
    onStarterClick: (AiMode, String) -> Unit,
    onToggleDictation: () -> Unit,
    onSpeakMessage: (String, String) -> Unit,
    onDismissError: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    var languageMenuOpen by remember { mutableStateOf(false) }
    var attachMenuOpen by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onToggleDictation()
        else onNotify("Microphone permission is needed for voice input.")
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaHelper.readImageAttachment(context, uri)
                    .onSuccess { onAttachmentSelected(it) }
                    .onFailure { onNotify(it.localizedMessage ?: "Failed to attach image.") }
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaHelper.readDocumentAttachment(context, uri)
                    .onSuccess { onAttachmentSelected(it) }
                    .onFailure { onNotify(it.localizedMessage ?: "Failed to attach document.") }
            }
        }
    }

    val messages = (messagesState as? UiState.Success)?.data ?: emptyList()

    // Auto-scroll smoothly when new messages or stream chunks arrive
    LaunchedEffect(messages.size, streamingText.length, isGenerating) {
        if (messages.isNotEmpty() || isGenerating) {
            val target = messages.size + if (isGenerating) 1 else 0
            if (target > 0) {
                listState.animateScrollToItem(maxOf(0, target - 1))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("chat_menu_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Menu,
                    contentDescription = "Open chat history",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ADIYAM AI",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1
                )
                Text(
                    text = "${selectedMode.title} · ${selectedLanguage.nativeLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Language Switcher Menu
            Box {
                IconButton(
                    onClick = { languageMenuOpen = true },
                    modifier = Modifier.testTag("chat_language_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Translate,
                        contentDescription = "Select AI language",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = languageMenuOpen,
                    onDismissRequest = { languageMenuOpen = false }
                ) {
                    AiLanguage.entries.forEach { lang ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (lang == AiLanguage.AUTO) "Auto (EN / हिं / मरा)"
                                    else "${lang.label} (${lang.nativeLabel})",
                                    fontWeight = if (lang == selectedLanguage) FontWeight.Bold else FontWeight.Normal,
                                    color = if (lang == selectedLanguage) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                languageMenuOpen = false
                                onSelectLanguage(lang)
                            }
                        )
                    }
                }
            }

            IconButton(
                onClick = onNewChat,
                modifier = Modifier.testTag("chat_new_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.AddComment,
                    contentDescription = "New chat",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Compact AI Mode Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiMode.entries.forEach { mode ->
                val selected = mode == selectedMode
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .clip(RoundedCornerShape(50))
                        .border(
                            width = 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(50)
                        )
                        .clickable { onSelectMode(mode) }
                        .testTag("mode_chip_${mode.code.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = mode.icon(),
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = mode.shortLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Message Feed / Empty Welcome State
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (messagesState is UiState.Error) {
                ErrorBanner(
                    message = messagesState.message,
                    onRetry = onNewChat,
                    modifier = Modifier
                        .padding(16.dp)
                        .widthIn(max = 560.dp)
                )
            } else if (messages.isEmpty() && !isGenerating) {
                ChatWelcomeView(
                    selectedMode = selectedMode,
                    onStarterClick = onStarterClick,
                    onOpenImageStudio = onOpenImageStudio,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(messages, key = { _, m -> m.id }) { index, msg ->
                        val isLastAssistant = index == messages.lastIndex && msg.resolvedRole == MessageRole.ASSISTANT
                        ChatMessageRow(
                            message = msg,
                            generatedBitmap = inChatBitmaps[msg.id],
                            isSpeaking = speakingMessageId == msg.id,
                            showRegenerate = isLastAssistant && !isGenerating,
                            onCopy = {
                                clipboard.setText(AnnotatedString(msg.text))
                                onNotify("Copied to clipboard")
                            },
                            onSpeakToggle = { onSpeakMessage(msg.id, msg.text) },
                            onRegenerate = onRegenerate,
                            onSaveImage = { bmp ->
                                scope.launch {
                                    MediaHelper.saveBitmapToGallery(context, bmp)
                                        .onSuccess { onNotify(it) }
                                        .onFailure { onNotify(it.localizedMessage ?: "Save failed") }
                                }
                            },
                            onShareImage = { bmp ->
                                scope.launch {
                                    MediaHelper.shareBitmap(context, bmp, msg.text)
                                }
                            }
                        )
                    }

                    if (isGenerating) {
                        item(key = "streaming_assistant") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                AdiyamLogoMark(size = 28.dp, modifier = Modifier.padding(top = 2.dp))
                                if (streamingText.isBlank()) {
                                    TypingIndicator()
                                } else {
                                    Column(modifier = Modifier.weight(1f)) {
                                        RichMarkdownContent(
                                            text = streamingText,
                                            textColor = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Transparent AI Error Banner
        AnimatedVisibility(
            visible = !chatError.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            chatError?.let { err ->
                ErrorBanner(
                    message = err,
                    onRetry = {
                        onDismissError()
                        onRegenerate()
                    },
                    onDismiss = onDismissError,
                    modifier = Modifier
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .widthIn(max = 760.dp)
                )
            }
        }

        // Pending Attachment Preview Chip
        AnimatedVisibility(visible = pendingAttachment != null) {
            pendingAttachment?.let { att ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(14.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (att.bitmap != null) {
                                Image(
                                    bitmap = att.bitmap.asImageBitmap(),
                                    contentDescription = att.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = att.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 180.dp)
                            )
                            IconButton(onClick = { onAttachmentSelected(null) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove attachment",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Composer Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .border(
                        width = 1.dp,
                        color = if (isDictating) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(26.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Attach Image / Document Menu
                    Box {
                        IconButton(
                            onClick = { attachMenuOpen = true },
                            modifier = Modifier.testTag("chat_attach_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Attach image or document",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = attachMenuOpen,
                            onDismissRequest = { attachMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Attach Image") },
                                leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                                onClick = {
                                    attachMenuOpen = false
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Attach PDF or Document") },
                                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                                onClick = {
                                    attachMenuOpen = false
                                    documentPickerLauncher.launch(
                                        arrayOf("application/pdf", "text/*", "application/json")
                                    )
                                }
                            )
                        }
                    }

                    // Text Input
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (composerText.isEmpty()) {
                            Text(
                                text = when {
                                    isDictating -> "Listening… speak now"
                                    selectedMode == AiMode.IMAGE -> "Describe the image to generate…"
                                    else -> "Message ADIYAM AI…"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isDictating) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = composerText,
                            onValueChange = onComposerChange,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            maxLines = 5,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_message_input")
                        )
                    }

                    // Voice Dictation Mic Button
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) onToggleDictation()
                            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.testTag("chat_mic_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = if (isDictating) "Stop dictation" else "Voice input",
                            tint = if (isDictating) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Send / Stop / Voice Mode CTA
                    val canSend = composerText.isNotBlank() || pendingAttachment != null
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .padding(bottom = 2.dp, end = 2.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (isGenerating || canSend) AdiyamGradient
                                else SolidColor(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                            .clickable {
                                when {
                                    isGenerating -> onStopGeneration()
                                    canSend -> onSendMessage()
                                    else -> onOpenVoiceMode()
                                }
                            }
                            .testTag("chat_send_or_voice_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isGenerating -> Icons.Rounded.Stop
                                canSend -> Icons.AutoMirrored.Rounded.Send
                                else -> Icons.Outlined.GraphicEq
                            },
                            contentDescription = when {
                                isGenerating -> "Stop generating"
                                canSend -> "Send message"
                                else -> "Open Voice AI mode"
                            },
                            tint = if (isGenerating || canSend) Color.White
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatWelcomeView(
    selectedMode: AiMode,
    onStarterClick: (AiMode, String) -> Unit,
    onOpenImageStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Spacer(modifier = Modifier.height(14.dp))
            AdiyamLogoMark(size = 58.dp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "ADIYAM AI",
                style = MaterialTheme.typography.headlineLarge.copy(
                    brush = AdiyamGradientHorizontal,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Your World. Your AI.",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Ask anything in English, हिंदी, or मराठी — or pick a smart starter below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        val rows = STARTER_PROMPTS.chunked(2)
        itemsIndexed(rows) { _, rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { starter ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable {
                                if (starter.mode == AiMode.IMAGE && selectedMode != AiMode.IMAGE) {
                                    onStarterClick(AiMode.IMAGE, starter.prompt)
                                } else {
                                    onStarterClick(starter.mode, starter.prompt)
                                }
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = starter.mode.icon(),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = starter.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = starter.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            TextButton(onClick = onOpenImageStudio) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Explore AI Image & Gaming Studio")
            }
        }
    }
}

@Composable
private fun ChatMessageRow(
    message: ChatMessage,
    generatedBitmap: Bitmap?,
    isSpeaking: Boolean,
    showRegenerate: Boolean,
    onCopy: () -> Unit,
    onSpeakToggle: () -> Unit,
    onRegenerate: () -> Unit,
    onSaveImage: (Bitmap) -> Unit,
    onShareImage: (Bitmap) -> Unit
) {
    val isUser = message.resolvedRole == MessageRole.USER
    if (isUser) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!message.attachmentName.isNullOrBlank() || message.resolvedType == MessageType.VOICE) {
                AttachmentBadge(
                    name = message.attachmentName.orEmpty(),
                    isImage = message.attachmentMime?.startsWith("image/") == true,
                    isVoice = message.resolvedType == MessageType.VOICE
                )
            }
            Surface(
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 6.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 20.dp
                ),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.widthIn(max = 310.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            AdiyamLogoMark(size = 28.dp, modifier = Modifier.padding(top = 2.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (generatedBitmap != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(18.dp)
                            )
                    ) {
                        Column {
                            Image(
                                bitmap = generatedBitmap.asImageBitmap(),
                                contentDescription = message.text,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(260.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(onClick = { onSaveImage(generatedBitmap) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Download,
                                        contentDescription = "Save generated image"
                                    )
                                }
                                IconButton(onClick = { onShareImage(generatedBitmap) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = "Share generated image"
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                RichMarkdownContent(
                    text = message.text,
                    textColor = MaterialTheme.colorScheme.onBackground
                )

                MessageActionRow(
                    isSpeaking = isSpeaking,
                    showRegenerate = showRegenerate,
                    onCopy = onCopy,
                    onSpeakToggle = onSpeakToggle,
                    onRegenerate = onRegenerate
                )
            }
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onRetry: () -> Unit,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRetry) {
                Text("Retry")
            }
            if (onDismiss != null) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss error",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
