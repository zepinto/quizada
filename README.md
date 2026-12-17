# Quizada

A pub quiz for teams, each with its own phone. One phone creates the quiz and the others join it; every question
appears on all the phones at the same moment, with four answers and a clock. The first team to answer right gets the
most points, and a wrong answer costs some. English, European Portuguese and Spanish: every phone shows the questions
in its own language.

## How it plays

1. Every team gives itself a name on its phone. One team taps **Create a quiz**, the others **Join a quiz**.
2. The host chooses the rounds (one per theme, in the order they are tapped), how many questions each round has
   (3, 5 or 8) and how long teams have to answer (15, 20 or 30 seconds), and starts.
3. A question appears on every phone. The team talks it over quietly and taps an answer. The first tap counts.
4. When every team has answered, or the clock runs out, the answer is shown with who chose what. The host taps on to
   the next question. After every round the scores are shown; after the last one, the winner.

Points: the first team to answer right gets 10, the second 8, the third 6 and the others 5. A wrong answer loses 3.
No answer is worth nothing.

The host phone can be a team too, or only run the quiz. A phone that loses the connection comes back by itself and
its team keeps its points. A team can also join a quiz that has already started.

## Rounds

| Round | Questions |
|---|---|
| 🎵 Name that tune | Made by the game from `songs.txt` (423 songs): listen and say which song it is, who performs it or what year it is from, sometimes with only the first 6 seconds; or look at a photo and say who it is |
| 🎬 Films & TV | Written, plus the year a famous film came out (`films.txt`) |
| 🤔 Emoji films | A film told in emojis |
| 🚩 Flags & capitals | Made by the game from `countries.txt` |
| 🧮 Mental maths | Made by the game |
| 🏛️ History, 🔬 Science, 🌍 Geography, ⚽ Sports, 🐾 Animals & nature, 🍕 Food & drink, 🎨 Art & books, 💻 Tech & games, 🇵🇹 Portugal, 🇧🇷 Brazil, 🔭 Astronomy, 🌊 Oceanography, ⛅ Weather, 🌋 Geology, 🖥️ Computing, ⚙️ Mechanics, 🔌 Electronics, 🎉 Traditions, 🧠 General knowledge | Written |

There are 1100 written questions, each in the three languages, in `app/src/main/assets/questions/<topic>.txt`. A
question is three lines and an empty line; the first answer is the right one (the game shuffles them):

    en: Which planet is known as the Red Planet? | Mars | Venus | Jupiter | Mercury
    pt: Que planeta é conhecido como o Planeta Vermelho? | Marte | Vénus | Júpiter | Mercúrio
    es: ¿Qué planeta es conocido como el Planeta Rojo? | Marte | Venus | Júpiter | Mercurio

🎉 Traditions is about the country of the host's language: `traditions-pt.txt` (Portugal), `traditions-es.txt`
(Spain) and `traditions-en.txt` (the UK, Ireland and the US), each still written in the three languages so that a
team playing in another language can read it.

To add questions, add blocks to a file; the unit tests check that every block is well formed. A written question is
not asked again until all the others of its topic have been.

The songs are 30 second previews streamed from [Deezer](https://developers.deezer.com/api), and the photos are
Deezer's pictures of the artists, so the music round needs internet on the phones that play it. The host phone looks
the song up and sends its address to the others; nothing is stored. Without a network the round asks about the songs
(the year of a song) instead of playing them. A setting makes the songs play on the host phone only.

## How the phones connect

The links are the ones of [Kraken](https://github.com/zepinto/kraken) (`Link.kt`, `LanLink.kt`, `NearbyLink.kt`); nothing else
is shared with that game.

- **Nearby** (Google Nearby Connections: Bluetooth and Wi-Fi Direct, no network needed). The host phone shows up in
  the list of the others; the host accepts each phone once, comparing the code both phones show.
- **Same Wi-Fi**: the host shows an address and a 6-digit PIN, which the others type. Five wrong PINs lock an address
  out for a minute.

The host owns the quiz. It sends every phone the whole state of the quiz whenever something changes (one JSON
message, see `Protocol.kt`), with the question in the three languages and how much of the clock is left. While a
question is open, the phones are not told the answer nor what the other teams chose. The phones only send their
team's name and its answers.

## On a TV

The host phone can also show the quiz on a TV, a laptop or a tablet: it serves a web page (port 8771) that any browser
on the same Wi-Fi opens, from the address or the QR code shown in the lobby and on the scores. The page shows the
teams joining, each question with its clock, the answer and who got it, the scores and a podium at the end, with the
game's sounds. It follows the quiz live (Server-Sent Events) and needs nothing installed. The server is the
[tvscreen](https://github.com/zepinto/tvscreen) library, a git submodule in `tvscreen/`; the page is
`app/src/main/assets/tv/`.

## Build

    git submodule update --init                        # the tvscreen library
    ./gradlew testDebugUnitTest assembleRelease     # app/build/outputs/apk/release/app-release.apk

Android 8 (API 26) or later; Kotlin and Jetpack Compose. The release is signed with the debug key, for sharing
among friends.

To try two phones on a PC, run two emulators and forward the host's port: `adb -s emulator-5554 forward tcp:8770 tcp:8770`,
then join from the other emulator with the address `10.0.2.2:8770` and the PIN.

## Layout

- `Quiz.kt`: topics, questions, the made-up questions, and the rules (`Engine`), free of Android.
- `Protocol.kt`: the messages between the phones.
- `QuizViewModel.kt`: the host (asks, times, scores) and the team phone (shows, answers, reconnects).
- `Screens.kt`: the screens. `Quizzy.kt`: the mascot. `Fx.kt`, `Theme.kt`, `Sfx.kt`: the look and the sounds, shared
  with the other pass-the-phone games.
- `Player.kt`: Deezer and the song player.

## Known limits

- Not tried with real phones yet, nor over Nearby (the emulator has no Bluetooth): only two emulators over the
  Wi-Fi link.
- The songs start when each phone has buffered them, so they are not in step to the fraction of a second.
- A quiz is not saved: if the host phone closes the game, the quiz is over.
- The written questions were generated with AI models and checked for format, not one by one for facts.

## Licences

The Fredoka typeface is under the SIL Open Font License (`licenses/`). Sound effects and music made with ElevenLabs.
