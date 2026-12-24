package com.smartdial.app.domain.model

/**
 * Supported languages for spoken incoming caller name announcements via Android TextToSpeech.
 */
enum class AnnouncementLanguage(
    val languageTag: String,
    val displayName: String,
    val nativeName: String,
    val incomingTemplate: String,
    val spamTemplate: String
) {
    ENGLISH_IN(
        languageTag = "en-IN",
        displayName = "English (India)",
        nativeName = "English",
        incomingTemplate = "Incoming call from %s",
        spamTemplate = "Warning, suspected spam call from %s"
    ),
    HINDI(
        languageTag = "hi-IN",
        displayName = "Hindi",
        nativeName = "हिन्दी",
        incomingTemplate = "%s का कॉल आ रहा है",
        spamTemplate = "चेतावनी, संदिग्ध स्पैम कॉल, %s"
    ),
    BENGALI(
        languageTag = "bn-IN",
        displayName = "Bengali",
        nativeName = "বাংলা",
        incomingTemplate = "%s থেকে কল আসছে",
        spamTemplate = "সতর্কতা, সন্দেহজনক স্প্যাম কল, %s"
    ),
    TELUGU(
        languageTag = "te-IN",
        displayName = "Telugu",
        nativeName = "తెలుగు",
        incomingTemplate = "%s నుండి కాల్ వస్తోంది",
        spamTemplate = "హెచ్చరిక, అనుమానిత స్పామ్ కాల్, %s"
    ),
    MARATHI(
        languageTag = "mr-IN",
        displayName = "Marathi",
        nativeName = "मराठी",
        incomingTemplate = "%s यांचा कॉल येत आहे",
        spamTemplate = "सावधान, संशयित स्पॅम कॉल, %s"
    ),
    TAMIL(
        languageTag = "ta-IN",
        displayName = "Tamil",
        nativeName = "தமிழ்",
        incomingTemplate = "%s அழைக்கிறார்",
        spamTemplate = "எச்சரிக்கை, சந்தேகத்திற்குரிய ஸ்பேம் அழைப்பு, %s"
    ),
    GUJARATI(
        languageTag = "gu-IN",
        displayName = "Gujarati",
        nativeName = "ગુજરાતી",
        incomingTemplate = "%s નો કૉલ આવી રહ્યો છે",
        spamTemplate = "ચેતવણી, શંકાસ્પદ સ્પામ કૉલ, %s"
    ),
    KANNADA(
        languageTag = "kn-IN",
        displayName = "Kannada",
        nativeName = "ಕನ್ನಡ",
        incomingTemplate = "%s ಅವರಿಂದ ಕರೆ ಬರುತ್ತಿದೆ",
        spamTemplate = "ಎಚ್ಚರಿಕೆ, ಶಂಕಿತ ಸ್ಪ್ಯಾಮ್ ಕರೆ, %s"
    ),
    MALAYALAM(
        languageTag = "ml-IN",
        displayName = "Malayalam",
        nativeName = "മലയാളം",
        incomingTemplate = "%s വിളിക്കുന്നു",
        spamTemplate = "മുന്നറിയിപ്പ്, സംശയാസ്പദമായ സ്പാം കോൾ, %s"
    ),
    PUNJABI(
        languageTag = "pa-IN",
        displayName = "Punjabi",
        nativeName = "ਪੰਜਾਬੀ",
        incomingTemplate = "%s ਦੀ ਕਾਲ ਆ ਰਹੀ ਹੈ",
        spamTemplate = "ਚੇਤਾਵਨੀ, ਸ਼ੱਕੀ ਸਪੈਮ ਕਾਲ, %s"
    ),
    ODIA(
        languageTag = "or-IN",
        displayName = "Odia",
        nativeName = "ଓଡ଼ିଆ",
        incomingTemplate = "%s ଙ୍କ କଲ୍ ଆସୁଛି",
        spamTemplate = "ସତର୍କତା, ସନ୍ଦେହଜନକ ସ୍ପାମ୍ କଲ୍, %s"
    );

    fun formatAnnouncement(callerName: String, isSpam: Boolean): String {
        val spokenTarget = formatSpokenCaller(callerName)
        val template = if (isSpam) spamTemplate else incomingTemplate
        return template.format(spokenTarget)
    }

    companion object {
        /**
         * Makes raw phone numbers easier to understand aloud by spacing digits,
         * while preserving contact names as-is.
         */
        fun formatSpokenCaller(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return "Unknown Caller"
            val hasLetters = trimmed.any { it.isLetter() }
            return if (hasLetters) trimmed else trimmed.filter { it.isDigit() }.toCharArray().joinToString(" ")
        }
    }
}
