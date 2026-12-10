package app.vukho.gemini

data class Language(
    val code: String,
    val labelRu: String,
    val english: String,
)

data class VoiceOption(val id: String, val label: String)

object Languages {
    val all: List<Language> = listOf(
        Language("af", "Африкаанс", "Afrikaans"),
        Language("ak", "Акан", "Akan"),
        Language("sq", "Албанский", "Albanian"),
        Language("am", "Амхарский", "Amharic"),
        Language("ar", "Арабский", "Arabic"),
        Language("hy", "Армянский", "Armenian"),
        Language("az", "Азербайджанский", "Azerbaijani"),
        Language("eu", "Баскский", "Basque"),
        Language("be", "Белорусский", "Belarusian"),
        Language("bn", "Бенгальский", "Bengali"),
        Language("bg", "Болгарский", "Bulgarian"),
        Language("my", "Бирманский", "Burmese"),
        Language("ca", "Каталанский", "Catalan"),
        Language("zh-Hans", "Китайский (упрощённый)", "Chinese (Simplified)"),
        Language("zh-Hant", "Китайский (традиционный)", "Chinese (Traditional)"),
        Language("hr", "Хорватский", "Croatian"),
        Language("cs", "Чешский", "Czech"),
        Language("da", "Датский", "Danish"),
        Language("nl", "Нидерландский", "Dutch"),
        Language("en", "Английский", "English"),
        Language("et", "Эстонский", "Estonian"),
        Language("fil", "Филиппинский", "Filipino"),
        Language("fi", "Финский", "Finnish"),
        Language("fr", "Французский", "French"),
        Language("gl", "Галисийский", "Galician"),
        Language("ka", "Грузинский", "Georgian"),
        Language("de", "Немецкий", "German"),
        Language("el", "Греческий", "Greek"),
        Language("gu", "Гуджарати", "Gujarati"),
        Language("ha", "Хауса", "Hausa"),
        Language("he", "Иврит", "Hebrew"),
        Language("hi", "Хинди", "Hindi"),
        Language("hu", "Венгерский", "Hungarian"),
        Language("is", "Исландский", "Icelandic"),
        Language("id", "Индонезийский", "Indonesian"),
        Language("it", "Итальянский", "Italian"),
        Language("ja", "Японский", "Japanese"),
        Language("jv", "Яванский", "Javanese"),
        Language("kn", "Каннада", "Kannada"),
        Language("kk", "Казахский", "Kazakh"),
        Language("km", "Кхмерский", "Khmer"),
        Language("rw", "Киньяруанда", "Kinyarwanda"),
        Language("ko", "Корейский", "Korean"),
        Language("lo", "Лаосский", "Lao"),
        Language("lv", "Латышский", "Latvian"),
        Language("lt", "Литовский", "Lithuanian"),
        Language("mk", "Македонский", "Macedonian"),
        Language("ms", "Малайский", "Malay"),
        Language("ml", "Малаялам", "Malayalam"),
        Language("mr", "Маратхи", "Marathi"),
        Language("mn", "Монгольский", "Mongolian"),
        Language("ne", "Непальский", "Nepali"),
        Language("no", "Норвежский", "Norwegian"),
        Language("nb", "Норвежский (букмол)", "Norwegian Bokmål"),
        Language("fa", "Персидский", "Persian"),
        Language("pl", "Польский", "Polish"),
        Language("pt-BR", "Португальский (Бразилия)", "Portuguese (Brazil)"),
        Language("pt-PT", "Португальский (Португалия)", "Portuguese (Portugal)"),
        Language("pa", "Панджаби", "Punjabi"),
        Language("ro", "Румынский", "Romanian"),
        Language("ru", "Русский", "Russian"),
        Language("sr", "Сербский", "Serbian"),
        Language("sd", "Синдхи", "Sindhi"),
        Language("si", "Сингальский", "Sinhala"),
        Language("sk", "Словацкий", "Slovak"),
        Language("sl", "Словенский", "Slovenian"),
        Language("es", "Испанский", "Spanish"),
        Language("su", "Сунданский", "Sundanese"),
        Language("sw", "Суахили", "Swahili"),
        Language("sv", "Шведский", "Swedish"),
        Language("ta", "Тамильский", "Tamil"),
        Language("te", "Телугу", "Telugu"),
        Language("th", "Тайский", "Thai"),
        Language("tr", "Турецкий", "Turkish"),
        Language("uk", "Украинский", "Ukrainian"),
        Language("ur", "Урду", "Urdu"),
        Language("uz", "Узбекский", "Uzbek"),
        Language("vi", "Вьетнамский", "Vietnamese"),
        Language("zu", "Зулу", "Zulu"),
    )

    val quickCodes: List<String> = listOf(
        "ru", "en", "uk", "es", "de", "fr", "zh-Hans", "ja", "pt-BR", "ar", "tr", "ko",
    )

    private val byCode: Map<String, Language> = all.associateBy { it.code }

    fun find(code: String): Language? = byCode[code]

    fun label(code: String): String = when (code) {
        "auto" -> "Авто"
        else -> find(code)?.labelRu ?: code
    }

    fun sorted(): List<Language> =
        all.sortedWith(compareBy(java.text.Collator.getInstance(java.util.Locale("ru"))) { it.labelRu })
}

object Voices {
    val replicate = VoiceOption("", "Как у говорящего")
    val presets: List<VoiceOption> = listOf(
        VoiceOption("Kore", "Kore"),
        VoiceOption("Puck", "Puck"),
        VoiceOption("Charon", "Charon"),
        VoiceOption("Zephyr", "Zephyr"),
        VoiceOption("Fenrir", "Fenrir"),
        VoiceOption("Aoede", "Aoede"),
        VoiceOption("Leda", "Leda"),
        VoiceOption("Orus", "Orus"),
    )
    val all: List<VoiceOption> = listOf(replicate) + presets
    val allowed: Set<String> = presets.map { it.id }.toSet()

    fun label(id: String): String = all.firstOrNull { it.id == id }?.label ?: replicate.label
}
