package com.zepinto.quizada

import org.json.JSONArray
import org.json.JSONObject

/** What the phones say to each other: one JSON object per message. */
sealed interface Message {
    data class Hello(val pin: String?, val name: String) : Message
    data object Welcome : Message
    data class Denied(val reason: String) : Message
    data object Ping : Message

    /** A team phone asks for the quiz as it is now. */
    data object Sync : Message

    /** A team phone says which team it is. [id] stays the same when the phone loses the connection and comes back. */
    data class Join(val id: String, val team: String) : Message
    data class Answer(val seq: Int, val index: Int) : Message

    /** The host tells everybody how the quiz stands; [left] is how much of the question's clock remains. */
    data class View(val quiz: Quiz, val left: Long) : Message
}

object Protocol {
    const val VERSION = 1

    fun hello(pin: String?, name: String) = JSONObject().put("t", "hello").put("v", VERSION).put("name", name).apply { if (pin != null) put("pin", pin) }.toString()
    fun welcome() = JSONObject().put("t", "welcome").toString()
    fun denied(reason: String) = JSONObject().put("t", "denied").put("why", reason).toString()
    fun ping() = JSONObject().put("t", "ping").toString()
    fun sync() = JSONObject().put("t", "sync").toString()
    fun join(id: String, team: String) = JSONObject().put("t", "join").put("id", id).put("team", team).toString()
    fun answer(seq: Int, index: Int) = JSONObject().put("t", "answer").put("q", seq).put("i", index).toString()
    /** What the phones and the TV are shown; the TV is also told the host's [lang], which its page follows. */
    fun view(quiz: Quiz, left: Long, lang: Lang? = null): String = JSONObject().put("t", "view").put("left", left).put("quiz", quizJson(quiz))
        .apply { if (lang != null) put("lang", lang.code) }.toString()

    fun parse(text: String): Message? = try {
        val o = JSONObject(text)
        when (o.optString("t")) {
            "hello" -> Message.Hello(if (o.has("pin")) o.getString("pin") else null, o.optString("name"))
            "welcome" -> Message.Welcome
            "denied" -> Message.Denied(o.optString("why"))
            "ping" -> Message.Ping
            "sync" -> Message.Sync
            "join" -> Message.Join(o.getString("id").take(40), o.optString("team"))
            "answer" -> Message.Answer(o.getInt("q"), o.getInt("i"))
            "view" -> Message.View(quizFrom(o.getJSONObject("quiz")), o.optLong("left"))
            else -> null
        }
    } catch (_: Exception) {
        null
    }

    private fun quizJson(q: Quiz) = JSONObject()
        .put("id", q.gameId)
        .put("phase", q.phase.name)
        .put("round", q.round)
        .put("number", q.number)
        .put("correct", q.correct)
        .apply { if (q.note != null) put("note", q.note) }
        .put("settings", JSONObject()
            .put("topics", JSONArray(q.settings.topics.map { it.key }))
            .put("per", q.settings.perRound)
            .put("seconds", q.settings.seconds)
            .put("everywhere", q.settings.musicEverywhere))
        .put("teams", JSONArray(q.teams.map { t ->
            JSONObject().put("id", t.id).put("name", t.name).put("score", t.score).put("on", t.online)
                .put("gain", t.gain).put("round", t.roundGain).apply { if (t.pick != null) put("pick", t.pick) }
        }))
        .apply {
            q.asked?.let { a ->
                put("asked", JSONObject()
                    .put("seq", a.seq)
                    .put("topic", a.topic.key)
                    .put("seconds", a.seconds)
                    .apply { if (a.picture != null) put("picture", a.picture) }
                    .apply { if (a.audio != null) put("audio", a.audio) }
                    .apply { if (a.image != null) put("image", a.image) }
                    .put("clip", a.clip)
                    .put("words", JSONObject().apply {
                        a.words.forEach { (lang, w) -> put(lang.code, JSONObject().put("text", w.text).put("options", JSONArray(w.options))) }
                    }))
            }
        }

    private fun quizFrom(o: JSONObject): Quiz {
        val s = o.getJSONObject("settings")
        val topics = s.getJSONArray("topics").let { a -> (0 until a.length()).mapNotNull { Topic.fromKey(a.getString(it)) } }
        val teams = o.getJSONArray("teams").let { a ->
            (0 until a.length()).map { i ->
                val t = a.getJSONObject(i)
                Team(
                    id = t.getString("id"), name = t.getString("name"), score = t.optInt("score"), online = t.optBoolean("on", true),
                    pick = if (t.has("pick")) t.getInt("pick") else null, gain = t.optInt("gain"), roundGain = t.optInt("round"),
                )
            }
        }
        val asked = o.optJSONObject("asked")?.let { a ->
            val words = HashMap<Lang, Wording>()
            val w = a.getJSONObject("words")
            for (lang in Lang.entries) {
                val x = w.optJSONObject(lang.code) ?: continue
                val options = x.getJSONArray("options")
                words[lang] = Wording(x.getString("text"), (0 until options.length()).map { options.getString(it) })
            }
            require(words.containsKey(Lang.EN) && words.values.all { it.options.size == 4 })
            Asked(
                seq = a.getInt("seq"),
                topic = Topic.fromKey(a.getString("topic")) ?: Topic.FILM,
                picture = if (a.has("picture")) a.getString("picture") else null,
                words = words,
                audio = if (a.has("audio")) a.getString("audio") else null,
                seconds = a.optInt("seconds", 20).coerceIn(5, 120),
                image = if (a.has("image")) a.getString("image") else null,
                clip = a.optInt("clip"),
            )
        }
        return Quiz(
            gameId = o.optLong("id"),
            settings = Settings(topics, s.optInt("per", 5), s.optInt("seconds", 20), s.optBoolean("everywhere", true)),
            phase = Phase.valueOf(o.getString("phase")),
            teams = teams,
            round = o.optInt("round"),
            number = o.optInt("number"),
            asked = asked,
            correct = o.optInt("correct", -1),
            note = if (o.has("note")) o.getString("note") else null,
        )
    }
}
