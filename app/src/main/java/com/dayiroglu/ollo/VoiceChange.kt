package com.dayiroglu.ollo

/** Spoken changes to the look: the car and its paint, the sky, the road and the theme. */
object VoiceChange {
    enum class Kind { THEME, COLOR, CAR, WEATHER, TIME, PLACE }

    /**
     * [value] is the place in that choice's list; for [Kind.CAR] it is 0 hatchback, 1 sedan or
     * 2 SUV, and [number] says which one of them.
     */
    data class Change(val kind: Kind, val value: Int, val number: Int = 1)

    /**
     * Word beginnings, separated by spaces; a trailing $ means the whole word. A | parts the
     * choices of one list.
     */
    private class Words(
        val car: String, val weather: String, val scene: String, val theme: String, val verb: String,
        val themes: String, val colors: String, val skies: String, val times: String, val places: String
    )

    private val TABLE = mapOf(
        "en" to Words(
            "car vehicle", "weather sky", "scene scenery road view background", "theme",
            "make set turn change switch",
            "classic|colorful colourful|scene",
            "red$|blue|green|yellow|black|white|silver|grey gray",
            "auto|clear sunny off$|cloud overcast|rain|snow|fog mist",
            "auto|day$ daytime|dusk evening sunset|night",
            "steppe|city town|nature|village|forest woods"
        ),
        "tr" to Words(
            "arac araba", "hava gokyuzu", "sahne manzara yol arka", "tema",
            "yap olsun cevir ayarla degistir goster ac$ kapat gec$",
            "klasik|renkli|sahne",
            "kirmizi|mavi|yesil|sari$ sariya|siyah|beyaz|gumus|gri$ griye",
            "otomatik|acik$ gunesli kapat$|bulut kapali|yagmur|karli kar$|sis$ sisli",
            "otomatik|gunduz|aksam|gece",
            "bozkir|sehir|doga|koy$ koye$ koylu|orman"
        ),
        "es" to Words(
            "coche carro vehiculo auto$", "tiempo clima cielo", "escena paisaje carretera fondo", "tema$",
            "pon haz cambia",
            "clasic|color|escena",
            "rojo|azul|verde|amarill|negro|blanco|plata plateado|gris",
            "automatic|despejad solead|nublad nube|lluv|niev nevad|niebla",
            "automatic|dia$|atardecer tarde$|noche",
            "estepa|ciudad|naturaleza|pueblo aldea|bosque"
        ),
        "fr" to Words(
            "voiture vehicule auto$", "temps$ meteo ciel", "scene paysage route decor fond$", "theme",
            "mets met$ fais change",
            "classique|color|scene",
            "rouge|bleu|vert|jaune|noir|blanc|argent|gris",
            "automatique|degage ensoleil clair|nuage couvert|pluie pluvi|neige enneig|brouillard brume",
            "automatique|jour$|soir crepuscule|nuit",
            "steppe|ville$|nature|village|foret"
        ),
        "de" to Words(
            "auto$ autofarbe wagen fahrzeug", "wetter himmel", "szene landschaft strasse hintergrund", "thema design",
            "mach stell setz ander wechsel",
            "klassisch|bunt farbig|szene",
            "rot$|blau|grun|gelb|schwarz|weiss|silber|grau",
            "automatisch|klar sonnig|wolk bewolk|regen regner|schnee|nebel neblig",
            "automatisch|tag$|abend dammerung|nacht",
            "steppe|stadt|natur|dorf|wald"
        ),
        "ru" to Words(
            "машин автомобил", "погод небо", "сцен пейзаж дорог фон", "тем$ тему$ тема$",
            "сделай поставь измени включи выключи смени",
            "классич|цветн|сцен",
            "красн|син голуб|зелен|желт|черн|бел|серебр|сер",
            "авто$ автоматич|ясн солнечн|облачн пасмурн|дожд|снег снежн|туман",
            "авто$ автоматич|день$ дневн|вечер закат|ночь$ ночн",
            "степ|город|природ|деревн село$|лес"
        ),
        "hi" to Words(
            "गाड़ी कार$", "मौसम आसमान", "दृश्य सड़क", "थीम",
            "करो करें कर$ बदलो लगाओ",
            "क्लासिक|रंगीन|दृश्य सीन",
            "लाल|नीला नीली नीले|हरा$ हरी$ हरे$|पीला पीली|काला काली|सफेद सफ़ेद|चांदी सिल्वर|स्लेटी ग्रे",
            "ऑटो स्वचालित|साफ साफ़ धूप|बादल|बारिश बरसात|बर्फ बर्फ़|कोहरा कोहरे धुंध",
            "ऑटो स्वचालित|दिन|शाम|रात",
            "मैदान स्टेपी|शहर|प्रकृति|गांव गाँव|जंगल"
        ),
        "ar" to Words(
            "سياره", "طقس جو$ سماء", "مشهد طريق خلفيه", "سمه ثيم مظهر",
            "اجعل غير اضبط حول",
            "كلاسيك|ملون|مشهد",
            "احمر حمراء|ازرق زرقاء|اخضر خضراء|اصفر صفراء|اسود سوداء|ابيض بيضاء|فضي|رمادي",
            "تلقائي|صافي صحو مشمس|غائم غيوم|ممطر مطر|ثلج مثلج|ضباب",
            "تلقائي|نهار|مساء غروب|ليل",
            "سهوب|مدينه|طبيعه|قريه|غابه"
        ),
        "it" to Words(
            "auto$ macchina veicolo vettura", "tempo meteo cielo", "scena paesaggio strada sfondo", "tema$",
            "metti fai cambia imposta rendi",
            "classic|colorat|scena",
            "ross|blu|verde|giall|ner|bianc|argent|grigi",
            "automatic|seren soleggiat|nuvol copert|piogg piovos|neve nevos|nebbia",
            "automatic|giorno|sera tramonto|notte",
            "steppa|citta|natura|villaggio paese|foresta bosco"
        )
    )

    /**
     * The settings word, then what names each page: looks, dock, music, vehicle, OBD, about.
     * Word beginnings; a trailing $ means the whole word.
     */
    private val SETTINGS = mapOf(
        "en" to ("setting" to "look appearance theme display|dock bar|music media|vehicle car maintenance|obd|about version update"),
        "tr" to ("ayar" to "gorunum tema renk ekran|dock cubu|muzik medya|arac araba bakim|obd|hakkinda surum guncelleme"),
        "es" to ("ajuste configuracion" to "apariencia tema color pantalla|dock barra|musica|vehiculo coche mantenimiento|obd|acerca version actualiza"),
        "fr" to ("reglage parametre" to "apparence theme couleur affichage|dock barre|musique|vehicule voiture entretien|obd|propos version"),
        "de" to ("einstellung" to "aussehen darstellung thema farbe|dock leiste|musik|fahrzeug auto$ wartung|obd|uber$ version"),
        "ru" to ("настройк" to "вид$ внешн тем цвет экран|док панел|музык|машин автомобил обслуживан|obd|программ верси обновлен"),
        "hi" to ("सेटिंग" to "रूप थीम रंग|डॉक|संगीत म्यूजिक|गाड़ी वाहन|obd|बारे वर्जन अपडेट"),
        "ar" to ("اعدادات" to "مظهر سمه لون|شريط|موسيقي|سياره صيانه|obd|حول تحديث"),
        "it" to ("impostazion" to "aspetto tema colore schermo|dock barra|musica|veicolo auto$ macchina manutenzione|obd|informazioni versione aggiorna")
    )

    /** Which settings page a sentence such as "open the vehicle settings" names. */
    fun settingsPage(spoken: String, language: String): Int? {
        val words = VoiceParser.normalize(spoken, language).split(' ').filter { it.isNotEmpty() }
        val (settings, pages) = SETTINGS[language] ?: SETTINGS.getValue("en")
        fun matches(word: String, stems: String) = stems.split(' ').any {
            val stem = VoiceParser.normalize(it.removeSuffix("$"), language)
            if (it.endsWith("$")) word == stem else word.startsWith(stem)
        }
        if (words.none { matches(it, settings) }) return null
        val found = pages.split('|').indexOfFirst { stems -> words.any { matches(it, stems) } }
        return found.takeIf { it >= 0 }
    }

    private val TUBE = listOf("youtube", "ютуб", "यूट्यूब", "يوتيوب")
    private val PARTICLES = setOf(
        "dan", "den", "da", "de", "from", "on", "in", "en", "sur", "bei", "auf", "von", "su", "на", "из", "в", "से", "पर", "على", "من", "في"
    )

    /**
     * What to look for on YouTube: "play … from YouTube". Null where YouTube is not named or
     * nothing else is asked for, as in "open YouTube".
     */
    fun youtube(spoken: String, language: String): String? {
        val words = spoken.split(' ', '\'', '’').filter { it.isNotEmpty() }
        val plain = words.map { VoiceParser.normalize(it, language).replace(" ", "") }
        val at = plain.indexOfFirst { word -> TUBE.any { word.startsWith(it) } }
        if (at < 0) return null
        val skip = mutableSetOf(at)
        for (near in intArrayOf(at - 1, at + 1)) if (plain.getOrNull(near) in PARTICLES) skip += near
        val rest = words.filterIndexed { i, _ -> i !in skip }.joinToString(" ")
        val request = VoiceParser.request(rest, language) ?: return null
        val wanted = request.words.split(' ').toSet()
        return words.filterIndexed { i, _ -> i !in skip && plain[i] in wanted }.joinToString(" ").takeIf { it.isNotEmpty() }
    }

    private val NUMBERS = listOf("1 bir one", "2 iki two", "3 uc three", "4 dort four", "5 bes five")

    fun parse(spoken: String, language: String): Change? {
        val words = VoiceParser.normalize(spoken, language).split(' ').filter { it.isNotEmpty() }
        val table = TABLE[language] ?: TABLE.getValue("en")
        fun matches(word: String, stems: String) = stems.split(' ').any {
            val stem = VoiceParser.normalize(it.removeSuffix("$"), language)
            if (it.endsWith("$")) word == stem else word.startsWith(stem)
        }
        fun has(stems: String) = words.any { matches(it, stems) }
        /** A number said among the words, 0 for "one". */
        fun number() = words.firstNotNullOfOrNull { word ->
            NUMBERS.indexOfFirst { names -> word in names.split(' ') }.takeIf { at -> at >= 0 }
        }
        /** The first word that names one of the choices. */
        fun choice(list: String): Int? {
            val choices = list.split('|')
            for (word in words) {
                val found = choices.indexOfFirst { matches(word, it) }
                if (found >= 0) return found
            }
            return null
        }

        if (has(table.theme)) choice(table.themes)?.let { return Change(Kind.THEME, it) }
        if (has(table.car)) {
            choice(table.colors)?.let { return Change(Kind.COLOR, it) }
            choice("hatchback hecbek хэтчбек हैचबैक هاتشباك|sedan седан सेडान سيدان|suv$ suvu$ джип एसयूवी")?.let {
                return Change(Kind.CAR, it, (number() ?: 0) + 1)
            }
        }
        val change = has(table.verb)
        if (change && has(table.weather)) choice(table.skies)?.let { return Change(Kind.WEATHER, it) }
        if (has(table.scene)) {
            // "Steppe 2" and "city 2" stand after the first five places.
            choice(table.places)?.let { return Change(Kind.PLACE, if (it < 2 && number() == 1) it + 5 else it) }
            if (change) choice(table.times)?.let { return Change(Kind.TIME, it) }
        }
        return null
    }
}
