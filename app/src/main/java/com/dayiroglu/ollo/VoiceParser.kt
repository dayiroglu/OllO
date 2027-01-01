package com.dayiroglu.ollo

import java.util.Locale

/** What a spoken sentence asks for. Keywords are word beginnings; a trailing $ means the whole word. */
object VoiceParser {
    enum class Action {
        HOME, MUSIC, RADIO, PHONE, FUEL, BROWSER, MAP, SETTINGS, APPS,
        RADIO_PLAY, RADIO_STOP, MUSIC_PLAY, MUSIC_STOP, NEXT, PREVIOUS, RADIO_NEXT, RADIO_PREVIOUS,
        MUSIC_NEXT, MUSIC_PREVIOUS, STOP, VOLUME_UP, VOLUME_DOWN, MUTE, NIGHT, DAY, STATION, SONG
    }

    /** [value] is the station's place in the list, or the words to look for in the song titles. */
    data class Command(val action: Action, val value: String = "")

    private val WORDS = mapOf(
        "en" to mapOf(
            "radio" to "radio", "music" to "music", "song" to "song track", "station" to "station channel",
            "map" to "map navigation", "phone" to "phone contact", "fuel" to "fuel gas$ petrol", "browser" to "browser internet web$",
            "home" to "home$ dashboard clock", "settings" to "setting", "apps" to "apps$ application",
            "next" to "next skip forward", "previous" to "previous back$ last$", "play" to "play start resume",
            "stop" to "stop pause close off$", "open" to "open show", "volume" to "volume sound louder quieter",
            "up" to "up$ louder increase raise", "down" to "down$ quieter lower decrease", "mute" to "mute silence",
            "night" to "night dark", "day" to "day$ light$"
        ),
        "tr" to mapOf(
            "radio" to "radyo", "music" to "muzik muzig", "song" to "sarki parca", "station" to "kanal istasyon",
            "map" to "harita navigasyon", "phone" to "telefon rehber", "fuel" to "yakit benzin", "browser" to "tarayici internet",
            "home" to "ana$ anasayfa saat$ kokpit", "settings" to "ayar", "apps" to "uygulama",
            "next" to "sonraki ileri siradaki", "previous" to "onceki geri", "play" to "cal$ calsin baslat oynat devam",
            "stop" to "durdur kapat duraklat dur$", "open" to "ac$ acar goster", "volume" to "ses$ sesi sesini",
            "up" to "ac$ artir arttir yukselt", "down" to "kis azalt dusur", "mute" to "sessiz",
            "night" to "gece karanlik", "day" to "gunduz aydinlik"
        ),
        "es" to mapOf(
            "radio" to "radio", "music" to "musica", "song" to "cancion tema$", "station" to "emisora canal",
            "map" to "mapa navegacion", "phone" to "telefono contacto", "fuel" to "combustible gasolina", "browser" to "navegador internet",
            "home" to "inicio reloj", "settings" to "ajuste configuracion", "apps" to "aplicacion apps$",
            "next" to "siguiente proxim", "previous" to "anterior atras", "play" to "pon reproduce reproducir toca$ continua",
            "stop" to "para$ parar deten pausa apaga cierra", "open" to "abre abrir muestra", "volume" to "volumen sonido",
            "up" to "sube subir", "down" to "baja bajar", "mute" to "silencio silencia",
            "night" to "noche oscuro", "day" to "dia$ claro"
        ),
        "hi" to mapOf(
            "radio" to "रेडियो", "music" to "संगीत म्यूज़िक म्यूजिक", "song" to "गाना गाने गीत", "station" to "स्टेशन चैनल",
            "map" to "नक्शा नक़्शा मैप", "phone" to "फ़ोन फोन", "fuel" to "ईंधन पेट्रोल", "browser" to "ब्राउज़र ब्राउज़र इंटरनेट",
            "home" to "होम घड़ी", "settings" to "सेटिंग", "apps" to "ऐप",
            "next" to "अगला अगले अगली", "previous" to "पिछला पिछले पिछली", "play" to "चलाओ बजाओ शुरू",
            "stop" to "बंद रोको रोकें", "open" to "खोलो खोलें दिखाओ", "volume" to "आवाज़ आवाज वॉल्यूम",
            "up" to "बढ़ाओ तेज़ तेज", "down" to "घटाओ कम धीमी", "mute" to "म्यूट",
            "night" to "रात", "day" to "दिन"
        ),
        "ru" to mapOf(
            "radio" to "радио", "music" to "музык", "song" to "песн трек", "station" to "станци канал",
            "map" to "карт навигац", "phone" to "телефон контакт", "fuel" to "топлив бензин", "browser" to "браузер интернет",
            "home" to "главн домой часы", "settings" to "настрой", "apps" to "приложени",
            "next" to "следующ дальше вперед", "previous" to "предыдущ назад", "play" to "играй сыграй запусти продолж воспроизв",
            "stop" to "стоп останови выключи закрой пауза", "open" to "открой покажи включи", "volume" to "громк звук тише погромче потише",
            "up" to "громче погромче прибавь увеличь", "down" to "тише потише убавь уменьши", "mute" to "беззвучн",
            "night" to "ночн темн", "day" to "дневн светл"
        ),
        "fr" to mapOf(
            "radio" to "radio", "music" to "musique", "song" to "chanson morceau titre",
            "station" to "station chaine", "map" to "carte navigation plan$", "phone" to "telephone contact",
            "fuel" to "carburant essence", "browser" to "navigateur internet web$", "home" to "accueil horloge",
            "settings" to "reglage parametre", "apps" to "application applis appli$", "next" to "suivant prochain avance",
            "previous" to "precedent retour", "play" to "joue lance lecture reprend", "stop" to "arrete stop pause ferme coupe eteins",
            "open" to "ouvre ouvrir affiche montre", "volume" to "volume son$", "up" to "monte augmente plus$ fort$",
            "down" to "baisse diminue moins$", "mute" to "muet silence sourdine", "night" to "nuit sombre",
            "day" to "jour$ clair"
        ),
        "de" to mapOf(
            "radio" to "radio", "music" to "musik", "song" to "lied song titel",
            "station" to "sender kanal", "map" to "karte navigation navi$", "phone" to "telefon anruf kontakt",
            "fuel" to "kraftstoff benzin tank sprit", "browser" to "browser internet", "home" to "start$ startseite uhr$ cockpit",
            "settings" to "einstellung", "apps" to "apps$ anwendung", "next" to "nachst weiter vorwarts",
            "previous" to "vorherig zuruck letzt", "play" to "spiel abspielen starte fortsetzen", "stop" to "stopp stop anhalten pause schliess aus$ beende",
            "open" to "offne zeig", "volume" to "lautstarke lauter leiser ton$", "up" to "lauter hoher hoch erhohe",
            "down" to "leiser runter verringere", "mute" to "stumm", "night" to "nacht dunkel",
            "day" to "tag$ hell$"
        ),
        "ar" to mapOf(
            "radio" to "راديو", "music" to "موسيقي موسيقا", "song" to "اغنيه اغاني مقطع",
            "station" to "محطه قناه", "map" to "خريطه ملاحه", "phone" to "هاتف تلفون اتصال",
            "fuel" to "وقود بنزين", "browser" to "متصفح انترنت", "home" to "رئيسيه ساعه$",
            "settings" to "اعداد ضبط", "apps" to "تطبيق برامج", "next" to "تالي قادم بعد$",
            "previous" to "سابق رجوع خلف", "play" to "شغل تشغيل ابدا استمر", "stop" to "اوقف ايقاف توقف اغلق اطفئ",
            "open" to "افتح فتح اعرض", "volume" to "صوت", "up" to "ارفع رفع زد$ اعلي عالي",
            "down" to "اخفض خفض قلل وطي$", "mute" to "كتم اكتم صامت", "night" to "ليل مظلم داكن",
            "day" to "نهار$ فاتح"
        ),
        "it" to mapOf(
            "radio" to "radio", "music" to "musica", "song" to "canzone brano",
            "station" to "stazione emittente canale", "map" to "mappa navigazione cartina", "phone" to "telefono contatt rubrica",
            "fuel" to "carburante benzina gasolio", "browser" to "browser internet web$", "home" to "home$ orologio cruscotto",
            "settings" to "impostazion", "apps" to "applicazion app$", "next" to "successiv prossim avanti",
            "previous" to "precedente indietro", "play" to "suona riproduci metti avvia riprendi", "stop" to "stop$ ferma pausa spegni chiudi",
            "open" to "apri aprire mostra", "volume" to "volume", "up" to "alza aumenta",
            "down" to "abbassa diminuisci riduci", "mute" to "muto silenzio silenzia", "night" to "notte scuro",
            "day" to "giorno$ chiaro"
        )
    )

    fun normalize(text: String, language: String): String {
        var result = text.lowercase(Locale(language))
        for ((from, to) in listOf('ç' to 'c', 'ğ' to 'g', 'ı' to 'i', 'ö' to 'o', 'ş' to 's', 'ü' to 'u', 'â' to 'a',
            'á' to 'a', 'é' to 'e', 'í' to 'i', 'ó' to 'o', 'ú' to 'u', 'ñ' to 'n', 'ё' to 'е', 'ì' to 'i', 'ò' to 'o',
            'ä' to 'a', 'è' to 'e', 'ê' to 'e', 'à' to 'a', 'î' to 'i', 'ï' to 'i', 'ô' to 'o', 'û' to 'u', 'ù' to 'u',
            'أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ة' to 'ه', 'ى' to 'ي')) {
            result = result.replace(from, to)
        }
        result = result.replace("ß", "ss")
        // Arabic is written with or without its vowel marks, and "the" sticks to the word.
        if (language == "ar") {
            result = result.replace(Regex("[\\u064B-\\u065F\\u0670]"), "").replace(Regex("(^| )ال(?=\\p{L}{2})"), "$1")
        }
        return result.replace(Regex("[^\\p{L}\\p{M}\\p{N} ]"), " ").trim().replace(Regex(" +"), " ")
    }

    /**
     * A wish to hear something. [words] is what is left without the asking words, [song] says
     * that a song was spoken of and [clear] that it cannot mean opening an app.
     */
    data class Request(val words: String, val song: Boolean, val clear: Boolean)

    fun request(spoken: String, language: String): Request? {
        val table = WORDS[language] ?: WORDS.getValue("en")
        val words = normalize(spoken, language).split(' ').filter { it.isNotEmpty() }
        fun matches(word: String, key: String) =
            table.getValue(key).split(' ').any { if (it.endsWith("$")) word == it.dropLast(1) else word.startsWith(it) }
        fun has(key: String) = words.any { matches(it, key) }
        if (has("radio") || has("station") || has("stop") || has("next") || has("previous")) return null
        if (!has("play") && !has("open")) return null
        val rest = words.filter {
            !matches(it, "play") && !matches(it, "open") && !matches(it, "music") && !matches(it, "song")
        }
        return Request(rest.joinToString(" "), has("song"), has("play") || has("song"))
    }

    /** [radioOn] decides what "next" and "stop" mean when the sentence does not say. */
    fun parse(spoken: String, language: String, stations: List<String>, radioOn: Boolean): Command? {
        val table = WORDS[language] ?: WORDS.getValue("en")
        val words = normalize(spoken, language).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        fun matches(word: String, key: String) =
            table.getValue(key).split(' ').any { if (it.endsWith("$")) word == it.dropLast(1) else word.startsWith(it) }
        fun has(key: String) = words.any { matches(it, key) }

        if (has("mute") || (has("volume") && has("stop"))) return Command(Action.MUTE)
        if (has("volume") || (words.size <= 2 && (has("up") || has("down")) && !has("open"))) {
            if (has("down")) return Command(Action.VOLUME_DOWN)
            if (has("up")) return Command(Action.VOLUME_UP)
        }
        val radio = has("radio") || has("station")
        val music = has("music") || has("song")
        if (has("next") || has("previous")) {
            val forward = has("next")
            return Command(when {
                radio -> if (forward) Action.RADIO_NEXT else Action.RADIO_PREVIOUS
                music -> if (forward) Action.MUSIC_NEXT else Action.MUSIC_PREVIOUS
                else -> if (forward) Action.NEXT else Action.PREVIOUS
            })
        }
        val pages = listOf(
            "settings" to Action.SETTINGS, "apps" to Action.APPS, "map" to Action.MAP, "phone" to Action.PHONE,
            "fuel" to Action.FUEL, "browser" to Action.BROWSER, "home" to Action.HOME
        )
        if (has("stop")) {
            return Command(when {
                radio -> Action.RADIO_STOP
                music -> Action.MUSIC_STOP
                pages.any { has(it.first) } -> Action.HOME
                else -> Action.STOP
            })
        }
        if (has("night")) return Command(Action.NIGHT)
        if (has("day")) return Command(Action.DAY)

        // A favourite station by name, with or without its "FM" or "radio".
        val said = words.joinToString("")
        var found = -1
        var length = 0
        stations.forEachIndexed { index, name ->
            val parts = normalize(name, language).split(' ').filter { part -> part.isNotEmpty() && part.none { it.isDigit() } }
            val full = parts.joinToString("")
            val short = parts.filter { it != "fm" && !matches(it, "radio") }.joinToString("")
            val hit = when {
                full.length >= 3 && !(parts.size == 1 && matches(full, "radio")) && said.contains(full) -> full.length
                short.length >= 4 && said.contains(short) -> short.length
                else -> 0
            }
            if (hit > length) {
                found = index
                length = hit
            }
        }
        if (found >= 0) return Command(Action.STATION, found.toString())

        for ((key, action) in pages) if (has(key)) return Command(action)
        if (radio) return Command(Action.RADIO_PLAY)
        if (has("play")) {
            val rest = words.filter { !matches(it, "play") && !matches(it, "music") && !matches(it, "song") }.joinToString(" ")
            return if (rest.length >= 3) Command(Action.SONG, rest) else Command(Action.MUSIC_PLAY)
        }
        if (music) return Command(Action.MUSIC)
        return null
    }
}
