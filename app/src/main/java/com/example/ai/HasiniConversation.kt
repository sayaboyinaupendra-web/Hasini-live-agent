package com.example.ai

import java.util.Locale
import java.text.Normalizer

/** Exact conversational intents only; device commands must continue to the action router. */
object HasiniConversation {
    fun reply(input: String, telugu: Boolean): String? {
        val q = Normalizer.normalize(input, Normalizer.Form.NFC)
            .trim().lowercase(Locale.ROOT)
            .trim { it.isWhitespace() || Character.getType(it) in setOf(
                Character.CONNECTOR_PUNCTUATION.toInt(), Character.DASH_PUNCTUATION.toInt(),
                Character.START_PUNCTUATION.toInt(), Character.END_PUNCTUATION.toInt(),
                Character.INITIAL_QUOTE_PUNCTUATION.toInt(), Character.FINAL_QUOTE_PUNCTUATION.toInt(),
                Character.OTHER_PUNCTUATION.toInt()
            ) }
            .replace(Regex("\\s+"), " ")
        if (q in setOf("clear conversation", "clear chat", "forget this conversation",
                "చాట్ క్లియర్ చెయ్యి", "చాట్ క్లియర్ చేయి", "ఈ సంభాషణ మర్చిపో")) {
            ConversationMemory.clear()
            return if (telugu) "ప్రస్తుత సంభాషణ జ్ఞాపకాన్ని క్లియర్ చేశాను. సేవ్ చేసిన ఇతర సమాచారం తొలగించబడదు."
            else "I cleared the current conversation memory. Other saved information was not deleted."
        }
        val answer = when (q) {
            "hi", "hello", "hey", "హాయ్", "హలో", "నమస్కారం" ->
                "హాయ్! నేను హసిని. నీకు ఏం సహాయం కావాలి?" to "Hi! I'm Hasini. How can I help?"
            "ఎలా ఉన్నావు", "ఎలా ఉన్నారు", "how are you", "ela unnav", "ela unnaru" ->
                "నేను బాగున్నాను! నువ్వు ఎలా ఉన్నావు?" to "I'm doing well! How are you?"
            "నీ పేరు ఏమిటి", "నీ పేరేంటి", "నీ పేరు ఏంటి", "what is your name", "what's your name", "ni peru enti" ->
                "నా పేరు హసిని. నేను నీ Android AI అసిస్టెంట్‌ని." to "My name is Hasini. I'm your Android AI assistant."
            "నువ్వు ఎవరు", "who are you", "nuvvu evaru" ->
                "నేను హసిని, నీకు ప్రశ్నలకు సమాధానాలు చెప్పే, ఫోన్ పనుల్లో సహాయపడే AI అసిస్టెంట్‌ని." to "I'm Hasini, an AI assistant that answers questions and helps with phone tasks."
            "ధన్యవాదాలు", "థాంక్స్", "thanks", "thank you", "dhanyavadalu" ->
                "ఎప్పుడైనా! ఇంకా ఏమైనా సహాయం కావాలా?" to "You're welcome! Is there anything else I can help with?"
            "శుభోదయం", "good morning", "subhodayam" ->
                "శుభోదయం! ఈరోజు ఏం చేద్దాం?" to "Good morning! What shall we do today?"
            "శుభరాత్రి", "good night", "subharatri" ->
                "శుభరాత్రి! బాగా విశ్రాంతి తీసుకో." to "Good night! Rest well."
            "సహాయం", "ఏం చేయగలవు", "what can you do", "help", "em cheyagalavu" ->
                "ప్రశ్నలకు సమాధానాలు చెప్పగలను, యాప్స్ తెరవడంలో, అలారాలు, ఫోన్ సెట్టింగ్స్‌లో సహాయపడగలను. ఏం కావాలో చెప్పు." to "I can answer questions and help open apps, set alarms, and manage phone settings. What do you need?"
            else -> return null
        }
        return if (telugu) answer.first else answer.second
    }
}
