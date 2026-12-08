package tn.esprit.pi5eme.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.pi5eme.entity.User;

import java.util.Optional;

/** Recherche d'un utilisateur par e-mail, utilisée par le module actuariat. */
public interface UserLookupRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);
}
