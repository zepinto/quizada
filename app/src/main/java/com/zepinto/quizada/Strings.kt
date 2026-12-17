package com.zepinto.quizada

import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

/** Languages the game is available in. Every phone shows the questions in its own language. */
enum class Lang(val code: String, val flag: String, val label: String) {
    EN("en", "🇬🇧", "English"),
    PT("pt", "🇵🇹", "Português"),
    ES("es", "🇪🇸", "Español");

    val strings: Strings
        get() = when (this) {
            EN -> English
            PT -> Portuguese
            ES -> Spanish
        }

    companion object {
        fun fromCode(code: String?) = entries.firstOrNull { it.code == code }

        /** The phone's language if the game has it, English otherwise. */
        fun deviceDefault() = fromCode(Locale.getDefault().language) ?: EN
    }
}

val LocalStrings = staticCompositionLocalOf { English }

/** One block of the rules page: a heading and its lines. */
data class RulesSection(val emoji: String, val title: String, val lines: List<String>)

/** Every user-visible text. Adding a field forces all three languages to provide it. */
data class Strings(
    val tagline: String,
    val teamName: String,
    val create: String,
    val createDesc: String,
    val join: String,
    val joinDesc: String,
    val needName: String,
    val teamsTitle: (Int) -> String,
    val waitingTeams: String,
    val waitingHost: String,
    val you: String,
    val offline: String,
    val roundsTitle: String,
    val roundsHint: String,
    val perRound: String,
    val timeLabel: String,
    val secondsOption: (Int) -> String,
    val musicEverywhere: String,
    val musicHostOnly: String,
    val hostPlays: String,
    val startQuiz: String,
    val pickTopics: String,
    val needTeams: String,
    val summary: (Int, Int) -> String,
    val connectTitle: String,
    val connectHelpNearby: String,
    val connectHelpWifi: String,
    val wifiAddress: String,
    val pinLabel: String,
    // the quiz on a TV
    val tvTitle: String,
    val tvHint: String,
    val tvShowing: (Int) -> String,
    val tvHelp: String,
    val tvNoWifi: String,
    val allowNearby: String,
    val allow: String,
    val nearbyUnavailable: String,
    val joinTitle: String,
    val joinHint: String,
    val permissionText: String,
    val connecting: String,
    val pairingCode: (String) -> String,
    val searching: String,
    val noneFound: String,
    val connectionFailed: String,
    val wrongPin: String,
    val pinLocked: String,
    val addressHint: String,
    val pinHint: String,
    val wifiTitle: String,
    val connect: String,
    val pairTitle: String,
    val pairText: (String, String) -> String,
    val accept: String,
    val reject: String,
    val reconnecting: String,
    val roundOf: (Int, Int) -> String,
    val questionOf: (Int, Int) -> String,
    val answeredCount: (Int, Int) -> String,
    val locked: String,
    val listen: String,
    val listenHost: String,
    val loadingSong: String,
    val noSong: String,
    val preparing: String,
    val correct: String,
    val wrong: String,
    val noAnswer: String,
    val itWas: String,
    val next: String,
    val seeScores: String,
    val seeFinal: String,
    val nextRound: (String) -> String,
    val waitHost: String,
    val scoresTitle: (Int) -> String,
    val finalTitle: String,
    val wins: (String) -> String,
    val tie: String,
    val playAgain: String,
    val points: (Int) -> String,
    val leave: String,
    val leaveTitle: String,
    val leaveTextHost: String,
    val leaveText: String,
    val stay: String,
    val back: String,
    val rulesButton: String,
    val musicButton: String,
    val rulesTitle: String,
    val spectator: String,
    val songsCount: (Int) -> String,
    val questionsCount: (Int) -> String,
    val endless: String,
    val topicName: (Topic) -> String,
    val rulesSections: List<RulesSection>,
)

val English = Strings(
    tagline = "Every team a phone. Everybody at once.",
    teamName = "Team name",
    create = "Create a quiz",
    createDesc = "This phone runs the quiz: it chooses the rounds and sets the pace.",
    join = "Join a quiz",
    joinDesc = "Another phone created the quiz: connect to it with your team.",
    needName = "First give your team a name.",
    teamsTitle = { n: Int -> "Teams ($n)" },
    waitingTeams = "Waiting for the other teams to connect…",
    waitingHost = "You are in. The quiz starts when the host says so.",
    you = "you",
    offline = "offline",
    roundsTitle = "Rounds",
    roundsHint = "One round per theme, in this order.",
    perRound = "Questions per round",
    timeLabel = "Time to answer",
    secondsOption = { n: Int -> "$n s" },
    musicEverywhere = "Songs play on every phone",
    musicHostOnly = "Off: only this phone plays them (put it in the middle, volume up).",
    hostPlays = "This phone plays too",
    startQuiz = "Start the quiz",
    pickTopics = "Choose at least one round.",
    needTeams = "No team is in yet.",
    summary = { r: Int, q: Int -> "$r rounds · $q questions" },
    connectTitle = "How the other teams get in",
    connectHelpNearby = "On their phones: Join a quiz. This phone shows up in the list (Bluetooth, no internet needed).",
    connectHelpWifi = "Or, on the same Wi-Fi, they type this address and PIN:",
    wifiAddress = "Address",
    pinLabel = "PIN",
    tvTitle = "Show the quiz on a TV",
    tvHint = "The questions, the clock and the scores, big, for the whole room.",
    tvShowing = { n -> if (n == 1) "On a screen now" else "On $n screens now" },
    tvHelp = "On the TV, or a computer connected to it, open this address in the browser or scan the code. It has to be on the same Wi-Fi as this phone.",
    tvNoWifi = "Connect this phone to a Wi-Fi network (or turn on its hotspot) to show the quiz on a TV.",
    allowNearby = "To be found without Wi-Fi, allow nearby devices.",
    allow = "Allow",
    nearbyUnavailable = "Nearby devices are not available. Use the Wi-Fi address.",
    joinTitle = "Join a quiz",
    joinHint = "Pick the phone that created the quiz, or type its Wi-Fi address.",
    permissionText = "To find the quiz without Wi-Fi, the game needs to see nearby devices.",
    connecting = "Connecting…",
    pairingCode = { c: String -> "Code: $c" },
    searching = "Looking for quizzes nearby…",
    noneFound = "No quiz found nearby yet.",
    connectionFailed = "Could not connect.",
    wrongPin = "Wrong PIN.",
    pinLocked = "Too many wrong PINs. Wait a minute and try again.",
    addressHint = "Address, like 192.168.1.20:8770",
    pinHint = "6-digit PIN",
    wifiTitle = "Same Wi-Fi",
    connect = "Connect",
    pairTitle = "A phone wants to join",
    pairText = { n: String, c: String -> "$n shows the code $c. Is it one of your teams?" },
    accept = "Let in",
    reject = "No",
    reconnecting = "Connection lost. Trying again…",
    roundOf = { a: Int, b: Int -> "Round $a of $b" },
    questionOf = { a: Int, b: Int -> "Question $a of $b" },
    answeredCount = { a: Int, b: Int -> "$a of $b teams have answered" },
    locked = "Answer locked in. No going back!",
    listen = "Listen…",
    listenHost = "Listen to the host's phone",
    loadingSong = "Fetching the song…",
    noSong = "This phone could not play the song.",
    preparing = "Next question coming…",
    correct = "Correct!",
    wrong = "Wrong!",
    noAnswer = "Time's up!",
    itWas = "It was",
    next = "Next question",
    seeScores = "See the scores",
    seeFinal = "And the winner is…",
    nextRound = { s: String -> "Next round: $s" },
    waitHost = "The host moves the quiz on.",
    scoresTitle = { n: Int -> "After round $n" },
    finalTitle = "Final result",
    wins = { s: String -> "$s wins!" },
    tie = "It's a tie!",
    playAgain = "Another quiz",
    points = { n: Int -> "$n pts" },
    leave = "Leave",
    leaveTitle = "Leave the quiz?",
    leaveTextHost = "This phone runs the quiz: it ends for every team.",
    leaveText = "Your team keeps its points if you come back before the end.",
    stay = "Stay",
    back = "Back",
    rulesButton = "Rules",
    musicButton = "Music on or off",
    rulesTitle = "How to play",
    spectator = "This phone only runs the quiz.",
    songsCount = { n: Int -> "$n songs" },
    questionsCount = { n: Int -> "$n questions" },
    endless = "endless",
    topicName = { topic ->
        when (topic) {
            Topic.MUSIC -> "Name that tune"
            Topic.FILM -> "Films & TV"
            Topic.HISTORY -> "History"
            Topic.SCIENCE -> "Science"
            Topic.GEO -> "Geography"
            Topic.FLAGS -> "Flags & capitals"
            Topic.SPORT -> "Sports"
            Topic.NATURE -> "Animals & nature"
            Topic.FOOD -> "Food & drink"
            Topic.EMOJI -> "Emoji films"
            Topic.ART -> "Art & books"
            Topic.TECH -> "Tech & games"
            Topic.PORTUGAL -> "Portugal"
            Topic.BRAZIL -> "Brazil"
            Topic.ASTRONOMY -> "Astronomy"
            Topic.OCEAN -> "Oceanography"
            Topic.WEATHER -> "Weather"
            Topic.GEOLOGY -> "Geology"
            Topic.COMPUTING -> "Computing"
            Topic.MECHANICS -> "Mechanics"
            Topic.ELECTRONICS -> "Electronics"
            Topic.TRADITIONS -> "Traditions"
            Topic.GENERAL -> "General knowledge"
            Topic.MATHS -> "Mental maths"
        }
    },
    rulesSections = listOf(
        RulesSection("📱", "One phone per team", listOf(
            "One phone creates the quiz and the others join it, by Bluetooth (nearby devices) or on the same Wi-Fi with the address and PIN.",
            "The phone that created the quiz can play too, or just run it.",
        )),
        RulesSection("❓", "The questions", listOf(
            "A quiz is a series of rounds, one per theme. Every question appears on all the phones at the same time, with four answers.",
            "Talk it over quietly and tap an answer before the clock runs out. The first tap counts: there is no changing it.",
            "In the music round a song plays: say which song it is, or who performs it.",
        )),
        RulesSection("🏆", "Points", listOf(
            "The first team to answer right gets 10 points, the second 8, the third 6 and the others 5.",
            "A wrong answer loses 3 points. No answer is worth nothing: when in doubt, think twice.",
            "The scores are shown after every round. The most points at the end wins.",
        )),
        RulesSection("🎵", "The songs", listOf(
            "The songs are 30 second previews streamed from Deezer, so the music round needs internet.",
            "Without it, the round asks about the songs instead of playing them.",
        )),
    ),
)

val Portuguese = Strings(
    tagline = "Cada equipa um telemóvel. Todos ao mesmo tempo.",
    teamName = "Nome da equipa",
    create = "Criar um quiz",
    createDesc = "Este telemóvel conduz o quiz: escolhe as rondas e marca o ritmo.",
    join = "Entrar num quiz",
    joinDesc = "Outro telemóvel criou o quiz: liga-te a ele com a tua equipa.",
    needName = "Primeiro dá um nome à tua equipa.",
    teamsTitle = { n: Int -> "Equipas ($n)" },
    waitingTeams = "À espera que as outras equipas se liguem…",
    waitingHost = "Estás dentro. O quiz começa quando o anfitrião disser.",
    you = "tu",
    offline = "desligada",
    roundsTitle = "Rondas",
    roundsHint = "Uma ronda por tema, por esta ordem.",
    perRound = "Perguntas por ronda",
    timeLabel = "Tempo para responder",
    secondsOption = { n: Int -> "$n s" },
    musicEverywhere = "As músicas tocam em todos os telemóveis",
    musicHostOnly = "Desligado: só este telemóvel as toca (põe-no no meio, com o som alto).",
    hostPlays = "Este telemóvel também joga",
    startQuiz = "Começar o quiz",
    pickTopics = "Escolhe pelo menos uma ronda.",
    needTeams = "Ainda não há nenhuma equipa.",
    summary = { r: Int, q: Int -> "$r rondas · $q perguntas" },
    connectTitle = "Como entram as outras equipas",
    connectHelpNearby = "Nos telemóveis delas: Entrar num quiz. Este telemóvel aparece na lista (Bluetooth, sem internet).",
    connectHelpWifi = "Ou, na mesma rede Wi-Fi, escrevem este endereço e PIN:",
    wifiAddress = "Endereço",
    pinLabel = "PIN",
    tvTitle = "Mostrar o quiz numa TV",
    tvHint = "As perguntas, o relógio e a pontuação, em grande, para a sala toda.",
    tvShowing = { n -> if (n == 1) "Já está num ecrã" else "Já está em $n ecrãs" },
    tvHelp = "Na TV, ou num computador ligado a ela, abre este endereço no browser ou lê o código. Tem de estar na mesma rede Wi-Fi que este telemóvel.",
    tvNoWifi = "Liga este telemóvel a uma rede Wi-Fi (ou liga o hotspot) para mostrar o quiz numa TV.",
    allowNearby = "Para ser encontrado sem Wi-Fi, permite os dispositivos próximos.",
    allow = "Permitir",
    nearbyUnavailable = "Os dispositivos próximos não estão disponíveis. Usa o endereço Wi-Fi.",
    joinTitle = "Entrar num quiz",
    joinHint = "Escolhe o telemóvel que criou o quiz, ou escreve o endereço Wi-Fi dele.",
    permissionText = "Para encontrar o quiz sem Wi-Fi, o jogo precisa de ver os dispositivos próximos.",
    connecting = "A ligar…",
    pairingCode = { c: String -> "Código: $c" },
    searching = "À procura de quizzes por perto…",
    noneFound = "Ainda não foi encontrado nenhum quiz por perto.",
    connectionFailed = "Não foi possível ligar.",
    wrongPin = "PIN errado.",
    pinLocked = "Demasiados PIN errados. Espera um minuto e tenta outra vez.",
    addressHint = "Endereço, como 192.168.1.20:8770",
    pinHint = "PIN de 6 dígitos",
    wifiTitle = "Mesma rede Wi-Fi",
    connect = "Ligar",
    pairTitle = "Um telemóvel quer entrar",
    pairText = { n: String, c: String -> "$n mostra o código $c. É uma das vossas equipas?" },
    accept = "Deixar entrar",
    reject = "Não",
    reconnecting = "Ligação perdida. A tentar outra vez…",
    roundOf = { a: Int, b: Int -> "Ronda $a de $b" },
    questionOf = { a: Int, b: Int -> "Pergunta $a de $b" },
    answeredCount = { a: Int, b: Int -> "$a de $b equipas já responderam" },
    locked = "Resposta dada. Já não há volta!",
    listen = "Ouve…",
    listenHost = "Ouve o telemóvel do anfitrião",
    loadingSong = "A ir buscar a música…",
    noSong = "Este telemóvel não conseguiu tocar a música.",
    preparing = "Vem aí a próxima pergunta…",
    correct = "Certo!",
    wrong = "Errado!",
    noAnswer = "Acabou o tempo!",
    itWas = "Era",
    next = "Próxima pergunta",
    seeScores = "Ver a pontuação",
    seeFinal = "E o vencedor é…",
    nextRound = { s: String -> "Próxima ronda: $s" },
    waitHost = "O anfitrião avança o quiz.",
    scoresTitle = { n: Int -> "Depois da ronda $n" },
    finalTitle = "Resultado final",
    wins = { s: String -> "Ganha: $s!" },
    tie = "Empate!",
    playAgain = "Outro quiz",
    points = { n: Int -> "$n pts" },
    leave = "Sair",
    leaveTitle = "Sair do quiz?",
    leaveTextHost = "Este telemóvel conduz o quiz: acaba para todas as equipas.",
    leaveText = "A tua equipa mantém os pontos se voltares antes do fim.",
    stay = "Ficar",
    back = "Voltar",
    rulesButton = "Regras",
    musicButton = "Ligar ou desligar a música",
    rulesTitle = "Como se joga",
    spectator = "Este telemóvel só conduz o quiz.",
    songsCount = { n: Int -> "$n músicas" },
    questionsCount = { n: Int -> "$n perguntas" },
    endless = "sem fim",
    topicName = { topic ->
        when (topic) {
            Topic.MUSIC -> "Que música é esta?"
            Topic.FILM -> "Cinema e TV"
            Topic.HISTORY -> "História"
            Topic.SCIENCE -> "Ciência"
            Topic.GEO -> "Geografia"
            Topic.FLAGS -> "Bandeiras e capitais"
            Topic.SPORT -> "Desporto"
            Topic.NATURE -> "Animais e natureza"
            Topic.FOOD -> "Comida e bebida"
            Topic.EMOJI -> "Filmes em emojis"
            Topic.ART -> "Arte e livros"
            Topic.TECH -> "Tecnologia e jogos"
            Topic.PORTUGAL -> "Portugal"
            Topic.BRAZIL -> "Brasil"
            Topic.ASTRONOMY -> "Astronomia"
            Topic.OCEAN -> "Oceanografia"
            Topic.WEATHER -> "Meteorologia"
            Topic.GEOLOGY -> "Geologia"
            Topic.COMPUTING -> "Informática"
            Topic.MECHANICS -> "Mecânica"
            Topic.ELECTRONICS -> "Eletrónica"
            Topic.TRADITIONS -> "Tradições"
            Topic.GENERAL -> "Cultura geral"
            Topic.MATHS -> "Contas de cabeça"
        }
    },
    rulesSections = listOf(
        RulesSection("📱", "Um telemóvel por equipa", listOf(
            "Um telemóvel cria o quiz e os outros entram nele, por Bluetooth (dispositivos próximos) ou na mesma rede Wi-Fi com o endereço e o PIN.",
            "O telemóvel que criou o quiz também pode jogar, ou só conduzi-lo.",
        )),
        RulesSection("❓", "As perguntas", listOf(
            "Um quiz é uma série de rondas, uma por tema. Cada pergunta aparece em todos os telemóveis ao mesmo tempo, com quatro respostas.",
            "Discutam baixinho e toquem numa resposta antes de o tempo acabar. Conta o primeiro toque: não dá para mudar.",
            "Na ronda de música toca uma música: digam que música é, ou quem a canta.",
        )),
        RulesSection("🏆", "Pontos", listOf(
            "A primeira equipa a acertar ganha 10 pontos, a segunda 8, a terceira 6 e as restantes 5.",
            "Uma resposta errada tira 3 pontos. Não responder não vale nada: na dúvida, pensem duas vezes.",
            "A pontuação aparece no fim de cada ronda. Ganha quem tiver mais pontos no fim.",
        )),
        RulesSection("🎵", "As músicas", listOf(
            "As músicas são excertos de 30 segundos transmitidos do Deezer, por isso a ronda de música precisa de internet.",
            "Sem internet, a ronda faz perguntas sobre as músicas em vez de as tocar.",
        )),
    ),
)

val Spanish = Strings(
    tagline = "Cada equipo un teléfono. Todos a la vez.",
    teamName = "Nombre del equipo",
    create = "Crear un quiz",
    createDesc = "Este teléfono dirige el quiz: elige las rondas y marca el ritmo.",
    join = "Unirse a un quiz",
    joinDesc = "Otro teléfono creó el quiz: conéctate a él con tu equipo.",
    needName = "Primero ponle nombre a tu equipo.",
    teamsTitle = { n: Int -> "Equipos ($n)" },
    waitingTeams = "Esperando a que se conecten los otros equipos…",
    waitingHost = "Estás dentro. El quiz empieza cuando lo diga el anfitrión.",
    you = "tú",
    offline = "sin conexión",
    roundsTitle = "Rondas",
    roundsHint = "Una ronda por tema, en este orden.",
    perRound = "Preguntas por ronda",
    timeLabel = "Tiempo para responder",
    secondsOption = { n: Int -> "$n s" },
    musicEverywhere = "Las canciones suenan en todos los teléfonos",
    musicHostOnly = "Apagado: solo las reproduce este teléfono (ponlo en el centro, con volumen alto).",
    hostPlays = "Este teléfono también juega",
    startQuiz = "Empezar el quiz",
    pickTopics = "Elige al menos una ronda.",
    needTeams = "Todavía no hay ningún equipo.",
    summary = { r: Int, q: Int -> "$r rondas · $q preguntas" },
    connectTitle = "Cómo entran los otros equipos",
    connectHelpNearby = "En sus teléfonos: Unirse a un quiz. Este teléfono aparece en la lista (Bluetooth, sin internet).",
    connectHelpWifi = "O, en la misma Wi-Fi, escriben esta dirección y PIN:",
    wifiAddress = "Dirección",
    pinLabel = "PIN",
    tvTitle = "Mostrar el quiz en una TV",
    tvHint = "Las preguntas, el reloj y la puntuación, en grande, para toda la sala.",
    tvShowing = { n -> if (n == 1) "Ya está en una pantalla" else "Ya está en $n pantallas" },
    tvHelp = "En la TV, o en un ordenador conectado a ella, abre esta dirección en el navegador o escanea el código. Tiene que estar en la misma red Wi-Fi que este teléfono.",
    tvNoWifi = "Conecta este teléfono a una red Wi-Fi (o activa su punto de acceso) para mostrar el quiz en una TV.",
    allowNearby = "Para que te encuentren sin Wi-Fi, permite los dispositivos cercanos.",
    allow = "Permitir",
    nearbyUnavailable = "Los dispositivos cercanos no están disponibles. Usa la dirección Wi-Fi.",
    joinTitle = "Unirse a un quiz",
    joinHint = "Elige el teléfono que creó el quiz, o escribe su dirección Wi-Fi.",
    permissionText = "Para encontrar el quiz sin Wi-Fi, el juego necesita ver los dispositivos cercanos.",
    connecting = "Conectando…",
    pairingCode = { c: String -> "Código: $c" },
    searching = "Buscando quizzes cerca…",
    noneFound = "Todavía no se ha encontrado ningún quiz cerca.",
    connectionFailed = "No se pudo conectar.",
    wrongPin = "PIN incorrecto.",
    pinLocked = "Demasiados PIN incorrectos. Espera un minuto e inténtalo de nuevo.",
    addressHint = "Dirección, como 192.168.1.20:8770",
    pinHint = "PIN de 6 dígitos",
    wifiTitle = "Misma Wi-Fi",
    connect = "Conectar",
    pairTitle = "Un teléfono quiere unirse",
    pairText = { n: String, c: String -> "$n muestra el código $c. ¿Es uno de vuestros equipos?" },
    accept = "Dejar entrar",
    reject = "No",
    reconnecting = "Conexión perdida. Intentándolo de nuevo…",
    roundOf = { a: Int, b: Int -> "Ronda $a de $b" },
    questionOf = { a: Int, b: Int -> "Pregunta $a de $b" },
    answeredCount = { a: Int, b: Int -> "$a de $b equipos han respondido" },
    locked = "Respuesta dada. ¡Ya no hay vuelta atrás!",
    listen = "Escucha…",
    listenHost = "Escucha el teléfono del anfitrión",
    loadingSong = "Cargando la canción…",
    noSong = "Este teléfono no pudo reproducir la canción.",
    preparing = "Viene la siguiente pregunta…",
    correct = "¡Correcto!",
    wrong = "¡Incorrecto!",
    noAnswer = "¡Se acabó el tiempo!",
    itWas = "Era",
    next = "Siguiente pregunta",
    seeScores = "Ver la puntuación",
    seeFinal = "Y el ganador es…",
    nextRound = { s: String -> "Siguiente ronda: $s" },
    waitHost = "El anfitrión avanza el quiz.",
    scoresTitle = { n: Int -> "Después de la ronda $n" },
    finalTitle = "Resultado final",
    wins = { s: String -> "¡Gana: $s!" },
    tie = "¡Empate!",
    playAgain = "Otro quiz",
    points = { n: Int -> "$n pts" },
    leave = "Salir",
    leaveTitle = "¿Salir del quiz?",
    leaveTextHost = "Este teléfono dirige el quiz: se acaba para todos los equipos.",
    leaveText = "Tu equipo conserva los puntos si vuelves antes del final.",
    stay = "Quedarse",
    back = "Volver",
    rulesButton = "Reglas",
    musicButton = "Activar o desactivar la música",
    rulesTitle = "Cómo se juega",
    spectator = "Este teléfono solo dirige el quiz.",
    songsCount = { n: Int -> "$n canciones" },
    questionsCount = { n: Int -> "$n preguntas" },
    endless = "sin fin",
    topicName = { topic ->
        when (topic) {
            Topic.MUSIC -> "¿Qué canción es?"
            Topic.FILM -> "Cine y TV"
            Topic.HISTORY -> "Historia"
            Topic.SCIENCE -> "Ciencia"
            Topic.GEO -> "Geografía"
            Topic.FLAGS -> "Banderas y capitales"
            Topic.SPORT -> "Deportes"
            Topic.NATURE -> "Animales y naturaleza"
            Topic.FOOD -> "Comida y bebida"
            Topic.EMOJI -> "Películas en emojis"
            Topic.ART -> "Arte y libros"
            Topic.TECH -> "Tecnología y juegos"
            Topic.PORTUGAL -> "Portugal"
            Topic.BRAZIL -> "Brasil"
            Topic.ASTRONOMY -> "Astronomía"
            Topic.OCEAN -> "Oceanografía"
            Topic.WEATHER -> "Meteorología"
            Topic.GEOLOGY -> "Geología"
            Topic.COMPUTING -> "Informática"
            Topic.MECHANICS -> "Mecánica"
            Topic.ELECTRONICS -> "Electrónica"
            Topic.TRADITIONS -> "Tradiciones"
            Topic.GENERAL -> "Cultura general"
            Topic.MATHS -> "Cálculo mental"
        }
    },
    rulesSections = listOf(
        RulesSection("📱", "Un teléfono por equipo", listOf(
            "Un teléfono crea el quiz y los demás se unen, por Bluetooth (dispositivos cercanos) o en la misma Wi-Fi con la dirección y el PIN.",
            "El teléfono que creó el quiz también puede jugar, o solo dirigirlo.",
        )),
        RulesSection("❓", "Las preguntas", listOf(
            "Un quiz es una serie de rondas, una por tema. Cada pregunta aparece en todos los teléfonos a la vez, con cuatro respuestas.",
            "Habladlo en voz baja y tocad una respuesta antes de que se acabe el tiempo. Cuenta el primer toque: no se puede cambiar.",
            "En la ronda de música suena una canción: decid qué canción es, o quién la interpreta.",
        )),
        RulesSection("🏆", "Puntos", listOf(
            "El primer equipo que acierta gana 10 puntos, el segundo 8, el tercero 6 y los demás 5.",
            "Una respuesta incorrecta resta 3 puntos. No responder no vale nada: en la duda, pensadlo dos veces.",
            "La puntuación se muestra al final de cada ronda. Gana quien tenga más puntos al final.",
        )),
        RulesSection("🎵", "Las canciones", listOf(
            "Las canciones son fragmentos de 30 segundos transmitidos desde Deezer, así que la ronda de música necesita internet.",
            "Sin internet, la ronda pregunta sobre las canciones en vez de reproducirlas.",
        )),
    ),
)
