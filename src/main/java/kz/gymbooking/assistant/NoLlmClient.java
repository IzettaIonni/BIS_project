package kz.gymbooking.assistant;

/** Stand-in used while no model client is wired: the assistant always answers from {@link FallbackResponder}. */
public class NoLlmClient implements LlmClient {

    @Override
    public boolean isConfigured() {
        return false;
    }

    @Override
    public String complete(LlmRequest request) {
        throw new LlmUnavailableException("No language model is configured");
    }
}
