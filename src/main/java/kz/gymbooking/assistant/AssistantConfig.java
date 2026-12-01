package kz.gymbooking.assistant;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AssistantProperties.class)
public class AssistantConfig {

    /** No model client is wired yet, so every reply comes from {@link FallbackResponder}. */
    @Bean
    public LlmClient llmClient() {
        return new NoLlmClient();
    }
}
