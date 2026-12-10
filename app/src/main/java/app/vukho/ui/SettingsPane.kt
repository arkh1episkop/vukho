package app.vukho.ui

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vukho.gemini.Languages
import app.vukho.gemini.Voices
import app.vukho.session.Phase
import app.vukho.session.SessionBus
import app.vukho.settings.CaptureSource
import app.vukho.settings.SettingsRepository
import app.vukho.ui.theme.Ios
import app.vukho.ui.theme.Type
import kotlin.math.roundToInt

private sealed interface Page {
    data object Root : Page
    data class Language(val target: Boolean) : Page
    data object Voice : Page
}

data class PermissionState(
    val notifications: Boolean,
    val overlay: Boolean,
    val microphone: Boolean,
    val volumeSplit: Boolean,
)

@Composable
fun SettingsPane(
    compact: Boolean,
    handleSystemBack: Boolean,
    permissions: PermissionState?,
    onStartStop: () -> Unit,
    onOpenApp: (() -> Unit)? = null,
    onRequestNotifications: (() -> Unit)? = null,
    onRequestOverlay: (() -> Unit)? = null,
    onRequestMic: (() -> Unit)? = null,
    onAddTile: (() -> Unit)? = null,
    onRequestVolumeSplit: (() -> Unit)? = null,
) {
    val settings by SettingsRepository.settings.collectAsStateWithLifecycle()
    val apiKey by SettingsRepository.apiKeyFlow.collectAsStateWithLifecycle()
    val status by SessionBus.status.collectAsStateWithLifecycle()
    val running by SessionBus.running.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf("root") }
    var targetPick by rememberSaveable { mutableStateOf(true) }
    val current = when (page) {
        "language" -> Page.Language(targetPick)
        "voice" -> Page.Voice
        else -> Page.Root
    }
    if (handleSystemBack) {
        BackHandler(enabled = current !is Page.Root) { page = "root" }
    }
    val inset = if (compact) 10.dp else 16.dp
    val card = if (compact) Ios.cardRaised else Ios.card
    Crossfade(targetState = current, label = "settings-page") { shown ->
        when (shown) {
            Page.Root -> RootPage(
                compact = compact,
                inset = inset,
                card = card,
                running = running,
                status = status.detail,
                phase = status.phase,
                apiKey = apiKey,
                target = Languages.label(settings.targetLanguage),
                source = Languages.label(settings.sourceLanguage),
                voice = Voices.label(settings.voiceName),
                capture = settings.captureSource,
                echo = settings.echoTargetLanguage,
                suppressMusic = settings.suppressMusic,
                translation = settings.translationVolume,
                original = settings.originalVolume,
                permissions = permissions,
                secureError = SettingsRepository.secureError,
                onStartStop = onStartStop,
                onTarget = { targetPick = true; page = "language" },
                onSource = { targetPick = false; page = "language" },
                onVoice = { page = "voice" },
                onCapture = { source -> SettingsRepository.update { it.copy(captureSource = source) } },
                onEcho = { value -> SettingsRepository.update { it.copy(echoTargetLanguage = value) } },
                onSuppressMusic = { value -> SettingsRepository.update { it.copy(suppressMusic = value) } },
                onTranslation = { value -> SettingsRepository.update { it.copy(translationVolume = value) } },
                onOriginal = { value -> SettingsRepository.update { it.copy(originalVolume = value) } },
                onApiKey = SettingsRepository::setApiKey,
                onOpenApp = onOpenApp,
                onRequestNotifications = onRequestNotifications,
                onRequestOverlay = onRequestOverlay,
                onRequestMic = onRequestMic,
                onAddTile = onAddTile,
                onRequestVolumeSplit = onRequestVolumeSplit,
            )
            is Page.Language -> ChoicePage(
                title = if (shown.target) "Язык перевода" else "Язык оригинала",
                inset = inset,
                card = card,
                onBack = { page = "root" },
            ) {
                if (!shown.target) {
                    ChoiceRow("Авто", settings.sourceLanguage == "auto", card) {
                        SettingsRepository.update { it.copy(sourceLanguage = "auto") }
                        page = "root"
                    }
                    Hairline()
                }
                val selected = if (shown.target) settings.targetLanguage else settings.sourceLanguage
                Languages.quickCodes.forEachIndexed { index, code ->
                    if (index > 0) Hairline()
                    ChoiceRow(Languages.label(code), selected == code, card) {
                        SettingsRepository.update {
                            if (shown.target) it.copy(targetLanguage = code) else it.copy(sourceLanguage = code)
                        }
                        page = "root"
                    }
                }
                Hairline()
                Languages.sorted().forEachIndexed { index, language ->
                    if (index > 0) Hairline()
                    ChoiceRow(language.labelRu, selected == language.code, card) {
                        SettingsRepository.update {
                            if (shown.target) it.copy(targetLanguage = language.code) else it.copy(sourceLanguage = language.code)
                        }
                        page = "root"
                    }
                }
            }
            Page.Voice -> ChoicePage(
                title = "Голос",
                inset = inset,
                card = card,
                onBack = { page = "root" },
            ) {
                Voices.all.forEachIndexed { index, voice ->
                    if (index > 0) Hairline()
                    ChoiceRow(voice.label, settings.voiceName == voice.id, card) {
                        SettingsRepository.update { it.copy(voiceName = voice.id) }
                        page = "root"
                    }
                }
            }
        }
    }
}

@Composable
private fun RootPage(
    compact: Boolean,
    inset: Dp,
    card: androidx.compose.ui.graphics.Color,
    running: Boolean,
    status: String,
    phase: Phase,
    apiKey: String,
    target: String,
    source: String,
    voice: String,
    capture: CaptureSource,
    echo: Boolean,
    suppressMusic: Boolean,
    translation: Float,
    original: Float,
    permissions: PermissionState?,
    secureError: String?,
    onStartStop: () -> Unit,
    onTarget: () -> Unit,
    onSource: () -> Unit,
    onVoice: () -> Unit,
    onCapture: (CaptureSource) -> Unit,
    onEcho: (Boolean) -> Unit,
    onSuppressMusic: (Boolean) -> Unit,
    onTranslation: (Float) -> Unit,
    onOriginal: (Float) -> Unit,
    onApiKey: (String) -> Unit,
    onOpenApp: (() -> Unit)?,
    onRequestNotifications: (() -> Unit)?,
    onRequestOverlay: (() -> Unit)?,
    onRequestMic: (() -> Unit)?,
    onAddTile: (() -> Unit)?,
    onRequestVolumeSplit: (() -> Unit)?,
) {
    Column {
        SettingsGroup(card = card, inset = inset) {
            SettingsRow(
                title = "Перевод",
                subtitle = status,
                icon = {
                    IconBadge(
                        when (phase) {
                            Phase.SPEAKING -> Ios.blue
                            Phase.ERROR -> Ios.red
                            Phase.LISTENING -> Ios.green
                            else -> Ios.teal
                        },
                        Glyph.Bars,
                    )
                },
                trailing = { IosSwitch(running, { onStartStop() }) },
            )
        }
        if (!compact) {
            SettingsGroup(
                title = "Ключ Gemini",
                footer = secureError
                    ?: "Ключ хранится в Android Keystore и уходит только в Gemini. Возьмите его в Google AI Studio.",
                card = card,
                inset = inset,
            ) {
                KeyRow(apiKey, onApiKey)
            }
        }
        SettingsGroup(title = "Перевод", card = card, inset = inset) {
            SettingsRow("Язык перевода", target, onClick = onTarget, showChevron = true)
            Hairline()
            SettingsRow("Язык оригинала", source, onClick = onSource, showChevron = true)
            Hairline()
            SettingsRow("Голос", voice, onClick = onVoice, showChevron = true)
            Hairline()
            SegmentBlock {
                TextBlock("Источник", Type.footer)
                SegmentedControl(
                    options = listOf(CaptureSource.PLAYBACK.label, CaptureSource.MICROPHONE.label),
                    selected = if (capture == CaptureSource.PLAYBACK) 0 else 1,
                    onSelect = { onCapture(if (it == 0) CaptureSource.PLAYBACK else CaptureSource.MICROPHONE) },
                )
            }
            Hairline()
            SegmentBlock {
                TextBlock("Если речь уже на языке перевода", Type.footer)
                SegmentedControl(
                    options = listOf("Тишина", "Повтор"),
                    selected = if (echo) 1 else 0,
                    onSelect = { onEcho(it == 1) },
                )
            }
            Hairline()
            SegmentBlock {
                TextBlock("Музыка и шум за голосом", Type.footer)
                SegmentedControl(
                    options = listOf("Приглушать", "Не трогать"),
                    selected = if (suppressMusic) 0 else 1,
                    onSelect = { onSuppressMusic(it == 0) },
                )
            }
        }
        SettingsGroup(
            title = "Громкость",
            footer = "«Оригинал» убавляет громкость медиа, а перевод играет на своей громкости. Это работает, только когда включена «Раздельная громкость» в разделе «Доступ»: без неё Android связывает громкость перевода с медиа, поэтому оригинал не убавляется, а лишь приглушается системой. Наушники Bluetooth с абсолютной громкостью всё равно могут убавлять перевод вместе с оригиналом.",
            card = card,
            inset = inset,
        ) {
            SliderRow("Перевод", translation, onTranslation)
            Hairline()
            SliderRow("Оригинал", original, onOriginal)
        }
        if (!compact && permissions != null) {
            SettingsGroup(
                title = "Доступ",
                footer = "На Android 17 в системном окне включите запись звука и выберите «Весь экран». Иначе перевод слышит только одно приложение или тишину. Разрешение спрашивают каждый запуск.",
                card = card,
                inset = inset,
            ) {
                AccessRow("Уведомления", permissions.notifications, Glyph.Bell, Ios.red, onRequestNotifications)
                Hairline(58.dp)
                AccessRow("Поверх других окон", permissions.overlay, Glyph.Layers, Ios.purple, onRequestOverlay)
                Hairline(58.dp)
                AccessRow("Микрофон и звук приложений", permissions.microphone, Glyph.Mic, Ios.orange, onRequestMic)
                Hairline(58.dp)
                AccessRow("Раздельная громкость", permissions.volumeSplit, Glyph.Bars, Ios.teal, onRequestVolumeSplit)
                Hairline(58.dp)
                SettingsRow(
                    title = "Плитка в шторке",
                    subtitle = "Как фонарик: включить и выключить перевод",
                    icon = { IconBadge(Ios.blue, Glyph.Grid) },
                    value = "Добавить",
                    valueColor = Ios.blue,
                    onClick = onAddTile,
                )
            }
            SettingsGroup(
                title = "Ограничения",
                footer = "Приложения с DRM или запретом захвата отдают тишину. Сессия Gemini длится до 60 минут и сама переподключается. Пока перевод включён, звук непрерывно уходит в Google, включая паузы. Модель: gemini-4-live-translate.",
                card = card,
                inset = inset,
            ) {}
        }
        if (compact && onOpenApp != null) {
            SettingsGroup(card = card, inset = inset) {
                SettingsRow("Все настройки", onClick = onOpenApp, showChevron = true)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun KeyRow(apiKey: String, onApiKey: (String) -> Unit) {
    val context = LocalContext.current
    var hidden by rememberSaveable { mutableStateOf(true) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        BasicTextField(
            value = apiKey,
            onValueChange = onApiKey,
            textStyle = Type.body,
            cursorBrush = SolidColor(Ios.blue),
            singleLine = true,
            visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp),
            decorationBox = { inner ->
                if (apiKey.isEmpty()) TextBlock("Ключ из AI Studio", Type.value)
                inner()
            },
        )
        Spacer(Modifier.height(10.dp))
        Row {
            LinkText("Вставить") {
                val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
                val text = clip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                if (text.isNotBlank()) onApiKey(text)
            }
            Spacer(Modifier.size(16.dp))
            LinkText(if (hidden) "Показать" else "Скрыть") { hidden = !hidden }
            if (apiKey.isNotEmpty()) {
                Spacer(Modifier.size(16.dp))
                LinkText("Удалить") { onApiKey("") }
            }
        }
    }
}

@Composable
private fun LinkText(label: String, onClick: () -> Unit) {
    TextBlock(
        label,
        Type.body.copy(color = Ios.blue),
        Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun SliderRow(title: String, value: Float, onChange: (Float) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextBlock(title, Type.body, Modifier.weight(1f))
            TextBlock("${(value * 100f).roundToInt()}%", Type.value)
        }
        IosSlider(value, onChange)
    }
}

@Composable
private fun AccessRow(
    title: String,
    granted: Boolean,
    glyph: Glyph,
    color: androidx.compose.ui.graphics.Color,
    onClick: (() -> Unit)?,
) {
    SettingsRow(
        title = title,
        icon = { IconBadge(color, glyph) },
        value = if (granted) "Готово" else "Включить",
        valueColor = if (granted) Ios.green else Ios.blue,
        onClick = if (granted) null else onClick,
    )
}

@Composable
private fun ChoicePage(
    title: String,
    inset: Dp,
    card: androidx.compose.ui.graphics.Color,
    onBack: () -> Unit,
    rows: @Composable () -> Unit,
) {
    Column {
        SettingsGroup(card = card, inset = inset) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onBack)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphMark(Glyph.ChevronLeft, Ios.blue, Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                TextBlock(title, Type.body.copy(color = Ios.blue))
            }
        }
        SettingsGroup(card = card, inset = inset) { rows() }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    selected: Boolean,
    card: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    SettingsRow(
        title = title,
        onClick = onClick,
        trailing = if (selected) {
            { GlyphMark(Glyph.Check, Ios.blue, Modifier.size(18.dp)) }
        } else {
            null
        },
    )
}
