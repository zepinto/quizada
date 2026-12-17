package com.zepinto.quizada

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class QuizTest {
    private val assets = File("src/main/assets")
    private val sample = "en: Red planet? | Mars | Venus | Jupiter | Mercury\npt: Planeta vermelho? | Marte | Vénus | Júpiter | Mercúrio\nes: ¿Planeta rojo? | Marte | Venus | Júpiter | Mercurio\n\n" +
        "en: broken | a | b\npt: x | a | b | c | d\nes: x | a | b | c | d\n"

    private fun asked(seq: Int = 1) = Bank.parseQuestions(Topic.SCIENCE, sample).single().ask(seq, 20, null, Random(3))

    private fun playing(vararg ids: String): Quiz {
        var q = Quiz(1)
        ids.forEach { q = Engine.join(q, it, "Team $it") }
        val (a, right) = asked()
        return Engine.ask(q, 0, 0, a, right, null)
    }

    @Test fun aQuestionNeedsThreeLanguagesAndFiveFields() {
        val all = Bank.parseQuestions(Topic.SCIENCE, sample)
        assertEquals(1, all.size)
        assertEquals("Marte", all[0].words.getValue(Lang.PT).options[0])
    }

    @Test fun optionsAreShuffledTheSameWayInEveryLanguage() {
        val q = Bank.parseQuestions(Topic.SCIENCE, sample).single()
        repeat(20) { seed ->
            val (a, right) = q.ask(seed, 20, null, Random(seed))
            assertEquals("Mars", a.wording(Lang.EN).options[right])
            assertEquals("Marte", a.wording(Lang.PT).options[right])
            assertEquals(4, a.wording(Lang.ES).options.toSet().size)
        }
    }

    @Test fun everyWrittenTopicHasQuestionsAndNoBrokenOnes() {
        val files = Topic.entries.filter { it.file != null }.flatMap { topic ->
            if (topic.local) Lang.entries.map { topic to "${topic.file}-${it.code}" } else listOf(topic to topic.file!!)
        }
        for ((topic, file) in files) {
            val text = File(assets, "questions/$file.txt").readText()
            val blocks = text.trim().split(Regex("\n\\s*\n")).size
            val parsed = Bank.parseQuestions(topic, text)
            assertEquals("$file: every block must parse", blocks, parsed.size)
            assertTrue("$file has too few questions", parsed.size >= 20)
            assertEquals("$file has a question twice", parsed.size, parsed.map { it.key }.toSet().size)
        }
    }

    @Test fun songsCountriesAndFilmsAreRead() {
        assertTrue(Bank.parseSongs(File(assets, "songs.txt").readText()).size > 300)
        val countries = Bank.parseCountries(File(assets, "countries.txt").readText())
        assertTrue(countries.size >= 50)
        assertEquals(countries.size, countries.map { it.flag }.toSet().size)
        assertTrue(Bank.parseFilms(File(assets, "films.txt").readText()).size >= 50)
    }

    @Test fun madeUpQuestionsHaveFourDifferentAnswers() {
        val songs = Bank.parseSongs(File(assets, "songs.txt").readText())
        val countries = Bank.parseCountries(File(assets, "countries.txt").readText())
        val films = Bank.parseFilms(File(assets, "films.txt").readText())
        val rng = Random(7)
        repeat(400) {
            val made = listOfNotNull(
                Generate.music(songs, rng), Generate.songYear(songs, rng), Generate.flag(countries, rng),
                Generate.capital(countries, rng), Generate.maths(rng), Generate.filmYear(films, rng),
            )
            for (q in made) for (lang in Lang.entries) assertEquals(q.toString(), 4, q.words.getValue(lang).options.toSet().size)
        }
    }

    @Test fun twoTeamsNeverShareAName() {
        var q = Quiz(1)
        q = Engine.join(q, "a", "Os Sabichões")
        q = Engine.join(q, "b", "os sabichões")
        assertEquals(listOf("Os Sabichões", "os sabichões 2"), q.teams.map { it.name })
        // the same phone coming back is the same team
        assertEquals(2, Engine.join(q, "a", "Os Sabichões").teams.size)
    }

    @Test fun rightAnswersScoreByOrderAndWrongOnesLosePoints() {
        var q = playing("a", "b", "c", "d")
        val right = q.correct
        val wrong = (right + 1) % 4
        q = Engine.answer(q, "b", 1, right, 15_000)
        q = Engine.answer(q, "a", 1, right, 9_000)
        q = Engine.answer(q, "c", 1, wrong, 18_000)
        // only the first answer of a team counts
        q = Engine.answer(q, "c", 1, right, 17_000)
        q = Engine.reveal(q)
        assertEquals(Phase.REVEAL, q.phase)
        assertEquals(mapOf("a" to 8, "b" to 10, "c" to -3, "d" to 0), q.teams.associate { it.id to it.score })
    }

    @Test fun answersForAnotherQuestionAreIgnored() {
        val q = playing("a")
        assertNull(Engine.answer(q, "a", 99, 0, 1000).team("a")!!.pick)
        assertNull(Engine.answer(q, "zz", 1, 0, 1000).team("a")!!.pick)
        assertNotNull(Engine.answer(q, "a", 1, 0, 1000).team("a")!!.pick)
    }

    @Test fun everybodyAnsweredOnlyCountsTeamsThatAreConnected() {
        var q = playing("a", "b")
        q = Engine.answer(q, "a", 1, 0, 1000)
        assertTrue(!Engine.allAnswered(q))
        q = Engine.offline(q, "b")
        assertTrue(Engine.allAnswered(q))
        assertEquals(2, q.teams.size)
    }

    @Test fun thePhonesDoNotGetTheAnswerWhileTheQuestionIsOpen() {
        var q = playing("a", "b")
        q = Engine.answer(q, "a", 1, q.correct, 1000)
        val public = Engine.public(q)
        assertEquals(-1, public.correct)
        assertEquals(Team.HIDDEN, public.team("a")!!.pick)
        assertNull(public.team("b")!!.pick)
        assertEquals(q.correct, Engine.public(Engine.reveal(q)).correct)
    }

    @Test fun aViewSurvivesTheWire() {
        var q = playing("a", "b")
        q = Engine.reveal(Engine.answer(q, "a", 1, q.correct, 1000)).copy(note = "Song · Artist")
        val back = Protocol.parse(Protocol.view(q, 1234)) as Message.View
        assertEquals(1234, back.left)
        assertEquals(q.copy(teams = q.teams.map { it.copy(pickLeft = 0) }), back.quiz)
        assertEquals(Message.Join("id1", "Nós"), Protocol.parse(Protocol.join("id1", "Nós")))
        assertEquals(Message.Answer(3, 2), Protocol.parse(Protocol.answer(3, 2)))
        assertNull(Protocol.parse("not json"))
    }

    @Test fun teamsWithTheSamePointsShareAPlace() {
        val teams = listOf(Team("a", "A", 20), Team("b", "B", 30), Team("c", "C", 20), Team("d", "D", 5))
        assertEquals(listOf(1 to "B", 2 to "A", 2 to "C", 4 to "D"), Engine.standings(teams).map { it.first to it.second.name })
    }

    @Test fun aNewQuizKeepsTheTeamsAndForgetsThePoints() {
        var q = playing("a", "b")
        q = Engine.finish(Engine.reveal(Engine.answer(q, "a", 1, q.correct, 1000)))
        assertEquals(Phase.FINAL, q.phase)
        val again = Engine.again(q, 2)
        assertEquals(Phase.LOBBY, again.phase)
        assertEquals(listOf(0, 0), again.teams.map { it.score })
    }

    @Test fun traditionsAreAboutTheHostsCountry() {
        fun read(lang: Lang) = Bank.parseQuestions(Topic.TRADITIONS, File(assets, "questions/traditions-${lang.code}.txt").readText())
        val local = Lang.entries.associateWith { mapOf(Topic.TRADITIONS to read(it)) }
        val src = QuestionSource(emptyMap(), emptyList(), emptyList(), rng = Random(5), local = local)
        for (lang in Lang.entries) {
            src.lang = lang
            val keys = local.getValue(lang).getValue(Topic.TRADITIONS).map { it.key }.toSet()
            repeat(10) { assertTrue(src.draw(Topic.TRADITIONS)!!.key in keys) }
        }
    }
}
