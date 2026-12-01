package kz.gymbooking.assistant;

/** The language model behind the assistant. Implementations never log the API key, the prompt or the reply. */
public interface LlmClient {

    /** False when no API key is set: the assistant then answers from {@link FallbackResponder} without a call. */
    boolean isConfigured();

    /**
     * Asks the model and returns its reply text.
     *
     * @throws LlmUnavailableException on a transport error, timeout, refusal or an empty reply
     */
    String complete(LlmRequest request);
}
