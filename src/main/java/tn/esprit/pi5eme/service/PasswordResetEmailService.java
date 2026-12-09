package tn.esprit.pi5eme.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PasswordResetEmailService {
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${app.mail.from:no-reply@tradefy.invalid}")
    private String from;

    @Value("${app.frontend.reset-url:http://localhost:4200/reset-password}")
    private String resetUrl;

    public boolean send(String email, String token) {
        try {
            JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
            if (mailSender == null) {
                log.warn("SMTP n'est pas configuré : aucun courriel de réinitialisation n'a été envoyé.");
                return false;
            }
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(email);
            message.setSubject("Réinitialisation de votre mot de passe Tradefy TN");
            message.setText("Pour choisir un nouveau mot de passe, ouvrez ce lien (valide 15 minutes) :\n\n"
                    + resetUrl + "?token=" + token + "\n\nSi vous n'avez pas demandé cette réinitialisation, ignorez ce message.");
            mailSender.send(message);
            return true;
        } catch (MailException ex) {
            log.warn("Envoi du courriel de réinitialisation impossible.");
            return false;
        }
    }
}
