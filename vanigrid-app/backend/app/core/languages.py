"""Supported Indian languages and localized assistant response templates."""

from __future__ import annotations

from dataclasses import dataclass


@dataclass(frozen=True)
class SupportedLanguage:
    bcp47: str
    iso639_1: str
    english_name: str
    native_name: str


SUPPORTED_LANGUAGES: dict[str, SupportedLanguage] = {
    "en-IN": SupportedLanguage("en-IN", "en", "English (India)", "English"),
    "hi-IN": SupportedLanguage("hi-IN", "hi", "Hindi", "हिन्दी"),
    "kn-IN": SupportedLanguage("kn-IN", "kn", "Kannada", "ಕನ್ನಡ"),
    "ta-IN": SupportedLanguage("ta-IN", "ta", "Tamil", "தமிழ்"),
    "te-IN": SupportedLanguage("te-IN", "te", "Telugu", "తెలుగు"),
    "ml-IN": SupportedLanguage("ml-IN", "ml", "Malayalam", "മലയാളം"),
}

ISO_TO_BCP47: dict[str, str] = {
    lang.iso639_1: lang.bcp47 for lang in SUPPORTED_LANGUAGES.values()
}
ISO_TO_BCP47["en"] = "en-IN"


def normalize_language(language: str | None) -> SupportedLanguage:
    """Normalize BCP-47 or ISO 639-1 language tag to a supported VaniGrid language."""
    if not language:
        return SUPPORTED_LANGUAGES["en-IN"]
    cleaned = language.strip()
    if cleaned in SUPPORTED_LANGUAGES:
        return SUPPORTED_LANGUAGES[cleaned]
    lower = cleaned.lower()
    for code, lang in SUPPORTED_LANGUAGES.items():
        if code.lower() == lower or lang.iso639_1 == lower:
            return lang
    prefix = lower.split("-")[0].split("_")[0]
    if prefix in ISO_TO_BCP47:
        return SUPPORTED_LANGUAGES[ISO_TO_BCP47[prefix]]
    return SUPPORTED_LANGUAGES["en-IN"]


RESPONSE_TEMPLATES: dict[str, dict[str, str]] = {
    "en-IN": {
        "reminder_saved": "I've saved a reminder for you to {title} for {when}.",
        "reminder_saved_no_time": "I've saved a reminder for you to {title}.",
        "reminder_clarify_period": "Would you like me to set that reminder for {day_label} morning or {day_label} evening?",
        "reminders_none": "You have no pending reminders{scope}.",
        "reminders_list": "You have {count} {noun}{scope}: {items}.",
        "reminder_completed": "I've marked '{title}' as completed.",
        "reminder_not_found": "I couldn't find a pending reminder matching '{query}'.",
        "reminder_deleted": "I've deleted the reminder '{title}'.",
        "memory_saved": "I've remembered that: {content}.",
        "memories_none": "I couldn't find any saved notes matching '{query}'.",
        "memories_found": "Here is what I remembered: {items}.",
        "help": "You can ask me to set a reminder, check your schedule, mark a task complete, or remember a personal note.",
        "unknown": "I didn't quite catch what you'd like me to do. You can say 'Remind me to...' or 'What do I need to do tomorrow?'",
    },
    "hi-IN": {
        "reminder_saved": "मैंने {when} के लिए '{title}' का रिमाइंडर सेव कर दिया है।",
        "reminder_saved_no_time": "मैंने '{title}' का रिमाइंडर सेव कर दिया है।",
        "reminder_clarify_period": "क्या आप यह रिमाइंडर {day_label} सुबह के लिए या शाम के लिए सेट करना चाहते हैं?",
        "reminders_none": "{scope} आपके कोई पेंडिंग रिमाइंडर नहीं हैं।",
        "reminders_list": "{scope} आपके {count} रिमाइंडर हैं: {items}।",
        "reminder_completed": "मैंने '{title}' को पूरा मार्क कर दिया है।",
        "reminder_not_found": "मुझे '{query}' से मिलता कोई पेंडिंग रिमाइंडर नहीं मिला।",
        "reminder_deleted": "मैंने '{title}' रिमाइंडर हटा दिया है।",
        "memory_saved": "मैंने यह याद रख लिया है: {content}।",
        "memories_none": "मुझे '{query}' से जुड़ी कोई सेव की गई बात नहीं मिली।",
        "memories_found": "मैंने यह याद रखा था: {items}।",
        "help": "आप मुझसे रिमाइंडर सेट करने, कल का काम पूछने, या कोई ज़रूरी बात याद रखने के लिए कह सकते हैं।",
        "unknown": "माफ़ कीजिए, मैं पूरी तरह समझ नहीं पाया। कृपया रिमाइंडर या नोट के लिए फिर से बोलें।",
    },
    "kn-IN": {
        "reminder_saved": "{when} ಗೆ '{title}' ಜ್ಞಾಪನೆಯನ್ನು ಉಳಿಸಿದ್ದೇನೆ.",
        "reminder_saved_no_time": "'{title}' ಜ್ಞಾಪನೆಯನ್ನು ಉಳಿಸಿದ್ದೇನೆ.",
        "reminder_clarify_period": "ಈ ಜ್ಞಾಪನೆಯನ್ನು {day_label} ಬೆಳಿಗ್ಗೆ ಅಥವಾ ಸಂಜೆ ಹೊಂದಿಸಬೇಕೆ?",
        "reminders_none": "{scope} ಯಾವುದೇ ಬಾಕಿ ಜ್ಞಾಪನೆಗಳಿಲ್ಲ.",
        "reminders_list": "{scope} ನಿಮ್ಮ {count} ಜ್ಞಾಪನೆಗಳಿವೆ: {items}.",
        "reminder_completed": "'{title}' ಪೂರ್ಣಗೊಂಡಿದೆ ಎಂದು ಗುರುತಿಸಿದ್ದೇನೆ.",
        "reminder_not_found": "'{query}' ಗೆ ಹೊಂದುವ ಜ್ಞಾಪನೆ ಕಂಡುಬಂದಿಲ್ಲ.",
        "reminder_deleted": "'{title}' ಜ್ಞಾಪನೆಯನ್ನು ಅಳಿಸಿದ್ದೇನೆ.",
        "memory_saved": "ಇದನ್ನು ನೆನಪಿಟ್ಟುಕೊಂಡಿದ್ದೇನೆ: {content}.",
        "memories_none": "'{query}' ಗೆ ಸಂಬಂಧಿಸಿದ ಯಾವುದೇ ಟಿಪ್ಪಣಿ ಕಂಡುಬಂದಿಲ್ಲ.",
        "memories_found": "ನಾನು ನೆನಪಿಟ್ಟುಕೊಂಡಿರುವುದು: {items}.",
        "help": "ಜ್ಞಾಪನೆ ಸೇರಿಸಲು, ನಿಮ್ಮ ಕೆಲಸಗಳನ್ನು ಕೇಳಲು ಅಥವಾ ವೈಯಕ್ತಿಕ ಟಿಪ್ಪಣಿ ಉಳಿಸಲು ನನಗೆ ಹೇಳಬಹುದು.",
        "unknown": "ಕ್ಷಮಿಸಿ, ನಿಮ್ಮ ವಿನಂತಿ ಸ್ಪಷ್ಟವಾಗಿಲ್ಲ. ದಯವಿಟ್ಟು ಮತ್ತೆ ಹೇಳಿ.",
    },
    "ta-IN": {
        "reminder_saved": "{when} அன்று '{title}' நினைவூட்டலை சேமித்துவிட்டேன்.",
        "reminder_saved_no_time": "'{title}' நினைவூட்டலை சேமித்துவிட்டேன்.",
        "reminder_clarify_period": "இந்த நினைவூட்டலை {day_label} காலை அல்லது மாலை அமைக்க வேண்டுமா?",
        "reminders_none": "{scope} நிலுவையில் உள்ள நினைவூட்டல்கள் எதுவும் இல்லை.",
        "reminders_list": "{scope} உங்களுக்கு {count} நினைவூட்டல்கள் உள்ளன: {items}.",
        "reminder_completed": "'{title}' முடிந்தது எனக் குறித்துவிட்டேன்.",
        "reminder_not_found": "'{query}' உடன் பொருந்தும் நினைவூட்டல் கிடைக்கவில்லை.",
        "reminder_deleted": "'{title}' நினைவூட்டலை நீக்கிவிட்டேன்.",
        "memory_saved": "இதை நினைவில் வைத்துக்கொண்டேன்: {content}.",
        "memories_none": "'{query}' தொடர்பான குறிப்புகள் எதுவும் இல்லை.",
        "memories_found": "நான் நினைவில் வைத்திருந்தது: {items}.",
        "help": "நினைவூட்டல் அமைக்க, அட்டவணையைக் கேட்க அல்லது முக்கிய குறிப்பைச் சேமிக்க என்னிடம் கூறலாம்.",
        "unknown": "மன்னிக்கவும், உங்கள் கோரிக்கை புரியவில்லை. தயவுசெய்து மீண்டும் கூறவும்.",
    },
    "te-IN": {
        "reminder_saved": "{when} కోసం '{title}' రిమైండర్‌ను సేవ్ చేశాను.",
        "reminder_saved_no_time": "'{title}' రిమైండర్‌ను సేవ్ చేశాను.",
        "reminder_clarify_period": "ఈ రిమైండర్‌ను {day_label} ఉదయం లేదా సాయంత్రం సెట్ చేయమంటారా?",
        "reminders_none": "{scope} పెండింగ్ రిమైండర్లు ఏవీ లేవు.",
        "reminders_list": "{scope} మీకు {count} రిమైండర్లు ఉన్నాయి: {items}.",
        "reminder_completed": "'{title}' పూర్తయినట్లు గుర్తించాను.",
        "reminder_not_found": "'{query}' తో సరిపోలే రిమైండర్ దొరకలేదు.",
        "reminder_deleted": "'{title}' రిమైండర్‌ను తొలగించాను.",
        "memory_saved": "దీన్ని గుర్తుపెట్టుకున్నాను: {content}.",
        "memories_none": "'{query}' కు సంబంధించిన నోట్స్ ఏవీ దొరకలేదు.",
        "memories_found": "నేను గుర్తుపెట్టుకున్నది: {items}.",
        "help": "రిమైండర్ సెట్ చేయమని, మీ షెడ్యూల్ అడగమని లేదా ముఖ్యమైన విషయం గుర్తుపెట్టుకోమని నన్ను అడగవచ్చు.",
        "unknown": "క్షమించండి, నాకు సరిగ్గా అర్థం కాలేదు. దయచేసి మళ్లీ చెప్పండి.",
    },
    "ml-IN": {
        "reminder_saved": "{when} സമയത്തേക്ക് '{title}' ഓർമ്മപ്പെടുത്തൽ സേവ് ചെയ്തിട്ടുണ്ട്.",
        "reminder_saved_no_time": "'{title}' ഓർമ്മപ്പെടുത്തൽ സേവ് ചെയ്തിട്ടുണ്ട്.",
        "reminder_clarify_period": "ഈ ഓർമ്മപ്പെടുത്തൽ {day_label} രാവിലെയോ വൈകുന്നേരമോ സജ്ജീകരിക്കണോ?",
        "reminders_none": "{scope} തീർപ്പാകാത്ത ഓർമ്മപ്പെടുത്തലുകൾ ഒന്നുമില്ല.",
        "reminders_list": "{scope} നിങ്ങൾക്ക് {count} ഓർമ്മപ്പെടുത്തലുകൾ ഉണ്ട്: {items}.",
        "reminder_completed": "'{title}' പൂർത്തിയായതായി അടയാളപ്പെടുത്തി.",
        "reminder_not_found": "'{query}' മായി പൊരുത്തപ്പെടുന്ന ഓർമ്മപ്പെടുത്തൽ കണ്ടെത്താനായില്ല.",
        "reminder_deleted": "'{title}' ഓർമ്മപ്പെടുത്തൽ നീക്കം ചെയ്തു.",
        "memory_saved": "ഇത് ഓർത്തുവച്ചിട്ടുണ്ട്: {content}.",
        "memories_none": "'{query}' മായി ബന്ധപ്പെട്ട കുറിപ്പുകൾ ഒന്നുമില്ല.",
        "memories_found": "ഞാൻ ഓർത്തുവച്ചത്: {items}.",
        "help": "ഓർമ്മപ്പെടുത്തൽ ചേർക്കാനും നിങ്ങളുടെ കാര്യങ്ങൾ അറിയാനും പ്രധാന വിവരങ്ങൾ ഓർത്തുവയ്ക്കാനും എന്നോട് പറയാം.",
        "unknown": "ക്ഷമിക്കണം, എനിക്ക് വ്യക്തമായി മനസ്സിലായില്ല. ദയവായി വീണ്ടും പറയൂ.",
    },
}


def get_template(language: str, key: str) -> str:
    """Return localized response template with English fallback."""
    lang = normalize_language(language).bcp47
    return RESPONSE_TEMPLATES.get(lang, RESPONSE_TEMPLATES["en-IN"]).get(
        key, RESPONSE_TEMPLATES["en-IN"][key]
    )
