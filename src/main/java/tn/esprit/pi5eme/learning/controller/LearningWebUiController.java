package tn.esprit.pi5eme.learning.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Contrôleur Web servant les interfaces de démonstration.
 * La vue d'administration (/api/admin/learning/ui) est strictement protégée par ROLE_ADMIN
 * et aucune route de test publique n'est exposée.
 */
@RestController
@RequiredArgsConstructor
public class LearningWebUiController {

    @GetMapping(value = "/api/learning/ui/dashboard", produces = MediaType.TEXT_HTML_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<String> getDashboardHtml() throws IOException {
        ClassPathResource resource = new ClassPathResource("static/dashboard.html");
        String content = StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
        return ResponseEntity.ok(content);
    }

    @GetMapping(value = "/api/admin/learning/ui", produces = MediaType.TEXT_HTML_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<String> getAdminHtml() throws IOException {
        ClassPathResource resource = new ClassPathResource("static/admin.html");
        String content = StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
        return ResponseEntity.ok(content);
    }
}
