package kz.gymbooking.controller;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import kz.gymbooking.assistant.AssistantService;
import kz.gymbooking.assistant.ReplyLanguage;
import kz.gymbooking.dto.AssistantMessageRequest;
import kz.gymbooking.dto.AssistantMessageResponse;
import kz.gymbooking.dto.AssistantReplyResponse;
import kz.gymbooking.security.AuthUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Any authenticated role. */
@RestController
@RequestMapping("/assistant")
public class AssistantController {

    private final AssistantService assistant;

    public AssistantController(AssistantService assistant) {
        this.assistant = assistant;
    }

    @PostMapping("/messages")
    public AssistantReplyResponse send(@AuthenticationPrincipal Jwt jwt,
                                       @Valid @RequestBody AssistantMessageRequest req) {
        return assistant.send(AuthUser.from(jwt), req.text(), ReplyLanguage.parse(req.lang()));
    }

    @GetMapping("/messages")
    public List<AssistantMessageResponse> history(@AuthenticationPrincipal Jwt jwt,
                                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return assistant.history(AuthUser.from(jwt), limit);
    }

    @GetMapping("/suggestions")
    public List<String> suggestions(@RequestParam(required = false) String lang) {
        return assistant.suggestions(ReplyLanguage.parse(lang));
    }
}
