package tn.esprit.pi5eme.util;

import tn.esprit.pi5eme.entity.User;

/** "First L." — the only identity ever shown across modules. Never an email. */
public final class DisplayNames {

    private DisplayNames() {}

    public static String of(User u) {
        if (u == null) {
            return "Anonymous";
        }
        String last = u.getLastName() == null || u.getLastName().isBlank() ? ""
                : " " + u.getLastName().charAt(0) + ".";
        return u.getFirstName() + last;
    }
}
