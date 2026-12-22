package com.krikbuzz.service;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ModerationService {

    private static final List<Pattern> BLOCKED_PATTERNS = List.of(
            Pattern.compile("\\b(idiot|moron|loser|stupid\\s+fool|trash|bastard|bitch|fuck\\w*|shit\\w*|asshole|dickhead)\\b"),
            Pattern.compile("\\b(kill\\s+yourself|i\\s+will\\s+kill\\s+you|go\\s+die|murder\\s+you|bomb\\s+the)\\b"),
            Pattern.compile("\\b(slur|scam\\s+link|free\\s+crypto)\\b")
    );

    private final GeminiClient geminiClient;

    public boolean isAllowed(String text) {
        String normalized = text.toLowerCase(Locale.ROOT).trim();
        for (Pattern p : BLOCKED_PATTERNS) {
            if (p.matcher(normalized).find()) {
                return false;
            }
        }
        String prompt = """
                You are a strict chat moderator for a live cricket match fan chat.
                Friendly banter like "come on India!" or "what a terrible shot" is ALLOWED.
                Hate speech, slurs, harassment, profanity, sexual content, spam, or threats of violence must be BLOCKED.
                Respond with EXACTLY one word: ALLOW or BLOCK.

                Message: "%s"
                """.formatted(text.replace("\"", "'"));

        Optional<String> verdict = geminiClient.generate(prompt);
        if (verdict.isEmpty()) {
            return true;
        }
        String cleaned = verdict.get().trim().toUpperCase(Locale.ROOT);
        return "ALLOW".equals(cleaned);
    }
}