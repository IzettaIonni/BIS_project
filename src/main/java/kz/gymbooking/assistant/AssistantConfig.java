package kz.gymbooking.assistant;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AssistantProperties.class)
public class AssistantConfig {

    /**
     * Picks the model by {@code app.assistant.provider}; {@code auto} prefers Gemini when its key is set. Without an
     * API key the client reports itself as not configured and replies come from {@link FallbackResponder}.
     */
    @Bean
    public LlmClient llmClient(AssistantProperties props) {
        return useGemini(props) ? new GeminiLlmClient(props) : new ClaudeLlmClient(props);
    }

    static boolean useGemini(AssistantProperties props) {
        String provider = props.getProvider() == null ? "auto" : props.getProvider().trim().toLowerCase();
        return switch (provider) {
            case "gemini" -> true;
            case "claude" -> false;
            default -> {
                String key = props.getGemini().getApiKey();
                yield key != null && !key.isBlank();
            }
        };
    }
}
