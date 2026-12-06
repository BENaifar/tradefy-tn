package tn.esprit.pi5eme.learning.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.repository.UserRepository;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthenticatedUserService {

    private final UserRepository userRepository;

    /**
     * Recupere l'entite User correspondant a l'utilisateur authentifie dans la requete courante.
     * Le module ne dépend que du nom principal fourni par Spring Security (email).
     */
    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new BadRequestException("Aucun utilisateur authentifie n'a ete trouve dans la session");
        }

        String rawEmail = authentication.getName();
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur non trouve avec l'email: " + email));
    }
}

