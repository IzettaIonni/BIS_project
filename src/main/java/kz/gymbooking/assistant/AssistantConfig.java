package kz.gymbooking.assistant;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AssistantProperties.class)
public class AssistantConfig {

    /** Without an API key the client reports itself as not configured and replies come from {@link FallbackResponder}. */
    @Bean
    public LlmClient llmClient(AssistantProperties props) {
        return new ClaudeLlmClient(props);
    }
}
