package com.example.data

enum class AppLanguage(
    val displayName: String,
    val nativeLabel: String,
    val bcp47Tag: String,
    val shortBadge: String,
    val localizedGreeting: String,
    val localizedCallbackReply: String
) {
    AUTO(
        displayName = "Auto-Detect",
        nativeLabel = "Matches caller language",
        bcp47Tag = "",
        shortBadge = "AUTO",
        localizedGreeting = "Hello, I am {name}'s personal assistant. They are busy right now—how may I help you? Please tell me who is calling and the reason for your call. If it is urgent, I will connect you right away.",
        localizedCallbackReply = "Thank you for calling. They are unavailable right now, so please try calling back again later. Goodbye."
    ),
    ENGLISH(
        displayName = "English",
        nativeLabel = "English",
        bcp47Tag = "en-US",
        shortBadge = "EN",
        localizedGreeting = "Hello, I am {name}'s personal assistant. They are busy right now—how may I help you? Please tell me who is calling and the reason for your call. If it is urgent, I will connect you right away.",
        localizedCallbackReply = "Thank you for calling. They are unavailable right now, so please try calling back again later. Goodbye."
    ),
    HINDI(
        displayName = "Hindi",
        nativeLabel = "हिन्दी",
        bcp47Tag = "hi-IN",
        shortBadge = "HI",
        localizedGreeting = "नमस्ते, मैं {name} का निजी सहायक हूँ। वे अभी व्यस्त हैं—मैं आपकी कैसे मदद कर सकता हूँ? कृपया अपना नाम और कॉल करने का कारण बताएं। अगर यह ज़रूरी है, तो मैं अभी कनेक्ट कर दूँगा।",
        localizedCallbackReply = "कॉल करने के लिए धन्यवाद। वे अभी उपलब्ध नहीं हैं, कृपया बाद में फिर से कॉल करें। नमस्ते।"
    ),
    MANIPURI(
        displayName = "Manipuri",
        nativeLabel = "মৈতৈলোন্ (Meiteilon)",
        bcp47Tag = "mni-IN",
        shortBadge = "MNI",
        localizedGreeting = "Khurumjari, ei {name} gi personal assistant ni. Mahak houjik busy oiri—ei karamna mateng pangba yagani? Chanbiduna nakhoigi ming amasung kouriba maram adu haibiyu. Urgent oirabadi ei houjik connect toujagani.",
        localizedCallbackReply = "Kourakpagi thagatchari. Houjik mahak available oide, chanbiduna matungda amuk kourakpiyu. Thagatchari."
    ),
    BENGALI(
        displayName = "Bengali",
        nativeLabel = "বাংলা",
        bcp47Tag = "bn-IN",
        shortBadge = "BN",
        localizedGreeting = "নমস্কার, আমি {name}-এর ব্যক্তিগত সহকারী। উনি এখন ব্যস্ত আছেন—আমি কীভাবে সাহায্য করতে পারি? অনুগ্রহ করে আপনার নাম ও কল করার কারণ বলুন। জরুরি হলে আমি এখনই সংযুক্ত করে দেব।",
        localizedCallbackReply = "কল করার জন্য ধন্যবাদ। উনি এখন উপলব্ধ নন, অনুগ্রহ করে পরে আবার কল করুন।"
    ),
    ASSAMESE(
        displayName = "Assamese",
        nativeLabel = "অসমীয়া",
        bcp47Tag = "as-IN",
        shortBadge = "AS",
        localizedGreeting = "নমস্কাৰ, মই {name}-ৰ ব্যক্তিগত সহায়ক। তেওঁ এতিয়া ব্যস্ত—মই কেনেকৈ সহায় কৰিব পাৰোঁ? অনুগ্ৰহ কৰি আপোনাৰ নাম আৰু ফোন কৰাৰ কাৰণ জনাওক।",
        localizedCallbackReply = "ফোন কৰাৰ বাবে ধন্যবাদ। তেওঁ এতিয়া উপলব্ধ নহয়, অনুগ্ৰহ কৰি পাছত আকৌ ফোন কৰক।"
    ),
    TAMIL(
        displayName = "Tamil",
        nativeLabel = "தமிழ்",
        bcp47Tag = "ta-IN",
        shortBadge = "TA",
        localizedGreeting = "வணக்கம், நான் {name} அவர்களின் தனிப்பட்ட உதவியாளர். அவர்கள் தற்போது பிஸியாக உள்ளனர்—தயவுசெய்து உங்கள் பெயர் மற்றும் அழைப்பின் காரணத்தை கூறவும்.",
        localizedCallbackReply = "அழைத்ததற்கு நன்றி. அவர்கள் இப்போது கிடைக்கவில்லை, தயவுசெய்து பிறகு மீண்டும் அழைக்கவும்."
    ),
    TELUGU(
        displayName = "Telugu",
        nativeLabel = "తెలుగు",
        bcp47Tag = "te-IN",
        shortBadge = "TE",
        localizedGreeting = "నమస్కారం, నేను {name} యొక్క వ్యక్తిగత సహాయకుడిని. వారు ఇప్పుడు బిజీగా ఉన్నారు—దయచేసి మీ పేరు మరియు కాల్ చేసిన కారణాన్ని చెప్పండి.",
        localizedCallbackReply = "కాల్ చేసినందుకు ధన్యవాదాలు. వారు ఇప్పుడు అందుబాటులో లేరు, దయచేసి తర్వాత మళ్లీ కాల్ చేయండి."
    ),
    SPANISH(
        displayName = "Spanish",
        nativeLabel = "Español",
        bcp47Tag = "es-ES",
        shortBadge = "ES",
        localizedGreeting = "Hola, soy el asistente personal de {name}. En este momento está ocupado—¿cómo puedo ayudarle? Por favor dígame quién llama y el motivo de su llamada.",
        localizedCallbackReply = "Gracias por llamar. No está disponible ahora mismo, por favor intente llamar más tarde. Adiós."
    ),
    FRENCH(
        displayName = "French",
        nativeLabel = "Français",
        bcp47Tag = "fr-FR",
        shortBadge = "FR",
        localizedGreeting = "Bonjour, je suis l'assistant personnel de {name}. Il est occupé pour le moment—comment puis-je vous aider ? Veuillez indiquer votre nom et le motif de votre appel.",
        localizedCallbackReply = "Merci d'avoir appelé. Il est indisponible actuellement, veuillez rappeler plus tard. Au revoir."
    ),
    ARABIC(
        displayName = "Arabic",
        nativeLabel = "العربية",
        bcp47Tag = "ar-SA",
        shortBadge = "AR",
        localizedGreeting = "مرحباً، أنا المساعد الشخصي لـ {name}. إنه مشغول حالياً—كيف يمكنني مساعدتك؟ يرجى ذكر اسمك وسبب الاتصال.",
        localizedCallbackReply = "شكراً لاتصالك. غير متاح حالياً، يرجى معاودة الاتصال لاحقاً."
    ),
    JAPANESE(
        displayName = "Japanese",
        nativeLabel = "日本語",
        bcp47Tag = "ja-JP",
        shortBadge = "JA",
        localizedGreeting = "こんにちは、{name}のアシスタントです。現在手が離せませんので、お名前とご用件をお伺いできますでしょうか。急用でしたらおつなぎします。",
        localizedCallbackReply = "お電話ありがとうございます。現在対応できませんので、恐れ入りますが後ほどおかけ直しください。"
    );

    companion object {
        val briefLanguages: List<AppLanguage> = entries.filter { it != AUTO }

        fun fromKey(key: String?): AppLanguage {
            return entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: AUTO
        }

        fun fromBcp47(tag: String?): AppLanguage {
            if (tag.isNullOrBlank()) return AUTO
            val prefix = tag.lowercase().substringBefore("-")
            return entries.firstOrNull {
                it.bcp47Tag.equals(tag, ignoreCase = true) ||
                    (it.bcp47Tag.isNotEmpty() && it.bcp47Tag.lowercase().substringBefore("-") == prefix)
            } ?: AUTO
        }
    }
}
