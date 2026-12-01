package kz.gymbooking.assistant;

/** The model gave no usable reply; the assistant answers from {@link FallbackResponder} instead. */
public class LlmUnavailableException extends RuntimeException {

    public LlmUnavailableException(String message) {
        super(message);
    }

    public LlmUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
