package com.zepinto.quizada

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zepinto.tvscreen.TvServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

enum class Screen { HOME, JOIN, PLAY }
enum class ClientStatus { IDLE, SEARCHING, CONNECTING, CONNECTED, LOST }
enum class JoinMessage { FAILED, WRONG_PIN, LOCKED, BAD_ADDRESS, NEARBY }

/** A phone asking to connect over Nearby; the host compares [digits] with the other phone and accepts or rejects. */
class PairingRequest(val peerId: String, val peerName: String, val digits: String?, val accept: () -> Unit, val reject: () -> Unit)

data class FoundHost(val id: String, val name: String)

data class UiState(
    val lang: Lang,
    val screen: Screen = Screen.HOME,
    val musicOn: Boolean = true,
    val teamName: String = "",
    /** What this phone is to the quiz: it stays the same when the connection is lost and found again. */
    val myId: String = "",
    val isHost: Boolean = false,
    val hostPlays: Boolean = true,
    /** The quiz as every phone may see it (no answer while a question is open). */
    val quiz: Quiz? = null,
    /** The option this phone's team tapped for the question that is open. */
    val myPick: Int? = null,
    /** When the question's clock runs out, on this phone's SystemClock.elapsedRealtime(). */
    val deadline: Long = 0,
    val song: SongState = SongState.NONE,
    /** The host is fetching the next question (a song has to be looked up first). */
    val preparing: Boolean = false,
    /** How many written questions each topic has (host only, for the lobby). */
    val counts: Map<Topic, Int> = emptyMap(),
    val songCount: Int = 0,

    // host
    val pairing: PairingRequest? = null,
    val pin: String = "",
    val wifiAddresses: List<String> = emptyList(),
    val nearbyActive: Boolean = false,
    val nearbyProblem: Boolean = false,
    /** The port of the TV page (0 when it is not served), and how many screens are showing it. */
    val tvPort: Int = 0,
    val tvScreens: Int = 0,

    // team phone
    val status: ClientStatus = ClientStatus.IDLE,
    val found: List<FoundHost> = emptyList(),
    val pairingDigits: String? = null,
    val joinMessage: JoinMessage? = null,
) {
    val me: Team? get() = quiz?.team(myId)
}

/**
 * Wires the quiz to the links. The host phone owns the quiz, asks the questions and counts the points; the other
 * phones show what they are told and send their team's answers. Everything here runs on the main thread: link
 * callbacks are posted to it first.
 */
class QuizViewModel(app: Application) : AndroidViewModel(app) {
    private val appContext = app.applicationContext
    private val prefs = app.getSharedPreferences("quizada", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val sfx = Sfx(app)
    private val music = Music(app)
    private val songPlayer = SongPlayer { s -> _state.update { it.copy(song = s) } }

    private val suffix: String = prefs.getString(KEY_SUFFIX, null)
        ?: Random.nextInt(0x1000, 0xFFFF).toString(16).uppercase().also { prefs.edit().putString(KEY_SUFFIX, it).apply() }
    private val myId: String = prefs.getString(KEY_ID, null)
        ?: java.util.UUID.randomUUID().toString().take(12).also { prefs.edit().putString(KEY_ID, it).apply() }

    /** What this phone is called to the others. The suffix keeps two phones with the same team name apart. */
    private fun deviceName() = "${_state.value.teamName.ifBlank { (Build.MODEL ?: "Phone").take(18) }}-$suffix"

    private val _state = MutableStateFlow(
        UiState(
            lang = Lang.fromCode(prefs.getString(KEY_LANG, null)) ?: Lang.deviceDefault(),
            musicOn = prefs.getBoolean(KEY_MUSIC, true),
            teamName = prefs.getString(KEY_TEAM, "") ?: "",
            hostPlays = prefs.getBoolean(KEY_HOST_PLAYS, true),
            myId = myId,
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        music.setEnabled(_state.value.musicOn)
        viewModelScope.launch { _state.map { trackFor(it) }.distinctUntilChanged().collect { music.play(it) } }
        // the last five seconds of a question tick, on every phone
        viewModelScope.launch {
            var last = -1L
            while (true) {
                delay(200)
                val st = _state.value
                if (st.screen != Screen.PLAY || st.quiz?.phase != Phase.QUESTION || st.deadline == 0L) { last = -1; continue }
                val left = (st.deadline - SystemClock.elapsedRealtime() + 999) / 1000
                if (left != last && left in 1..5 && st.myPick == null) sfx.play(Cue.TICK, 1f + (5 - left) * 0.05f)
                last = left
            }
        }
    }

    /**
     * The lobby tune in the menus. During a quiz only the host phone plays music, so the phones never play the same
     * tune out of step, and nothing plays over a song that is part of a question.
     */
    private fun trackFor(st: UiState): Music.Track? = when {
        st.screen != Screen.PLAY -> Music.Track.LOBBY
        !st.isHost -> null
        st.quiz?.phase == Phase.LOBBY -> Music.Track.LOBBY
        st.quiz?.asked?.audio != null && (st.quiz.phase == Phase.QUESTION || st.quiz.phase == Phase.REVEAL) -> null
        else -> Music.Track.PARTY
    }

    fun play(cue: Cue, rate: Float = 1f) = sfx.play(cue, rate)

    fun setMusic(on: Boolean) {
        _state.update { it.copy(musicOn = on) }
        music.setEnabled(on)
        prefs.edit().putBoolean(KEY_MUSIC, on).apply()
    }

    fun onPause() {
        music.pause()
        songPlayer.pause()
    }

    fun onResume() {
        music.resume()
        songPlayer.resume()
    }

    fun setLanguage(lang: Lang) {
        sfx.play(Cue.SELECT)
        _state.update { it.copy(lang = lang) }
        prefs.edit().putString(KEY_LANG, lang.code).apply()
        // the TV page follows the host's language
        if (tv != null) quiz?.let(::publish)
    }

    fun setTeamName(name: String) {
        val clean = name.take(Engine.MAX_NAME)
        _state.update { it.copy(teamName = clean) }
        prefs.edit().putString(KEY_TEAM, clean.trim()).apply()
    }

    /** Whatever the quiz now is goes on the screen, with the sounds of what changed. */
    private fun show(next: Quiz, left: Long) {
        val st = _state.value
        val prev = st.quiz
        val newQuestion = next.phase == Phase.QUESTION && (prev?.phase != Phase.QUESTION || prev.asked?.seq != next.asked?.seq)
        var deadline = st.deadline
        var myPick = st.myPick
        if (next.phase == Phase.QUESTION) {
            val fromNow = SystemClock.elapsedRealtime() + left
            // the clock is set when the question arrives; later messages only correct it when it is clearly off
            if (newQuestion || kotlin.math.abs(fromNow - deadline) > 1500) deadline = fromNow
            if (newQuestion) myPick = null
            // a phone that comes back in the middle of a question it had already answered
            if (myPick == null && next.team(myId)?.pick != null) myPick = next.team(myId)?.pick
        } else {
            deadline = 0
            if (next.phase != Phase.REVEAL) myPick = null
        }
        _state.update { it.copy(quiz = next, deadline = deadline, myPick = myPick) }

        val asked = next.asked
        if (newQuestion) {
            sfx.play(Cue.FLIP)
            clipStop?.let(main::removeCallbacks)
            if (asked?.audio != null && (next.settings.musicEverywhere || st.isHost)) {
                songPlayer.play(asked.audio)
                if (asked.clip > 0) {
                    val stop = Runnable { songPlayer.pause() }
                    clipStop = stop
                    main.postDelayed(stop, asked.clip * 1000L + CLIP_LOADING_MS)
                }
            } else {
                songPlayer.stop()
            }
        }
        if (prev?.phase == Phase.QUESTION && next.phase == Phase.REVEAL) {
            clipStop?.let(main::removeCallbacks)
            // now that the answer is out, the whole song may be heard
            if (asked?.audio != null && asked.clip > 0) songPlayer.resume()
            val mine = next.team(myId)
            when {
                mine == null -> sfx.play(Cue.SLIDE)
                mine.gain > 0 -> sfx.play(Cue.CORRECT)
                mine.pick != null -> sfx.play(Cue.ERROR)
                else -> sfx.play(Cue.TIME_UP)
            }
        }
        if (next.phase != Phase.QUESTION && next.phase != Phase.REVEAL) songPlayer.stop()
        if (prev?.phase != next.phase) {
            if (next.phase == Phase.SCORES) sfx.play(Cue.DRUMROLL)
            if (next.phase == Phase.FINAL) sfx.play(Cue.WIN)
        }
        if (next.phase == Phase.LOBBY && prev != null && next.teams.size > prev.teams.size) sfx.play(Cue.POP, 1f + next.teams.size * 0.05f)
    }

    private var clipStop: Runnable? = null

    // ================= host phone =================

    private var quiz: Quiz? = null
    private var source: QuestionSource? = null
    private var lan: LanHostLink? = null
    private var nearbyHost: NearbyHostLink? = null
    private var hostDeadline = 0L
    private var seq = 0
    private var asking: Job? = null

    /** Which team each connected phone is. */
    private val peerTeam = HashMap<String, String>()

    /** Phones already accepted in this quiz, so one that drops out and comes back is not asked about again. */
    private val trusted = HashSet<String>()
    private val timeUp = Runnable { reveal() }

    private fun hostSend(text: String) {
        lan?.send(text)
        nearbyHost?.send(text)
    }

    /** The quiz changed: show it here and tell every phone. */
    private fun publish(q: Quiz) {
        quiz = q
        val left = if (q.phase == Phase.QUESTION) (hostDeadline - SystemClock.elapsedRealtime()).coerceAtLeast(0) else 0
        val public = Engine.public(q)
        // this phone's own team sees its own pick, like every other phone does
        show(public, left)
        val message = Protocol.view(public, left)
        hostSend(message)
        // a TV sees what every team phone sees (no answer while a question is open), in this phone's language
        tv?.publish(Protocol.view(public, left, _state.value.lang))
    }

    // ---------- the quiz on a TV

    private var tv: TvServer? = null

    private fun startTv() {
        stopTv()
        val server = TvServer(
            files = ::tvFile,
            preferredPort = TV_PORT,
            onScreens = { n -> post { _state.update { it.copy(tvScreens = n) } } },
        )
        if (!server.start()) return
        tv = server
        _state.update { it.copy(tvPort = server.port, tvScreens = 0) }
    }

    private fun stopTv() {
        tv?.stop()
        tv = null
        _state.update { it.copy(tvPort = 0, tvScreens = 0) }
    }

    /** The files of the TV page: assets/tv/, and the game's own sound effects. */
    private fun tvFile(name: String): ByteArray? {
        if (name.startsWith("sfx/")) {
            val id = TV_SOUNDS[name.removePrefix("sfx/").removeSuffix(".ogg")] ?: return null
            return appContext.resources.openRawResource(id).use { it.readBytes() }
        }
        return runCatching { appContext.assets.open("tv/" + name).use { it.readBytes() } }.getOrNull()
    }

    private val hostListener = object : HostListener {
        override fun onPairingRequest(peerId: String, peerName: String, digits: String?, accept: () -> Unit, reject: () -> Unit) = post {
            if (peerName in trusted) {
                accept()
                return@post
            }
            _state.update { it.copy(pairing = PairingRequest(peerId, peerName, digits, accept = { accept() }, reject = { reject() })) }
        }

        override fun onConnected(peerId: String, peerName: String) = post {
            _state.update { it.copy(pairing = null) }
            quiz?.let { publish(it) }
        }

        override fun onMessage(peerId: String, text: String) = post {
            val q = quiz ?: return@post
            when (val m = Protocol.parse(text)) {
                is Message.Join -> {
                    if (m.id == myId) return@post
                    peerTeam[peerId] = m.id
                    publish(Engine.join(q, m.id, m.team))
                }
                is Message.Answer -> peerTeam[peerId]?.let { answerFrom(it, m.seq, m.index) }
                is Message.Sync -> publish(q)
                else -> Unit
            }
        }

        override fun onDisconnected(peerId: String) = post {
            _state.update { it.copy(pairing = it.pairing?.takeUnless { p -> p.peerId == peerId }) }
            val team = peerTeam.remove(peerId) ?: return@post
            // the same team may already be back on another connection
            if (team in peerTeam.values) return@post
            val q = quiz ?: return@post
            publish(Engine.offline(q, team))
            checkAllAnswered()
        }

        override fun onError(message: String) = post {
            if (message.startsWith("Nearby")) {
                nearbyHost?.stop()
                nearbyHost = null
                _state.update { it.copy(nearbyActive = false, nearbyProblem = true) }
            }
        }
    }

    private fun loadSource(): QuestionSource {
        fun read(path: String) = runCatching { appContext.assets.open(path).bufferedReader().use { it.readText() } }.getOrDefault("")
        val written = Topic.entries.filter { it.file != null && !it.local }.associateWith { Bank.parseQuestions(it, read("questions/${it.file}.txt")) }
        // traditions and the like: one file per language, about that language's country
        val local = Lang.entries.associateWith { lang ->
            Topic.entries.filter { it.local }.associateWith { Bank.parseQuestions(it, read("questions/${it.file}-${lang.code}.txt")) }
        }
        val songs = Bank.parseSongs(read("songs.txt"))
        _state.update { it.copy(counts = written.mapValues { (_, v) -> v.size }, songCount = songs.size) }
        return QuestionSource(written, songs, Bank.parseCountries(read("countries.txt")), Bank.parseFilms(read("films.txt")), local = local)
    }

    private fun savedSettings(): Settings {
        val topics = prefs.getString(KEY_TOPICS, null)?.split(",")?.mapNotNull { Topic.fromKey(it) }
        return Settings(
            topics = topics ?: Settings().topics,
            perRound = prefs.getInt(KEY_PER_ROUND, 5).takeIf { it in Settings.PER_ROUND } ?: 5,
            seconds = prefs.getInt(KEY_SECONDS, 20).takeIf { it in Settings.SECONDS } ?: 20,
            musicEverywhere = prefs.getBoolean(KEY_EVERYWHERE, true),
        )
    }

    /** This phone becomes the host of a new quiz and starts listening for the other teams. */
    fun createQuiz() {
        val st = _state.value
        if (st.teamName.isBlank()) return
        stopClient()
        stopHost()
        trusted.clear()
        if (source == null) source = loadSource()
        var q = Quiz(System.currentTimeMillis(), savedSettings())
        if (st.hostPlays) q = Engine.join(q, myId, st.teamName)
        val pin = (100_000 + Random.nextInt(900_000)).toString()
        val link = LanHostLink(pin)
        lan = link
        link.start(hostListener)
        startTv()
        _state.update {
            it.copy(
                screen = Screen.PLAY, isHost = true, quiz = null, myPick = null, deadline = 0, pairing = null, pin = pin,
                wifiAddresses = if (link.port == 0) emptyList() else localAddresses().map { a -> "$a:${link.port}" },
                nearbyActive = false, nearbyProblem = false, status = ClientStatus.IDLE,
            )
        }
        sfx.play(Cue.DEAL)
        publish(q)
        if (NearbyPermissions.granted(appContext)) startNearbyHost()
    }

    /** Called once the permissions are granted. */
    fun startNearbyHost() {
        if (nearbyHost != null || quiz == null) return
        val link = NearbyHostLink(appContext, deviceName())
        nearbyHost = link
        link.start(hostListener)
        _state.update { it.copy(nearbyActive = true, nearbyProblem = false) }
    }

    fun nearbyDenied() = _state.update { it.copy(nearbyProblem = true) }

    fun acceptPairing() {
        val request = _state.value.pairing ?: return
        trusted += request.peerName
        request.accept()
        _state.update { it.copy(pairing = null) }
    }

    fun rejectPairing() {
        _state.value.pairing?.reject?.invoke()
        _state.update { it.copy(pairing = null) }
    }

    private fun changeSettings(change: (Settings) -> Settings) {
        val q = quiz ?: return
        if (q.phase != Phase.LOBBY) return
        val s = change(q.settings)
        prefs.edit()
            .putString(KEY_TOPICS, s.topics.joinToString(",") { it.key })
            .putInt(KEY_PER_ROUND, s.perRound).putInt(KEY_SECONDS, s.seconds).putBoolean(KEY_EVERYWHERE, s.musicEverywhere)
            .apply()
        publish(q.copy(settings = s))
    }

    /** A topic goes in at the end of the quiz, or comes out. */
    fun toggleTopic(topic: Topic) {
        val on = topic in (quiz?.settings?.topics ?: return)
        sfx.play(if (on) Cue.REMOVE else Cue.SELECT)
        changeSettings { it.copy(topics = if (on) it.topics - topic else it.topics + topic) }
    }

    fun setPerRound(n: Int) {
        sfx.play(Cue.SELECT)
        changeSettings { it.copy(perRound = n) }
    }

    fun setSeconds(n: Int) {
        sfx.play(Cue.SELECT)
        changeSettings { it.copy(seconds = n) }
    }

    fun setMusicEverywhere(on: Boolean) {
        sfx.play(if (on) Cue.SELECT else Cue.REMOVE)
        changeSettings { it.copy(musicEverywhere = on) }
    }

    /** Whether the host phone is a team too, or only runs the quiz. */
    fun setHostPlays(on: Boolean) {
        val q = quiz ?: return
        if (q.phase != Phase.LOBBY) return
        sfx.play(if (on) Cue.SELECT else Cue.REMOVE)
        prefs.edit().putBoolean(KEY_HOST_PLAYS, on).apply()
        _state.update { it.copy(hostPlays = on) }
        publish(if (on) Engine.join(q, myId, _state.value.teamName) else Engine.remove(q, myId))
    }

    fun startQuiz() {
        val q = quiz ?: return
        if (!Engine.canStart(q)) return
        sfx.play(Cue.GO)
        ask(0, 0)
    }

    /** The host moves the quiz on: the next question, the scores of the round, the final result, or another quiz. */
    fun next() {
        val q = quiz ?: return
        if (asking?.isActive == true) return
        when (q.phase) {
            Phase.REVEAL -> when {
                !q.lastOfRound -> ask(q.round, q.number + 1)
                q.lastRound -> publish(Engine.finish(q))
                else -> publish(Engine.scores(q))
            }
            Phase.SCORES -> ask(q.round + 1, 0)
            Phase.FINAL -> publish(Engine.again(q, System.currentTimeMillis()).let { if (_state.value.hostPlays) Engine.join(it, myId, _state.value.teamName) else it })
            else -> Unit
        }
    }

    /** Takes a question of the round's topic and sends it out. A song is looked up first, so that every phone can play it. */
    private fun ask(round: Int, number: Int) {
        val q = quiz ?: return
        val src = source ?: return
        val topic = q.settings.topics.getOrNull(round) ?: return
        _state.update { it.copy(preparing = true) }
        src.lang = _state.value.lang
        asking = viewModelScope.launch {
            var question = src.draw(topic) ?: src.draw(Topic.MATHS)
            var audio: String? = null
            var image: String? = null
            if (question?.track != null) {
                // two songs are tried; without a network the round asks about a song instead of playing it
                var found = false
                for (attempt in 0 until 2) {
                    val track = question?.track ?: break
                    val info = withContext(Dispatchers.IO) { Deezer.track(track) }
                    val wantsPhoto = question?.show == Show.PHOTO
                    if (info != null && (if (wantsPhoto) info.photo != null else info.preview != null)) {
                        if (wantsPhoto) image = info.photo else audio = info.preview
                        found = true
                        break
                    }
                    if (attempt == 0) question = src.draw(topic)
                }
                if (!found) question = src.withoutAudio()
            }
            _state.update { it.copy(preparing = false) }
            val now = quiz ?: return@launch
            val chosen = question ?: return@launch
            val (asked, right) = chosen.ask(++seq, now.settings.seconds, audio, Random.Default, image)
            main.removeCallbacks(timeUp)
            // a song or a photo takes a moment to arrive on every phone
            val total = asked.seconds * 1000L + if (audio != null || image != null) MEDIA_GRACE_MS else 0
            hostDeadline = SystemClock.elapsedRealtime() + total
            main.postDelayed(timeUp, total)
            publish(Engine.ask(now, round, number, asked, right, chosen.note))
        }
    }

    private fun answerFrom(team: String, seq: Int, index: Int) {
        val q = quiz ?: return
        val after = Engine.answer(q, team, seq, index, hostDeadline - SystemClock.elapsedRealtime())
        if (after === q) return
        publish(after)
        checkAllAnswered()
    }

    private fun checkAllAnswered() {
        val q = quiz ?: return
        if (!Engine.allAnswered(q)) return
        main.removeCallbacks(timeUp)
        main.postDelayed(timeUp, 700)
    }

    private fun reveal() {
        main.removeCallbacks(timeUp)
        val q = quiz ?: return
        if (q.phase == Phase.QUESTION) publish(Engine.reveal(q))
    }

    private fun stopHost() {
        stopTv()
        main.removeCallbacks(timeUp)
        asking?.cancel()
        lan?.stop()
        nearbyHost?.stop()
        lan = null
        nearbyHost = null
        peerTeam.clear()
        quiz = null
    }

    // ================= every phone =================

    /** This phone's team taps an answer. The first tap counts. */
    fun pick(index: Int) {
        val st = _state.value
        val q = st.quiz ?: return
        val asked = q.asked ?: return
        if (q.phase != Phase.QUESTION || st.myPick != null || st.me == null) return
        sfx.play(Cue.SELECT)
        _state.update { it.copy(myPick = index) }
        if (st.isHost) answerFrom(myId, asked.seq, index) else client?.send(Protocol.answer(asked.seq, index))
    }

    /** Out of the quiz and back to the first screen. On the host phone this ends the quiz for everybody. */
    fun leave() {
        stopHost()
        stopClient()
        songPlayer.stop()
        _state.update {
            it.copy(
                screen = Screen.HOME, isHost = false, quiz = null, myPick = null, deadline = 0, pairing = null, preparing = false,
                status = ClientStatus.IDLE, found = emptyList(), pairingDigits = null, joinMessage = null,
            )
        }
    }

    // ================= team phone =================

    private var client: ClientLink? = null
    private var wifiTarget: Pair<String, String?>? = null
    private var reconnectName: String? = null
    private var nearbyStartedAt = 0L
    private val retry = Runnable { reconnect() }

    private fun guestPlaying(st: UiState) = st.screen == Screen.PLAY && !st.isHost

    /** Listens to one particular link. Events from a link that has been replaced or stopped are dropped. */
    private inner class Bound(private val link: ClientLink) : ClientListener {
        override fun onFound(id: String, name: String) = post {
            if (client !== link) return@post
            _state.update { s -> s.copy(found = s.found.filter { it.id != id } + FoundHost(id, name)) }
            // after a lost connection, go back to the same host phone by itself
            val st = _state.value
            if (guestPlaying(st) && st.status == ClientStatus.LOST && name == reconnectName) connectNearby(id, name)
        }

        override fun onLost(id: String) = post {
            if (client !== link) return@post
            _state.update { s -> s.copy(found = s.found.filter { it.id != id }) }
        }

        override fun onPairing(digits: String?) = post {
            if (client !== link) return@post
            _state.update { it.copy(pairingDigits = digits) }
        }

        override fun onConnected() = post {
            if (client !== link) return@post
            main.removeCallbacks(retry)
            _state.update { it.copy(status = ClientStatus.CONNECTED, pairingDigits = null, joinMessage = null, screen = Screen.PLAY, isHost = false) }
            link.send(Protocol.join(myId, _state.value.teamName.trim()))
        }

        override fun onMessage(text: String) = post {
            if (client !== link) return@post
            val view = Protocol.parse(text) as? Message.View ?: return@post
            show(view.quiz, view.left)
        }

        override fun onDisconnected(reason: String) = post {
            if (client !== link) return@post
            _state.update { it.copy(status = ClientStatus.LOST, pairingDigits = null) }
            scheduleReconnect()
        }

        override fun onError(kind: LinkError, detail: String) = post {
            if (client !== link) return@post
            if (guestPlaying(_state.value)) {
                if (kind == LinkError.DENIED && (detail == "pin" || detail == "locked")) {
                    // another quiz is hosted there now: do not keep trying with a PIN that will never work
                    stopClient()
                    songPlayer.stop()
                    _state.update {
                        it.copy(
                            screen = Screen.JOIN, quiz = null, status = ClientStatus.IDLE, found = emptyList(),
                            joinMessage = if (detail == "locked") JoinMessage.LOCKED else JoinMessage.WRONG_PIN,
                        )
                    }
                    return@post
                }
                _state.update { it.copy(status = ClientStatus.LOST) }
                scheduleReconnect()
                return@post
            }
            val message = when {
                detail.startsWith("Nearby") -> JoinMessage.NEARBY
                kind == LinkError.DENIED && detail == "pin" -> JoinMessage.WRONG_PIN
                kind == LinkError.DENIED && detail == "locked" -> JoinMessage.LOCKED
                detail == "address" -> JoinMessage.BAD_ADDRESS
                else -> JoinMessage.FAILED
            }
            _state.update {
                it.copy(
                    status = if (it.found.isEmpty() || message == JoinMessage.NEARBY) ClientStatus.IDLE else ClientStatus.SEARCHING,
                    joinMessage = message, pairingDigits = null,
                )
            }
        }
    }

    fun openJoin() {
        if (_state.value.teamName.isBlank()) return
        stopHost()
        stopClient()
        _state.update { it.copy(screen = Screen.JOIN, isHost = false, quiz = null, status = ClientStatus.IDLE, found = emptyList(), pairingDigits = null, joinMessage = null) }
        if (NearbyPermissions.granted(appContext)) startNearbySearch()
    }

    fun startNearbySearch() {
        stopClient()
        val link = NearbyClientLink(appContext, deviceName())
        client = link
        nearbyStartedAt = SystemClock.elapsedRealtime()
        _state.update { it.copy(status = ClientStatus.SEARCHING, found = emptyList(), joinMessage = null) }
        link.start(Bound(link))
    }

    fun nearbyDeniedOnJoin() = _state.update { it.copy(joinMessage = JoinMessage.NEARBY) }

    fun connectNearby(id: String, name: String) {
        reconnectName = name
        wifiTarget = null
        _state.update { it.copy(status = ClientStatus.CONNECTING, joinMessage = null) }
        client?.connect(id, null)
    }

    fun connectWifi(address: String, pin: String) {
        stopClient()
        if (parseAddress(address) == null) {
            _state.update { it.copy(joinMessage = JoinMessage.BAD_ADDRESS, status = ClientStatus.IDLE, found = emptyList()) }
            return
        }
        wifiTarget = address to pin.trim().ifEmpty { null }
        reconnectName = null
        val link = LanClientLink(deviceName())
        client = link
        link.start(Bound(link))
        // the Nearby search is over, so the hosts it had found cannot be connected to any more
        _state.update { it.copy(status = ClientStatus.CONNECTING, joinMessage = null, found = emptyList()) }
        link.connect(address, wifiTarget?.second)
    }

    /** The connection dropped during a quiz: keep trying until it is back. */
    private fun scheduleReconnect() {
        main.removeCallbacks(retry)
        main.postDelayed(retry, RECONNECT_MS)
    }

    private fun reconnect() {
        val st = _state.value
        if (!guestPlaying(st) || st.status != ClientStatus.LOST) return
        val wifi = wifiTarget
        if (wifi != null) {
            client?.stop()
            val fresh = LanClientLink(deviceName())
            client = fresh
            fresh.start(Bound(fresh))
            fresh.connect(wifi.first, wifi.second)
        } else if (SystemClock.elapsedRealtime() - nearbyStartedAt >= NEARBY_RESTART_MS) {
            // look for the same host phone again; onFound reconnects when it shows up
            val link = NearbyClientLink(appContext, deviceName())
            client?.stop()
            client = link
            nearbyStartedAt = SystemClock.elapsedRealtime()
            _state.update { it.copy(found = emptyList()) }
            link.start(Bound(link))
        }
        scheduleReconnect()
    }

    private fun stopClient() {
        main.removeCallbacks(retry)
        val old = client
        client = null
        old?.stop()
        wifiTarget = null
        reconnectName = null
    }

    private fun post(block: () -> Unit) {
        main.post(block)
    }

    override fun onCleared() {
        stopHost()
        stopClient()
        clipStop?.let(main::removeCallbacks)
        songPlayer.stop()
        sfx.release()
        music.release()
    }

    private companion object {
        const val KEY_LANG = "lang"
        const val KEY_MUSIC = "music"
        const val KEY_TEAM = "team"
        const val KEY_ID = "device_id"
        const val KEY_SUFFIX = "device_suffix"
        const val KEY_HOST_PLAYS = "host_plays"
        const val KEY_TOPICS = "topics"
        const val KEY_PER_ROUND = "per_round"
        const val KEY_SECONDS = "seconds"
        const val KEY_EVERYWHERE = "music_everywhere"
        const val RECONNECT_MS = 3_000L
        const val NEARBY_RESTART_MS = 20_000L
        const val MEDIA_GRACE_MS = 2_000L
        /** The TV page's port when it is free (the Wi-Fi link uses 8770). */
        const val TV_PORT = 8771
        val TV_SOUNDS = mapOf(
            "flip" to R.raw.sfx_flip, "tick" to R.raw.sfx_tick, "timeup" to R.raw.sfx_timeup, "correct" to R.raw.sfx_correct,
            "drumroll" to R.raw.sfx_drumroll, "win" to R.raw.sfx_win, "pop" to R.raw.sfx_pop, "go" to R.raw.sfx_go, "select" to R.raw.sfx_select,
        )
        const val CLIP_LOADING_MS = 1_500L
    }
}
