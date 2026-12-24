package dev.labdesk.controller;

import dev.labdesk.dto.Requests.Login;
import dev.labdesk.security.BearerToken;
import dev.labdesk.service.AuthService;
import dev.labdesk.vo.Answers;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class AuthController {
    private final AuthService auth;

    AuthController(AuthService auth) { this.auth = auth; }

    @GetMapping("/health")
    Map<String, String> health() { return Map.of("status", "UP"); }

    @PostMapping("/login")
    Answers.Login login(@Valid @RequestBody Login input) { return auth.login(input); }

    @PostMapping("/logout")
    Map<String, Boolean> logout(@RequestHeader("Authorization") String header) {
        auth.logout(BearerToken.extract(header));
        return Map.of("ok", true);
    }
}
