package kz.gymbooking.assistant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The rule-based reply follows the UI language; unknown languages fall back to Russian. */
class ReplyLanguageFallbackTest {

    private final FallbackResponder responder = new FallbackResponder();

    @Test
    void parse_knownAndUnknownValues() {
        assertEquals(ReplyLanguage.EN, ReplyLanguage.parse("en"));
        assertEquals(ReplyLanguage.KZ, ReplyLanguage.parse("KZ"));
        assertEquals(ReplyLanguage.KZ, ReplyLanguage.parse("kk"));
        assertEquals(ReplyLanguage.RU, ReplyLanguage.parse(null));
        assertEquals(ReplyLanguage.RU, ReplyLanguage.parse("fr"));
    }

    @Test
    void reply_withoutContext_isInRequestedLanguage() {
        assertTrue(responder.reply(null, "q", ReplyLanguage.EN).startsWith("The AI assistant is unavailable"));
        assertTrue(responder.reply(null, "q", ReplyLanguage.KZ).startsWith("ЖИ-көмекші"));
        assertEquals(FallbackResponder.UNAVAILABLE, responder.reply(null, "q", ReplyLanguage.RU));
        assertEquals(FallbackResponder.UNAVAILABLE, responder.reply(null, "q"));
    }
}
