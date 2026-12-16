package com.zepinto.quizada

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zepinto.tvscreen.QrCode
import com.zepinto.tvscreen.TvNetwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sin

/** The colours of the four answers, the same on every phone. */
private val optionColors = listOf(Palette.Pink, Palette.Aqua, Palette.Sun, Palette.Mint)
private val optionLetters = listOf("A", "B", "C", "D")

@Composable
fun QuizadaApp(vm: QuizViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val t = state.lang.strings
    var showRules by rememberSaveable { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    val hostPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) vm.startNearbyHost() else vm.nearbyDenied()
    }
    val joinPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) vm.startNearbySearch() else vm.nearbyDeniedOnJoin()
    }

    // the music stops while the app is in the background
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) vm.onPause()
            if (event == Lifecycle.Event.ON_RESUME) vm.onResume()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = state.screen != Screen.HOME) {
        if (state.screen == Screen.JOIN) vm.leave() else confirmLeave = true
    }
    // declared last so it wins: Back closes the rules page first
    BackHandler(enabled = showRules) { showRules = false }

    val tilt = rememberTilt()
    val quiz = state.quiz
    CompositionLocalProvider(LocalStrings provides t, LocalTilt provides tilt, LocalSfx provides vm::play) {
        Backdrop(Modifier.fillMaxSize())
        val screenKey = when {
            showRules -> "rules"
            state.screen != Screen.PLAY || quiz == null -> state.screen.name
            quiz.phase == Phase.QUESTION || quiz.phase == Phase.REVEAL -> "q${quiz.asked?.seq}"
            else -> quiz.phase.name
        }
        key(screenKey) {
            Entering {
                when {
                    showRules -> RulesScreen(onBack = { showRules = false })
                    state.screen == Screen.HOME -> HomeScreen(state, vm, onRules = { showRules = true })
                    state.screen == Screen.JOIN -> JoinScreen(
                        state,
                        onBack = vm::leave,
                        onAllowNearby = { joinPermission.launch(NearbyPermissions.required()) },
                        onNearby = vm::connectNearby,
                        onWifi = vm::connectWifi,
                    )
                    quiz == null -> Waiting(t.connecting)
                    quiz.phase == Phase.LOBBY -> LobbyScreen(state, quiz, vm, onAllowNearby = { hostPermission.launch(NearbyPermissions.required()) }, onLeave = { confirmLeave = true })
                    quiz.phase == Phase.QUESTION || quiz.phase == Phase.REVEAL -> QuestionScreen(state, quiz, onPick = vm::pick, onNext = vm::next)
                    quiz.phase == Phase.SCORES -> ScoresScreen(state, quiz, onNext = vm::next)
                    else -> FinalScreen(state, quiz, onAgain = vm::next, onLeave = vm::leave)
                }
            }
        }
        if (state.screen == Screen.PLAY && quiz?.phase == Phase.FINAL && !showRules) Confetti(Modifier.fillMaxSize())

        // a team phone that lost the host says so, on top of whatever it was showing
        if (state.screen == Screen.PLAY && !state.isHost && state.status == ClientStatus.LOST) {
            Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 6.dp), contentAlignment = Alignment.TopCenter) {
                Row(
                    Modifier.background(Palette.Coral, Pill).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = Palette.Ink, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(t.reconnecting, color = Palette.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }

        if (confirmLeave) {
            PartyDialog(
                title = t.leaveTitle,
                text = if (state.isHost) t.leaveTextHost else t.leaveText,
                confirm = t.leave, dismiss = t.stay,
                onConfirm = { confirmLeave = false; vm.leave() },
                onDismiss = { confirmLeave = false },
            )
        }
        state.pairing?.let { request ->
            PartyDialog(
                title = t.pairTitle,
                text = t.pairText(request.peerName, request.digits ?: "–"),
                confirm = t.accept, dismiss = t.reject,
                onConfirm = vm::acceptPairing,
                onDismiss = vm::rejectPairing,
            )
        }
    }
}

// ---------------------------------------------------------------- shared pieces

/** A screen arriving: it fades in and rises a little. */
@Composable
private fun Entering(content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(260)) }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = a.value
            translationY = (1f - a.value) * 22.dp.toPx()
        }
    ) { content() }
}

@Composable
private fun Page(scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun Waiting(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CircularProgressIndicator(color = Palette.Aqua)
            Text(text, color = Color.White.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun Chip(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        maxLines = 1,
        modifier = modifier.background(color.copy(alpha = 0.26f), Pill).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun HelpButton(onClick: () -> Unit) {
    val t = LocalStrings.current
    Press3D(onClick, Modifier.defaultMinSize(46.dp, 50.dp).semantics { contentDescription = t.rulesButton }, color = Palette.Sun, depth = 4.dp, padding = PaddingValues(0.dp)) {
        Text("?", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
    }
}

/** Music on or off. The sound effects and the songs of the questions stay on: they are part of the game. */
@Composable
private fun MusicButton(on: Boolean, onClick: () -> Unit) {
    val t = LocalStrings.current
    Press3D(onClick, Modifier.defaultMinSize(46.dp, 50.dp).semantics { contentDescription = t.musicButton }, color = if (on) Palette.Aqua else Color(0xFF4A3F7A), depth = 4.dp, padding = PaddingValues(0.dp)) {
        Text(if (on) "🎵" else "🔇", fontSize = 19.sp)
    }
}

@Composable
private fun PartyDialog(title: String, text: String, confirm: String, dismiss: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Violet,
        titleContentColor = Color.White,
        textContentColor = Color.White.copy(alpha = 0.85f),
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = Palette.Sun, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss, color = Palette.Aqua, fontWeight = FontWeight.Bold) } },
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Palette.Aqua,
    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
    focusedContainerColor = Color.Black.copy(alpha = 0.25f),
    unfocusedContainerColor = Color.Black.copy(alpha = 0.25f),
    cursorColor = Palette.Aqua,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedPlaceholderColor = Color.White.copy(alpha = 0.5f),
    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.5f),
)

@Composable
private fun LanguagePicker(selected: Lang, onSelect: (Lang) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Lang.entries.forEach { lang ->
            val on = lang == selected
            Row(
                Modifier
                    .weight(1f)
                    .clip(Pill)
                    .background(if (on) Palette.Aqua.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                    .border(2.dp, if (on) Palette.Aqua else Color.Transparent, Pill)
                    .clickable { onSelect(lang) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(lang.flag, fontSize = 18.sp)
                Spacer(Modifier.width(6.dp))
                Text(lang.label, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}

/** A choice among a few values: the one that is on is filled. */
@Composable
private fun Choice(text: String, on: Boolean, modifier: Modifier = Modifier, color: Color = Palette.Sun, onClick: (() -> Unit)?) {
    Text(
        text,
        color = if (on) Palette.Ink else Color.White,
        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        fontSize = 14.sp,
        maxLines = 1,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(Pill)
            .background(if (on) color else Color.White.copy(alpha = 0.10f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

/** A picture from the internet (the photo of a question). Nothing is shown until it has arrived. */
@Composable
private fun RemoteImage(address: String, modifier: Modifier = Modifier) {
    val picture by produceState<ImageBitmap?>(null, address) {
        value = withContext(Dispatchers.IO) { Deezer.picture(address)?.asImageBitmap() }
    }
    Box(modifier.clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
        val p = picture
        if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else CircularProgressIndicator(color = Palette.Aqua)
    }
}

/** The team's place in the quiz: a medal for the first three. */
private fun placeLabel(place: Int) = when (place) {
    1 -> "🥇"
    2 -> "🥈"
    3 -> "🥉"
    else -> "$place."
}

@Composable
private fun TeamRow(index: Int, team: Team, mine: Boolean, leading: String? = null, trailing: @Composable () -> Unit) {
    val t = LocalStrings.current
    Panel(Modifier.fillMaxWidth(), tint = if (mine) Palette.Aqua else Color.White) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                Text(leading, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(38.dp))
            }
            Token(team.name, index, size = 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(team.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White.copy(alpha = if (team.online) 1f else 0.5f))
                val tag = listOfNotNull(t.you.takeIf { mine }, t.offline.takeIf { !team.online }).joinToString(" · ")
                if (tag.isNotEmpty()) Text(tag, fontSize = 12.sp, color = if (team.online) Palette.Aqua else Palette.Coral)
            }
            trailing()
        }
    }
}

// ---------------------------------------------------------------- first screen

@Composable
private fun HomeScreen(state: UiState, vm: QuizViewModel, onRules: () -> Unit) {
    val t = LocalStrings.current
    val focus = LocalFocusManager.current
    val named = state.teamName.isNotBlank()
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Quizzy(Modifier.size(96.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Quizada", fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text(t.tagline, color = Palette.Lilac, fontSize = 14.sp)
            }
            MusicButton(state.musicOn) { vm.setMusic(!state.musicOn) }
            Spacer(Modifier.width(8.dp))
            HelpButton(onRules)
        }
        LanguagePicker(state.lang, vm::setLanguage)
        OutlinedTextField(
            value = state.teamName,
            onValueChange = vm::setTeamName,
            placeholder = { Text(t.teamName) },
            singleLine = true,
            shape = Pill,
            colors = fieldColors(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (!named) Text(t.needName, color = Palette.Sun, fontSize = 14.sp)
        RoleCard("🎤", t.create, t.createDesc, Palette.Pink, named) { focus.clearFocus(); vm.createQuiz() }
        RoleCard("🙋", t.join, t.joinDesc, Palette.Aqua, named) { focus.clearFocus(); vm.openJoin() }
    }
}

@Composable
private fun RoleCard(emoji: String, title: String, desc: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Press3D(onClick, Modifier.fillMaxWidth(), enabled = enabled, color = color, radius = 26.dp, depth = 7.dp, padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 40.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                Text(desc, fontSize = 14.sp, lineHeight = 18.sp, color = Palette.Ink.copy(alpha = 0.8f))
            }
        }
    }
}

// ---------------------------------------------------------------- joining

@Composable
private fun JoinScreen(state: UiState, onBack: () -> Unit, onAllowNearby: () -> Unit, onNearby: (String, String) -> Unit, onWifi: (String, String) -> Unit) {
    val t = LocalStrings.current
    val context = LocalContext.current
    var address by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf("") }
    val nearbyAllowed = NearbyPermissions.granted(context)

    Page {
        TextButton(onClick = onBack) { Text("← ${t.back}", color = Palette.Aqua, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        Text("🙋 ${t.joinTitle}", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(t.joinHint, color = Palette.Lilac)

        if (!nearbyAllowed) {
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(t.permissionText)
                    PillButton(t.allow, onAllowNearby, color = Palette.Aqua)
                }
            }
        } else if (state.status == ClientStatus.CONNECTING) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), color = Palette.Aqua, strokeWidth = 3.dp)
                Text(t.connecting, fontWeight = FontWeight.Bold)
            }
            state.pairingDigits?.let { Text(t.pairingCode(it), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Palette.Sun) }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.status == ClientStatus.SEARCHING) CircularProgressIndicator(Modifier.size(24.dp), color = Palette.Aqua, strokeWidth = 3.dp)
                Text(if (state.status == ClientStatus.SEARCHING) t.searching else t.noneFound, color = Color.White.copy(alpha = 0.85f))
            }
            state.found.forEach { host ->
                Press3D({ onNearby(host.id, host.name) }, Modifier.fillMaxWidth(), color = Palette.Pink, radius = 22.dp, padding = PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🎤", fontSize = 28.sp)
                        Spacer(Modifier.width(12.dp))
                        Text(host.name.substringBeforeLast('-'), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Palette.Ink)
                    }
                }
            }
        }

        if (state.status == ClientStatus.CONNECTING && !nearbyAllowed) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp), color = Palette.Aqua, strokeWidth = 3.dp)
                Text(t.connecting, fontWeight = FontWeight.Bold)
            }
        }

        state.joinMessage?.let {
            Text(
                when (it) {
                    JoinMessage.FAILED -> t.connectionFailed
                    JoinMessage.WRONG_PIN -> t.wrongPin
                    JoinMessage.LOCKED -> t.pinLocked
                    JoinMessage.BAD_ADDRESS -> t.addressHint
                    JoinMessage.NEARBY -> t.nearbyUnavailable
                },
                color = Palette.Sun,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(Modifier.height(4.dp))
        Text(t.wifiTitle, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        OutlinedTextField(
            value = address,
            onValueChange = { address = it.trim() },
            placeholder = { Text(t.addressHint) },
            singleLine = true,
            shape = Pill,
            colors = fieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it.filter(Char::isDigit).take(6) },
            placeholder = { Text(t.pinHint) },
            singleLine = true,
            shape = Pill,
            colors = fieldColors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth(),
        )
        PillButton(t.connect, { onWifi(address, pin) }, Modifier.fillMaxWidth(), enabled = address.isNotBlank() && pin.length == 6, color = Palette.Aqua)
    }
}

// ---------------------------------------------------------------- the lobby

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LobbyScreen(state: UiState, quiz: Quiz, vm: QuizViewModel, onAllowNearby: () -> Unit, onLeave: () -> Unit) {
    val t = LocalStrings.current
    val host = state.isHost
    val settings = quiz.settings
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Quizzy(Modifier.size(64.dp))
            Spacer(Modifier.width(8.dp))
            Text("Quizada", fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onLeave) { Text(t.leave, color = Palette.Coral, fontWeight = FontWeight.Bold) }
        }

        if (host) ConnectPanel(state, onAllowNearby)
        if (host && state.tvPort > 0) TvPanel(state)

        Text(t.teamsTitle(quiz.teams.size), fontWeight = FontWeight.Bold, fontSize = 18.sp)
        quiz.teams.forEachIndexed { i, team -> TeamRow(i, team, mine = team.id == state.myId) {} }
        if (quiz.teams.isEmpty()) Text(t.needTeams, color = Palette.Sun)
        Text(if (host) t.waitingTeams else t.waitingHost, color = Palette.Lilac, fontSize = 14.sp)

        Text(t.roundsTitle, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (host) Text(t.roundsHint, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val shown = if (host) Topic.entries.sortedBy { settings.topics.indexOf(it).let { i -> if (i < 0) 99 else i } } else settings.topics
            shown.forEach { topic ->
                val at = settings.topics.indexOf(topic)
                Choice(
                    (if (at >= 0) "${at + 1}. " else "") + "${topic.emoji} ${t.topicName(topic)}",
                    on = at >= 0,
                    color = Palette.avatar(at.coerceAtLeast(0)),
                    onClick = if (host) ({ vm.toggleTopic(topic) }) else null,
                )
            }
        }
        Text(t.summary(settings.topics.size, settings.topics.size * settings.perRound), color = Palette.Lilac, fontSize = 14.sp)

        if (host) {
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("❓ ${t.perRound}", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Settings.PER_ROUND.forEach { n -> Choice("$n", settings.perRound == n, Modifier.weight(1f)) { vm.setPerRound(n) } }
                    }
                    Text("⏱️ ${t.timeLabel}", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Settings.SECONDS.forEach { n -> Choice(t.secondsOption(n), settings.seconds == n, Modifier.weight(1f)) { vm.setSeconds(n) } }
                    }
                    ToggleRow("🎵 ${t.musicEverywhere}", settings.musicEverywhere, vm::setMusicEverywhere)
                    if (!settings.musicEverywhere) Text(t.musicHostOnly, fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    ToggleRow("📱 ${t.hostPlays}", state.hostPlays, vm::setHostPlays)
                }
            }
            if (settings.topics.isEmpty()) Text(t.pickTopics, color = Palette.Sun)
            PillButton("▶  ${t.startQuiz}", vm::startQuiz, Modifier.fillMaxWidth(), enabled = Engine.canStart(quiz) && !state.preparing, color = Palette.Sun)
        }
    }
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(Soft).clickable { onChange(!on) }) {
        Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Palette.Sun, checkedThumbColor = Palette.Ink))
    }
}

@Composable
private fun ConnectPanel(state: UiState, onAllowNearby: () -> Unit) {
    val t = LocalStrings.current
    Panel(Modifier.fillMaxWidth(), tint = Palette.Pink) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t.connectTitle, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(t.connectHelpNearby, fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f))
            if (!state.nearbyActive) {
                if (state.nearbyProblem) Text(t.nearbyUnavailable, fontSize = 13.sp, color = Palette.Sun)
                Text(t.allowNearby, fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
                PillButton(t.allow, onAllowNearby, color = Palette.Aqua)
            }
            if (state.wifiAddresses.isNotEmpty()) {
                Text(t.connectHelpWifi, fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
                Text("${t.wifiAddress}: ${state.wifiAddresses.joinToString("  ")}", fontWeight = FontWeight.Bold, color = Palette.Aqua)
                Text("${t.pinLabel}: ${state.pin}", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Palette.Sun)
            }
        }
    }
}

/** How to show the quiz on a TV: the address of the page the host phone serves, and its QR code. */
@Composable
private fun TvPanel(state: UiState) {
    val t = LocalStrings.current
    var open by rememberSaveable { mutableStateOf(false) }
    // read again when the panel opens: the phone may have joined another network since the quiz started
    val urls = remember(state.tvPort, state.lang, open) { TvNetwork.urls(state.tvPort, "lang=${state.lang.code}") }
    Panel(Modifier.fillMaxWidth().clip(Soft).clickable { open = !open }, tint = Palette.Aqua) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📺", fontSize = 26.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.tvTitle, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    if (state.tvScreens > 0) Text("🟢 " + t.tvShowing(state.tvScreens), fontSize = 13.sp, color = Palette.Mint)
                    else Text(t.tvHint, fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
                }
                Text(if (open) "▲" else "▼", color = Palette.Aqua, fontWeight = FontWeight.Bold)
            }
            if (open) {
                if (urls.isEmpty()) {
                    Text(t.tvNoWifi, fontSize = 14.sp, color = Palette.Sun)
                } else {
                    Text(t.tvHelp, fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f))
                    Text(urls.first().substringBefore("/?"), fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Palette.Aqua)
                    QrCode(
                        urls.first(),
                        Modifier
                            .fillMaxWidth(0.62f)
                            .align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    urls.drop(1).forEach { Text(it.substringBefore("/?"), fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f)) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- a question, and its answer

/** The clock of a question: a ring that empties, with the seconds in the middle. It turns red at the end. */
@Composable
private fun TimerRing(deadline: Long, totalSeconds: Int, stopped: Boolean, modifier: Modifier = Modifier) {
    val time = rememberTime()
    val seconds by remember(deadline, stopped) {
        derivedStateOf {
            time.value
            if (stopped || deadline == 0L) 0 else (((deadline - SystemClock.elapsedRealtime()) + 999) / 1000).coerceIn(0, 999).toInt()
        }
    }
    Box(modifier.size(62.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            time.value
            val left = if (stopped || deadline == 0L) 0f else ((deadline - SystemClock.elapsedRealtime()) / (totalSeconds * 1000f)).coerceIn(0f, 1f)
            val stroke = 7.dp.toPx()
            val inset = Offset(stroke / 2, stroke / 2)
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(Color.White.copy(alpha = 0.14f), 0f, 360f, false, inset, arc, style = Stroke(stroke))
            val color = if (left < 0.25f) Palette.Pink else Palette.Sun
            drawArc(color, -90f, 360f * left, false, inset, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text(if (stopped) "✓" else "$seconds", fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

/** What a music question shows while the song plays: notes that bounce, and what the song is doing on this phone. */
@Composable
private fun SongVisual(state: UiState, asked: Asked, revealed: Boolean) {
    val t = LocalStrings.current
    val time = rememberTime()
    val here = state.quiz?.settings?.musicEverywhere == true || state.isHost
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.height(86.dp)) {
            val playing = here && state.song == SongState.PLAYING
            repeat(7) { i ->
                Box(
                    Modifier
                        .width(14.dp)
                        .graphicsLayer {
                            val beat = if (playing) 0.35f + 0.65f * (0.5f + 0.5f * sin(time.value * (5.5f + i * 0.9f) + i * 1.7f)) else 0.2f
                            scaleY = beat
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                        }
                        .height(80.dp)
                        .background(Palette.avatar(i), RoundedCornerShape(7.dp))
                )
            }
        }
        val status = when {
            !here -> "🔊 ${t.listenHost}"
            state.song == SongState.LOADING -> t.loadingSong
            state.song == SongState.FAILED -> t.noSong
            revealed -> ""
            asked.clip > 0 -> "⚡ ${t.listen} (${asked.clip} s)"
            else -> "🎧 ${t.listen}"
        }
        if (status.isNotEmpty()) Text(status, color = Palette.Lilac, fontSize = 14.sp)
    }
}

@Composable
private fun QuestionScreen(state: UiState, quiz: Quiz, onPick: (Int) -> Unit, onNext: () -> Unit) {
    val t = LocalStrings.current
    val asked = quiz.asked ?: return
    val words = asked.wording(state.lang)
    val revealed = quiz.phase == Phase.REVEAL
    val me = state.me
    val pick = if (revealed) me?.pick else state.myPick

    Page(scroll = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("${asked.topic.emoji} ${t.topicName(asked.topic)}", Palette.avatar(quiz.round))
                Text(
                    "${t.roundOf(quiz.round + 1, quiz.settings.topics.size)} · ${t.questionOf(quiz.number + 1, quiz.settings.perRound)}",
                    fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f),
                )
            }
            if (me != null) {
                Text(t.points(me.score), fontWeight = FontWeight.Bold, color = Palette.Sun, fontSize = 16.sp)
                Spacer(Modifier.width(12.dp))
            }
            TimerRing(state.deadline, asked.seconds, stopped = revealed)
        }

        // what is asked takes the room the answers leave
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            when {
                asked.image != null -> RemoteImage(asked.image, Modifier.size(210.dp))
                asked.audio != null -> SongVisual(state, asked, revealed)
                asked.picture != null -> Text(asked.picture, fontSize = if (asked.picture.length > 8) 54.sp else 84.sp, textAlign = TextAlign.Center, lineHeight = 90.sp)
            }
            Text(words.text, fontSize = if (words.text.length > 70) 21.sp else 25.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (revealed) {
                val (headline, color) = when {
                    me == null -> t.itWas to Palette.Sun
                    me.pick == quiz.correct -> "${t.correct}  +${me.gain}" to Palette.Mint
                    me.pick != null -> "${t.wrong}  ${me.gain}" to Palette.Pink
                    else -> t.noAnswer to Palette.Coral
                }
                Text(headline, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = color)
                quiz.note?.let { Text("🎵 $it", color = Palette.Lilac, textAlign = TextAlign.Center) }
            }
        }

        words.options.forEachIndexed { i, option ->
            val isRight = revealed && i == quiz.correct
            val isMine = pick == i
            val color = when {
                revealed -> if (isRight) Palette.Mint else if (isMine) Palette.Pink else Color(0xFF4A3F7A)
                pick != null -> if (isMine) optionColors[i] else Color(0xFF4A3F7A)
                else -> optionColors[i]
            }
            val faded = if (revealed) !isRight && !isMine else pick != null && !isMine
            Press3D(
                { onPick(i) }, Modifier.fillMaxWidth().heightIn(min = 58.dp),
                // never drawn as disabled (that would hide the colours of the answer); a tap that does not count is ignored
                color = color, radius = 20.dp, depth = 5.dp, cue = null, padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).background(Color.Black.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                        Text(if (isRight) "✓" else if (revealed && isMine) "✗" else optionLetters[i], fontWeight = FontWeight.Bold, color = if (faded) Color.White.copy(alpha = 0.6f) else Palette.Ink)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        option, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (faded) Color.White.copy(alpha = 0.6f) else Palette.Ink, modifier = Modifier.weight(1f),
                    )
                    if (revealed) {
                        // which teams chose this answer
                        Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                            quiz.teams.forEachIndexed { ti, team -> if (team.pick == i) Token(team.name, ti, size = 26.dp) }
                        }
                    }
                }
            }
        }

        when {
            revealed && state.isHost -> PillButton(
                when {
                    !quiz.lastOfRound -> "${t.next}  ▶"
                    quiz.lastRound -> "🏆  ${t.seeFinal}"
                    else -> "📊  ${t.seeScores}"
                },
                onNext, Modifier.fillMaxWidth(), enabled = !state.preparing, color = Palette.Sun,
            )
            revealed -> Text(t.waitHost, color = Palette.Lilac, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
            else -> Text(
                when {
                    me == null -> t.spectator + "  " + t.answeredCount(quiz.answered, quiz.teams.size)
                    pick != null -> "🔒 " + t.locked + "  " + t.answeredCount(quiz.answered, quiz.teams.size)
                    else -> t.answeredCount(quiz.answered, quiz.teams.size)
                },
                color = Palette.Lilac, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- scores

@Composable
private fun Standings(state: UiState, quiz: Quiz, showRound: Boolean) {
    val t = LocalStrings.current
    Engine.standings(quiz.teams).forEach { (place, team) ->
        TeamRow(quiz.teams.indexOf(team), team, mine = team.id == state.myId, leading = placeLabel(place)) {
            Column(horizontalAlignment = Alignment.End) {
                Text(t.points(team.score), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Palette.Sun)
                if (showRound) Text((if (team.roundGain >= 0) "+" else "") + team.roundGain, fontSize = 13.sp, color = if (team.roundGain >= 0) Palette.Mint else Palette.Pink)
            }
        }
    }
}

@Composable
private fun ScoresScreen(state: UiState, quiz: Quiz, onNext: () -> Unit) {
    val t = LocalStrings.current
    Page {
        Text("📊 ${t.scoresTitle(quiz.round + 1)}", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        quiz.topic?.let { Chip("${it.emoji} ${t.topicName(it)}", Palette.avatar(quiz.round)) }
        Standings(state, quiz, showRound = true)
        if (state.isHost && state.tvPort > 0) TvPanel(state)
        quiz.nextTopic?.let { next ->
            if (state.isHost) PillButton(t.nextRound("${next.emoji} ${t.topicName(next)}"), onNext, Modifier.fillMaxWidth(), enabled = !state.preparing, color = Palette.Sun, fontSize = 17.sp)
            else {
                Text(t.nextRound("${next.emoji} ${t.topicName(next)}"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(t.waitHost, color = Palette.Lilac, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun FinalScreen(state: UiState, quiz: Quiz, onAgain: () -> Unit, onLeave: () -> Unit) {
    val t = LocalStrings.current
    val standings = Engine.standings(quiz.teams)
    val winners = standings.filter { it.first == 1 }.map { it.second }
    Page {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Quizzy(Modifier.size(150.dp), mood = 1f)
            Text("🏆 ${t.finalTitle}", color = Palette.Lilac)
            Text(
                if (winners.size == 1) t.wins(winners[0].name) else t.tie,
                fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = Palette.Sun,
            )
        }
        Standings(state, quiz, showRound = false)
        if (state.isHost) PillButton(t.playAgain, onAgain, Modifier.fillMaxWidth(), color = Palette.Sun)
        else Text(t.waitHost, color = Palette.Lilac, fontSize = 14.sp)
        TextButton(onClick = onLeave, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(t.leave, color = Palette.Coral, fontWeight = FontWeight.Bold) }
    }
}

// ---------------------------------------------------------------- rules

@Composable
private fun RulesScreen(onBack: () -> Unit) {
    val t = LocalStrings.current
    Page {
        TextButton(onClick = onBack) { Text("← ${t.back}", color = Palette.Aqua, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        Text("📖 ${t.rulesTitle}", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        t.rulesSections.forEach { section ->
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${section.emoji}  ${section.title}", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Palette.Sun)
                    section.lines.forEach { line ->
                        Row {
                            Text("•", color = Palette.Lilac, modifier = Modifier.width(18.dp))
                            Text(line, color = Color.White.copy(alpha = 0.9f))
                        }
                    }
                }
            }
        }
    }
}
