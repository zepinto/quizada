package com.zepinto.quizada

import kotlin.random.Random

/**
 * The rounds a quiz can have. Those with a [file] are written questions; the others are made up by the game. A [local]
 * topic is about the country of the language played (traditions): it has one file per language, `<file>-<code>.txt`,
 * and the host's language chooses which one is asked.
 */
enum class Topic(val key: String, val emoji: String, val file: String? = null, val local: Boolean = false) {
    MUSIC("music", "🎵"),
    FILM("film", "🎬", "film"),
    HISTORY("history", "🏛️", "history"),
    SCIENCE("science", "🔬", "science"),
    GEO("geo", "🌍", "geo"),
    FLAGS("flags", "🚩"),
    SPORT("sport", "⚽", "sport"),
    NATURE("nature", "🐾", "nature"),
    FOOD("food", "🍕", "food"),
    EMOJI("emoji", "🤔", "emoji"),
    ART("art", "🎨", "art"),
    TECH("tech", "💻", "tech"),
    PORTUGAL("portugal", "🇵🇹", "portugal"),
    BRAZIL("brazil", "🇧🇷", "brazil"),
    ASTRONOMY("astronomy", "🔭", "astronomy"),
    OCEAN("ocean", "🌊", "ocean"),
    WEATHER("weather", "⛅", "weather"),
    GEOLOGY("geology", "🌋", "geology"),
    COMPUTING("computing", "🖥️", "computing"),
    MECHANICS("mechanics", "⚙️", "mechanics"),
    ELECTRONICS("electronics", "🔌", "electronics"),
    TRADITIONS("traditions", "🎉", "traditions", local = true),
    GENERAL("general", "🧠", "general"),
    MATHS("maths", "🧮");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key }
    }
}

/** A question in one language: what is asked and the four answers. */
data class Wording(val text: String, val options: List<String>)

/**
 * A question as it is written: in every language the first option is the right one. [picture] is something big to
 * look at (a flag, a riddle in emojis), [track] the Deezer id of the song to listen to, and [note] what is shown with
 * the answer (the song that was playing).
 */
data class Question(
    val topic: Topic,
    val words: Map<Lang, Wording>,
    val picture: String? = null,
    val track: Long? = null,
    val note: String? = null,
    val show: Show = Show.SONG,
) {
    val key: String get() = (picture ?: "") + words.getValue(Lang.EN).text + (track ?: "")
}

/** What a question with a [Question.track] gives the teams: the song, only its first seconds, or a photo of who performs it. */
enum class Show { SONG, CLIP, PHOTO }

data class Film(val year: Int, val title: Map<Lang, String>)

data class Song(val id: Long, val title: String, val artist: String, val pack: String, val year: Int)

data class Country(val flag: String, val name: Map<Lang, String>, val capital: Map<Lang, String>)

private fun perLang(en: String, pt: String, es: String) = mapOf(Lang.EN to en, Lang.PT to pt, Lang.ES to es)

/** Reads the files in assets. A line that is not right is left out, never a reason to stop. */
object Bank {
    private val emojiPrompt = perLang("Which film is this?", "Que filme é este?", "¿Qué película es esta?")

    /** Blocks of three lines (en, pt, es) separated by an empty line: question | right | wrong | wrong | wrong. */
    fun parseQuestions(topic: Topic, text: String): List<Question> =
        text.replace("\r", "").split(Regex("\n\\s*\n")).mapNotNull { block ->
            val words = HashMap<Lang, Wording>()
            for (line in block.lines()) {
                val l = line.trim()
                if (l.length < 4 || l[2] != ':') continue
                val lang = Lang.fromCode(l.substring(0, 2)) ?: continue
                val parts = l.substring(3).split("|").map { it.trim() }
                if (parts.size != 5 || parts.any { it.isEmpty() } || parts.drop(1).toSet().size != 4) return@mapNotNull null
                words[lang] = Wording(parts[0], parts.drop(1))
            }
            if (words.size != Lang.entries.size) return@mapNotNull null
            if (topic == Topic.EMOJI) {
                // the riddle is the picture; the question is the same for every riddle
                val riddle = words.getValue(Lang.EN).text
                Question(topic, words.mapValues { (lang, w) -> Wording(emojiPrompt.getValue(lang), w.options) }, picture = riddle)
            } else {
                Question(topic, words)
            }
        }

    /** pack|year|id|title|artist, one song per line. */
    fun parseSongs(text: String): List<Song> = text.lines().mapNotNull { line ->
        val p = line.split("|").map { it.trim() }
        if (p.size != 5 || line.startsWith("#")) return@mapNotNull null
        Song(p[2].toLongOrNull() ?: return@mapNotNull null, p[3], p[4], p[0], p[1].toIntOrNull() ?: return@mapNotNull null)
    }

    /** year|English title|title in Portugal|title in Spain. */
    fun parseFilms(text: String): List<Film> = text.lines().mapNotNull { line ->
        val p = line.split("|").map { it.trim() }
        if (p.size != 4 || line.startsWith("#") || p.any { it.isEmpty() }) return@mapNotNull null
        Film(p[0].toIntOrNull() ?: return@mapNotNull null, perLang(p[1], p[2], p[3]))
    }

    /** flag|English|Português|Español|capital (en)|capital (pt)|capital (es). */
    fun parseCountries(text: String): List<Country> = text.lines().mapNotNull { line ->
        val p = line.split("|").map { it.trim() }
        if (p.size != 7 || line.startsWith("#") || p.any { it.isEmpty() }) return@mapNotNull null
        Country(p[0], perLang(p[1], p[2], p[3]), perLang(p[4], p[5], p[6]))
    }
}

/** The questions the game makes up by itself: songs to recognise, flags and capitals, sums. */
object Generate {
    private fun same(text: Map<Lang, String>, options: List<String>) = text.mapValues { (_, t) -> Wording(t, options) }

    private fun years(right: Int, rng: Random): List<String> {
        val years = LinkedHashSet<Int>().apply { add(right) }
        while (years.size < 4) {
            val y = right + listOf(-11, -8, -6, -4, -3, 3, 4, 6, 8, 11).random(rng)
            if (y in 1930..2025) years += y
        }
        return years.map { it.toString() }
    }

    /**
     * A question about a song: listen and say which song it is, who performs it or what year it is from (sometimes
     * with only the first seconds of it), or look at a photo and say who it is. The wrong answers are of the same style.
     */
    fun music(songs: List<Song>, rng: Random): Question? {
        if (songs.size < 8) return null
        val song = songs[rng.nextInt(songs.size)]
        val pool = songs.filter { it.pack == song.pack }.ifEmpty { songs }.shuffled(rng)
        val note = "${song.title} · ${song.artist} (${song.year})"
        val artists = pool.map { it.artist }.filter { !it.equals(song.artist, true) }.distinctBy { it.lowercase() }.take(3)
        val sound = if (rng.nextInt(3) == 0) Show.CLIP else Show.SONG
        return when (rng.nextInt(10)) {
            0, 1, 2, 3 -> {
                val wrong = pool.filter { !it.title.equals(song.title, true) && !it.artist.equals(song.artist, true) }.distinctBy { it.title.lowercase() }.take(3)
                if (wrong.size < 3) return null
                Question(
                    Topic.MUSIC,
                    same(perLang("Which song is this?", "Que música é esta?", "¿Qué canción es esta?"), listOf(song.title) + wrong.map { it.title }),
                    track = song.id, note = note, show = sound,
                )
            }
            4, 5 -> {
                if (artists.size < 3) return null
                Question(
                    Topic.MUSIC,
                    same(perLang("Who performs this song?", "Quem canta esta música?", "¿Quién interpreta esta canción?"), listOf(song.artist) + artists),
                    track = song.id, note = note, show = sound,
                )
            }
            6, 7 -> Question(
                Topic.MUSIC,
                same(perLang("What year is this song from?", "De que ano é esta música?", "¿De qué año es esta canción?"), years(song.year, rng)),
                track = song.id, note = note, show = Show.SONG,
            )
            else -> {
                if (artists.size < 3) return null
                Question(
                    Topic.MUSIC,
                    same(perLang("Who is this?", "Quem é?", "¿Quién es?"), listOf(song.artist) + artists),
                    track = song.id, note = song.artist, show = Show.PHOTO,
                )
            }
        }
    }

    /** The year a famous film came out. */
    fun filmYear(films: List<Film>, rng: Random): Question? {
        val film = films.randomOrNull(rng) ?: return null
        val options = years(film.year, rng)
        val words = mapOf(
            Lang.EN to Wording("What year did “${film.title.getValue(Lang.EN)}” come out?", options),
            Lang.PT to Wording("Em que ano estreou “${film.title.getValue(Lang.PT)}”?", options),
            Lang.ES to Wording("¿En qué año se estrenó “${film.title.getValue(Lang.ES)}”?", options),
        )
        return Question(Topic.FILM, words, picture = "🎬")
    }

    /** A music question for when the song cannot be played (no network): the year it came out. */
    fun songYear(songs: List<Song>, rng: Random): Question? {
        if (songs.isEmpty()) return null
        val song = songs[rng.nextInt(songs.size)]
        val text = perLang(
            "In which year did “${song.title}” by ${song.artist} come out?",
            "Em que ano saiu “${song.title}”, de ${song.artist}?",
            "¿En qué año salió “${song.title}”, de ${song.artist}?",
        )
        return Question(Topic.MUSIC, same(text, years(song.year, rng)), picture = "🎵", note = "${song.title} · ${song.artist}")
    }

    fun flag(countries: List<Country>, rng: Random): Question? {
        if (countries.size < 4) return null
        val four = countries.shuffled(rng).take(4)
        val prompt = perLang("Which country has this flag?", "De que país é esta bandeira?", "¿De qué país es esta bandera?")
        return Question(Topic.FLAGS, prompt.mapValues { (lang, t) -> Wording(t, four.map { it.name.getValue(lang) }) }, picture = four[0].flag)
    }

    fun capital(countries: List<Country>, rng: Random): Question? {
        if (countries.size < 4) return null
        val four = countries.shuffled(rng).distinctBy { it.capital.getValue(Lang.EN) }.take(4)
        val c = four[0]
        val prompt = perLang(
            "What is the capital of ${c.name.getValue(Lang.EN)}?",
            "Qual é a capital de: ${c.name.getValue(Lang.PT)}?",
            "¿Cuál es la capital de: ${c.name.getValue(Lang.ES)}?",
        )
        return Question(Topic.FLAGS, prompt.mapValues { (lang, t) -> Wording(t, four.map { it.capital.getValue(lang) }) }, picture = c.flag)
    }

    /** A sum to do in the head. The wrong answers are near the right one, so guessing by size does not work. */
    fun maths(rng: Random): Question {
        val text: Map<Lang, String>
        val right: Int
        when (rng.nextInt(4)) {
            0 -> {
                val a = rng.nextInt(6, 20); val b = rng.nextInt(3, 10)
                right = a * b
                text = perLang("$a × $b = ?", "$a × $b = ?", "$a × $b = ?")
            }
            1 -> {
                val a = rng.nextInt(120, 900); val b = rng.nextInt(40, 400); val c = rng.nextInt(15, 110)
                right = a + b - c
                text = perLang("$a + $b − $c = ?", "$a + $b − $c = ?", "$a + $b − $c = ?")
            }
            2 -> {
                val pct = listOf(10, 20, 25, 30, 50, 75).random(rng)
                val of = rng.nextInt(2, 25) * 20
                right = of * pct / 100
                text = perLang("$pct% of $of = ?", "$pct% de $of = ?", "$pct% de $of = ?")
            }
            else -> {
                val a = rng.nextInt(11, 26)
                right = a * a
                text = perLang("$a squared = ?", "$a ao quadrado = ?", "$a al cuadrado = ?")
            }
        }
        val options = LinkedHashSet<Int>().apply { add(right) }
        val steps = listOf(1, 2, 3, 4, 5, 6, 8, 10, 12, 20)
        while (options.size < 4) {
            val v = right + steps.random(rng) * (if (rng.nextBoolean()) 1 else -1)
            if (v > 0) options += v
        }
        return Question(Topic.MATHS, same(text, options.map { it.toString() }))
    }
}

/** Where the host takes its questions from. A written question is not asked twice until the whole topic has been. */
class QuestionSource(
    private val written: Map<Topic, List<Question>>,
    private val songs: List<Song>,
    private val countries: List<Country>,
    private val films: List<Film> = emptyList(),
    private val rng: Random = Random.Default,
    /** The questions of the [Topic.local] topics, for each language. */
    private val local: Map<Lang, Map<Topic, List<Question>>> = emptyMap(),
) {
    private val used = HashSet<String>()

    /** The host's language: it chooses the country of the [Topic.local] topics. */
    var lang: Lang = Lang.EN

    fun count(topic: Topic): Int = written[topic]?.size ?: 0

    fun draw(topic: Topic): Question? = when (topic) {
        Topic.MUSIC -> fresh { Generate.music(songs, rng) }
        Topic.FLAGS -> fresh { if (rng.nextInt(3) == 0) Generate.capital(countries, rng) else Generate.flag(countries, rng) }
        Topic.MATHS -> fresh { Generate.maths(rng) }
        // one film question in four asks for the year of a film
        Topic.FILM -> if (films.isNotEmpty() && rng.nextInt(4) == 0) fresh { Generate.filmYear(films, rng) } else written(topic)
        else -> written(topic)
    }

    private fun written(topic: Topic): Question? {
        val all = if (topic.local) local[lang]?.get(topic).orEmpty().ifEmpty { local[Lang.EN]?.get(topic).orEmpty() } else written[topic].orEmpty()
        var left = all.filter { it.key !in used }
        if (left.isEmpty()) {
            used.removeAll(all.map { it.key }.toSet())
            left = all
        }
        return left.randomOrNull(rng)?.also { used += it.key }
    }

    /** The song that could not be played is replaced by a question about a song's year. */
    fun withoutAudio(): Question? = Generate.songYear(songs, rng)

    private fun fresh(make: () -> Question?): Question? {
        repeat(20) {
            val q = make() ?: return@repeat
            if (used.add(q.key)) return q
        }
        return make()
    }
}

/** A question on its way to the phones: the options are in the order they are shown, and the right one is not marked. */
data class Asked(
    val seq: Int,
    val topic: Topic,
    val picture: String?,
    val words: Map<Lang, Wording>,
    /** Where the song is streamed from, when there is one. */
    val audio: String?,
    val seconds: Int,
    /** A photo to show (an address on the internet), when there is one. */
    val image: String? = null,
    /** How many seconds of the song are played; 0 is all of it. */
    val clip: Int = 0,
) {
    fun wording(lang: Lang) = words[lang] ?: words.getValue(Lang.EN)
}

/** Shuffles the options (the same way in every language) and says where the right one went. */
fun Question.ask(seq: Int, seconds: Int, audio: String?, rng: Random, image: String? = null): Pair<Asked, Int> {
    val order = (0 until 4).shuffled(rng)
    val shown = words.mapValues { (_, w) -> Wording(w.text, order.map { w.options[it] }) }
    return Asked(seq, topic, picture, shown, audio, seconds, image, if (audio != null && show == Show.CLIP) CLIP_SECONDS else 0) to order.indexOf(0)
}

/** A short clip is the first seconds of the song, and then silence. */
const val CLIP_SECONDS = 6

data class Team(
    val id: String,
    val name: String,
    val score: Int = 0,
    val online: Boolean = true,
    /** The option chosen for the question being asked; [HIDDEN] on the other phones until the answer is shown. */
    val pick: Int? = null,
    /** How much of the clock was left when the answer came in, in milliseconds. */
    val pickLeft: Long = 0,
    /** Points won with the last question, and in the round so far. */
    val gain: Int = 0,
    val roundGain: Int = 0,
) {
    companion object {
        const val HIDDEN = 9
    }
}

data class Settings(
    val topics: List<Topic> = listOf(Topic.MUSIC, Topic.FILM, Topic.SCIENCE, Topic.FLAGS, Topic.HISTORY),
    val perRound: Int = 5,
    val seconds: Int = 20,
    /** The song plays on every phone, or only on the host's (for a small table where one phone is enough). */
    val musicEverywhere: Boolean = true,
) {
    companion object {
        val PER_ROUND = listOf(3, 5, 8)
        val SECONDS = listOf(15, 20, 30)
    }
}

enum class Phase { LOBBY, QUESTION, REVEAL, SCORES, FINAL }

/** The whole quiz as the host knows it. The phones get the same thing, without the answer while a question is open. */
data class Quiz(
    val gameId: Long,
    val settings: Settings = Settings(),
    val phase: Phase = Phase.LOBBY,
    val teams: List<Team> = emptyList(),
    /** Round and question being played, both counted from 0. */
    val round: Int = 0,
    val number: Int = 0,
    val asked: Asked? = null,
    /** Which option is right: -1 until the answer is shown. */
    val correct: Int = -1,
    val note: String? = null,
) {
    val topic: Topic? get() = settings.topics.getOrNull(round)
    val nextTopic: Topic? get() = settings.topics.getOrNull(round + 1)
    val lastOfRound: Boolean get() = number >= settings.perRound - 1
    val lastRound: Boolean get() = round >= settings.topics.size - 1
    fun team(id: String) = teams.firstOrNull { it.id == id }
    val answered: Int get() = teams.count { it.pick != null }
}

/** The rules. Every function returns the quiz after the move; a move that is not allowed returns it unchanged. */
object Engine {
    const val MAX_TEAMS = 12
    const val MAX_NAME = 18
    /** What a right answer is worth for the first team to give it, the second, the third; after that, [LATE_POINTS]. */
    val ORDER_POINTS = listOf(10, 8, 6)
    const val LATE_POINTS = 5

    /** What a wrong answer costs. Not answering costs nothing. */
    const val WRONG_POINTS = -3

    /** A team arrives, or comes back after losing the connection (it keeps its points). */
    fun join(q: Quiz, id: String, rawName: String): Quiz {
        val wanted = rawName.trim().take(MAX_NAME).ifEmpty { "?" }
        val known = q.team(id)
        if (known == null && q.teams.size >= MAX_TEAMS) return q
        // two teams never have the same name: the second one gets a number
        var name = wanted
        var n = 2
        while (q.teams.any { it.id != id && it.name.equals(name, ignoreCase = true) }) name = "${wanted.take(MAX_NAME - 2)} ${n++}"
        return if (known != null) q.copy(teams = q.teams.map { if (it.id == id) it.copy(name = name, online = true) else it })
        else q.copy(teams = q.teams + Team(id, name))
    }

    /** A phone went away. Before the quiz starts its team leaves; during it, the team stays on the board. */
    fun offline(q: Quiz, id: String): Quiz =
        if (q.phase == Phase.LOBBY) q.copy(teams = q.teams.filter { it.id != id })
        else q.copy(teams = q.teams.map { if (it.id == id) it.copy(online = false) else it })

    fun remove(q: Quiz, id: String): Quiz = q.copy(teams = q.teams.filter { it.id != id })

    fun canStart(q: Quiz) = q.phase == Phase.LOBBY && q.teams.isNotEmpty() && q.settings.topics.isNotEmpty()

    /** The question for [round] and [number] goes out. */
    fun ask(q: Quiz, round: Int, number: Int, asked: Asked, correct: Int, note: String?): Quiz {
        val first = round == 0 && number == 0
        return q.copy(
            phase = Phase.QUESTION, round = round, number = number, asked = asked, correct = correct, note = note,
            teams = q.teams.map {
                it.copy(pick = null, pickLeft = 0, gain = 0, roundGain = if (number == 0) 0 else it.roundGain, score = if (first) 0 else it.score)
            },
        )
    }

    /** A team's answer: the first one counts, and only for the question that is open. */
    fun answer(q: Quiz, id: String, seq: Int, index: Int, leftMs: Long): Quiz {
        val asked = q.asked ?: return q
        if (q.phase != Phase.QUESTION || asked.seq != seq || index !in 0..3) return q
        val team = q.team(id) ?: return q
        if (team.pick != null) return q
        return q.copy(teams = q.teams.map { if (it.id == id) it.copy(pick = index, pickLeft = leftMs.coerceIn(0, asked.seconds * 1000L)) else it })
    }

    /** Every team that is connected has answered: no need to wait for the clock. */
    fun allAnswered(q: Quiz): Boolean = q.phase == Phase.QUESTION && q.teams.any { it.online } && q.teams.filter { it.online }.all { it.pick != null }

    /** [place] 0 is the first team to answer right. */
    fun points(place: Int): Int = ORDER_POINTS.getOrElse(place) { LATE_POINTS }

    /**
     * The answer is shown and the points are given: the teams that got it right score by the order in which they
     * answered (teams that answered in the same instant share the place), a wrong answer loses points.
     */
    fun reveal(q: Quiz): Quiz {
        if (q.asked == null || q.phase != Phase.QUESTION) return q
        val right = q.teams.filter { it.pick == q.correct }
        return q.copy(
            phase = Phase.REVEAL,
            teams = q.teams.map { t ->
                val gain = when (t.pick) {
                    null -> 0
                    q.correct -> points(right.count { it.pickLeft > t.pickLeft })
                    else -> WRONG_POINTS
                }
                t.copy(gain = gain, roundGain = t.roundGain + gain, score = t.score + gain)
            },
        )
    }

    fun scores(q: Quiz): Quiz = if (q.phase == Phase.REVEAL) q.copy(phase = Phase.SCORES) else q

    fun finish(q: Quiz): Quiz = if (q.phase == Phase.REVEAL || q.phase == Phase.SCORES) q.copy(phase = Phase.FINAL) else q

    /** Back to the lobby with the same teams, for another quiz. */
    fun again(q: Quiz, gameId: Long): Quiz = Quiz(gameId, q.settings, teams = q.teams.filter { it.online }.map { Team(it.id, it.name) })

    /** The teams from first to last, each with its place; teams with the same points share a place. */
    fun standings(teams: List<Team>): List<Pair<Int, Team>> {
        val sorted = teams.sortedWith(compareByDescending<Team> { it.score }.thenBy { it.name.lowercase() })
        return sorted.map { t -> (sorted.count { it.score > t.score } + 1) to t }
    }

    /** What the other phones may know: while the question is open, neither the answer nor what the others chose. */
    fun public(q: Quiz): Quiz =
        if (q.phase != Phase.QUESTION) q
        else q.copy(correct = -1, note = null, teams = q.teams.map { if (it.pick != null) it.copy(pick = Team.HIDDEN, pickLeft = 0) else it })
}
