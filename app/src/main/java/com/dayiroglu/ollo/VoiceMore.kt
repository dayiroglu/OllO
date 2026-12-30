package com.dayiroglu.ollo

import java.util.Locale

/** Questions, calls and destinations: what [VoiceParser]'s single words cannot tell apart. */
object VoiceMore {
    enum class Kind { TIME, DATE, WEATHER, SPEED, TRIP_RESET, TRIP, ODOMETER, RANGE, CARE, HELP, WIFI, BLUETOOTH, CALL, NAVIGATE }

    data class Ask(val kind: Kind, val value: String = "")

    /** Whole phrases, separated by |, in the order of [Kind] up to BLUETOOTH. */
    private val PHRASES = mapOf(
        "en" to listOf("what time|the time", "what day|what date|the date", "weather|temperature outside", "how fast|my speed",
            "reset trip|reset the trip", "trip info|my trip|how far have|how long have", "odometer|mileage", "range|how much fuel|fuel left",
            "maintenance|service due", "help|what can you do|commands", "wifi|wi fi", "bluetooth"),
        "tr" to listOf("saat kaç", "tarih|günlerden ne|bugün ne", "hava durumu|hava nasıl|hava kaç|sıcaklık", "hızım|hız kaç|kaçla gidiyorum",
            "trip sıfırla|yolculuğu sıfırla", "trip bilgi|yol bilgisi|yolculuk|ne kadar yol", "kilometre kaç|kaç kilometre|toplam kilometre|kilometre sayacı",
            "menzil|yakıt durumu|ne kadar yakıt|ne kadar benzin|kalan yakıt", "bakım", "yardım|ne yapabilirsin|komutlar", "wifi|wi fi|kablosuz", "bluetooth|blutut"),
        "es" to listOf("qué hora", "qué día|la fecha", "el tiempo|clima|temperatura", "velocidad",
            "reinicia el viaje|reiniciar viaje", "mi viaje|datos del viaje", "kilometraje|odómetro", "autonomía|cuánto combustible|cuánta gasolina",
            "mantenimiento", "ayuda|qué puedes hacer", "wifi|wi fi", "bluetooth"),
        "fr" to listOf("quelle heure", "quel jour|la date", "météo|quel temps|température", "vitesse",
            "remets le trajet à zéro|réinitialise le trajet", "mon trajet|infos trajet", "kilométrage|compteur", "autonomie|combien de carburant|combien d essence",
            "entretien", "aide|que peux tu faire", "wifi|wi fi", "bluetooth"),
        "de" to listOf("wie spät|uhrzeit", "welcher tag|datum", "wetter|temperatur", "wie schnell|geschwindigkeit",
            "trip zurücksetzen|fahrt zurücksetzen", "fahrtinfo|meine fahrt|wie weit", "kilometerstand", "reichweite|wie viel sprit|wie viel benzin",
            "wartung", "hilfe|was kannst du", "wlan|wifi", "bluetooth"),
        "ru" to listOf("который час|сколько времени|сколько время", "какой день|какое число|дата", "погода|температура", "скорость|как быстро",
            "сбрось поездку|сбросить поездку", "поездка|сколько проехали", "пробег|одометр", "запас хода|сколько топлива|сколько бензина",
            "обслуживание|техосмотр", "помощь|что ты умеешь|команды", "вайфай|wifi|wi fi", "блютуз|bluetooth"),
        "hi" to listOf("समय क्या|कितने बजे|टाइम क्या", "तारीख|कौन सा दिन", "मौसम|तापमान", "रफ्तार|स्पीड",
            "ट्रिप रीसेट", "ट्रिप|सफर", "ओडोमीटर|कुल किलोमीटर", "कितना ईंधन|कितना पेट्रोल|रेंज",
            "रखरखाव|सर्विस", "मदद|क्या कर सकते", "वाईफाई|वाई फाई", "ब्लूटूथ"),
        "ar" to listOf("كم الساعة|الوقت", "أي يوم|التاريخ", "الطقس|درجة الحرارة", "السرعة|سرعتي",
            "صفر الرحلة|إعادة ضبط الرحلة", "الرحلة|المسافة المقطوعة", "عداد المسافة|الكيلومترات", "المدى|كم الوقود|كم البنزين",
            "الصيانة", "مساعدة|ماذا يمكنك|الأوامر", "واي فاي", "بلوتوث"),
        "it" to listOf("che ora|che ore", "che giorno|la data", "meteo|che tempo|temperatura", "velocità|quanto vado",
            "azzera il trip|azzera il viaggio", "il mio viaggio|dati del viaggio|quanta strada", "chilometraggio|contachilometri", "autonomia|quanto carburante|quanta benzina",
            "manutenzione|tagliando", "aiuto|cosa puoi fare|comandi", "wifi|wi fi", "bluetooth")
    )

    private val CALL = mapOf(
        "en" to listOf("^(?:call|dial|phone) (.+)$"),
        "tr" to listOf("^(.+?)(?:['’]\\p{L}+)? ara$"),
        "es" to listOf("^(?:llama a|llamar a|llama al|llama) (.+)$"),
        "fr" to listOf("^(?:appelle|appeler) (.+)$"),
        "de" to listOf("^(?:rufe?) (.+) an$", "^(.+) anrufen$"),
        "ru" to listOf("^(?:позвони|набери) (.+)$"),
        "hi" to listOf("^(.+?) को (?:कॉल|फोन|फ़ोन)(?: .+)?$"),
        "ar" to listOf("^(?:اتصل بـ|اتصل ب|كلم) ?(.+)$"),
        "it" to listOf("^(?:chiama|telefona a) (.+)$")
    )

    private val NAVIGATE = mapOf(
        "en" to listOf("^(?:navigate to|take me to|drive to|directions to|go to) (.+)$"),
        "tr" to listOf("^(?:beni )?(.+?)(?:['’]\\p{L}+)? (?:götür|yol tarifi|rota çiz|rota oluştur)$", "^(.+?)['’]\\p{L}+ git$"),
        "es" to listOf("^(?:llévame a|llévame al|navega a|navegar a|ir a|cómo llegar a) (.+)$"),
        "fr" to listOf("^(?:emmène[- ]moi à|emmène[- ]moi au|itinéraire vers|navigue vers|aller à|va à) (.+)$"),
        "de" to listOf("^(?:navigiere|fahre?|bring mich|route) (?:mich )?(?:nach|zur|zum|zu) (.+)$"),
        "ru" to listOf("^(?:поехали в|поехали на|маршрут до|маршрут в|отвези меня в|навигация до) (.+)$"),
        "hi" to listOf("^(.+?) (?:ले चलो|ले चलें|का रास्ता(?: .+)?)$"),
        "ar" to listOf("^(?:خذني إلى|خذني الى|اذهب إلى|اذهب الى|الطريق إلى|الطريق الى) (.+)$"),
        "it" to listOf("^(?:portami a|portami al|portami all['’]|portami in|naviga verso|indicazioni per|vai a) ?(.+)$")
    )

    fun parse(spoken: String, language: String): Ask? {
        val raw = spoken.lowercase(Locale(language)).trim().trimEnd('.', '?', '!', '؟')
        fun target(patterns: Map<String, List<String>>) = patterns[language].orEmpty()
            .firstNotNullOfOrNull { Regex(it).find(raw)?.groupValues?.get(1)?.trim()?.takeIf { found -> found.length >= 2 } }
        target(NAVIGATE)?.let { return Ask(Kind.NAVIGATE, it) }
        val said = " " + VoiceParser.normalize(spoken, language) + " "
        val phrases = PHRASES[language] ?: PHRASES.getValue("en")
        phrases.forEachIndexed { index, group ->
            if (group.split('|').any { said.contains(" " + VoiceParser.normalize(it, language)) }) {
                return Ask(Kind.values()[index])
            }
        }
        return target(CALL)?.let { Ask(Kind.CALL, it) }
    }
}
