package kz.gymbooking.assistant;

/** Language of the UI the question came from; used for the rule-based replies and suggestions. */
public enum ReplyLanguage {
    EN, RU, KZ;

    /** Unknown or missing values fall back to Russian, the gym's main language. */
    public static ReplyLanguage parse(String value) {
        if (value == null) {
            return RU;
        }
        return switch (value.trim().toUpperCase()) {
            case "EN" -> EN;
            case "KZ", "KK" -> KZ;
            default -> RU;
        };
    }
}
