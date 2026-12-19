package pl.printo3d.onedcutter.cutter1d.maintenance;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import pl.printo3d.onedcutter.cutter1d.models.user.UserModel;
import pl.printo3d.onedcutter.cutter1d.repo.UserRepo;

/**
 * Sprzątanie po starym bugu rejestracji (email = hasło jawnym tekstem, konta sprzed 2026-12-19).
 * Jeśli e-mail nie wygląda na e-mail albo pasuje do hasha hasła — czyścimy go (użytkownik zobaczy w profilu
 * prośbę o uzupełnienie). Idempotentne; po wyczyszczeniu kolejne starty nic nie zmieniają. W tle, żeby
 * bcrypt (celowo wolny) nie opóźniał gotowości poda.
 */
@Component
public class LeakedEmailCleanup {

    private static final Logger log = LoggerFactory.getLogger(LeakedEmailCleanup.class);

    private final UserRepo userRepo;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate tx;

    public LeakedEmailCleanup(UserRepo userRepo, PasswordEncoder passwordEncoder, TransactionTemplate tx) {
        this.userRepo = userRepo;
        this.passwordEncoder = passwordEncoder;
        this.tx = tx;
    }

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        int cleaned = run();
        if (cleaned > 0) {
            log.warn("Wyczyszczono e-mail u {} kont (zawierał hasło po starym bugu rejestracji).", cleaned);
        }
    }

    public int run() {
        Integer cleaned = tx.execute(status -> {
            int n = 0;
            for (UserModel user : userRepo.findAll()) {
                String email = user.getEmail();
                if (email == null) {
                    continue;
                }
                boolean leaked = !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
                        || (user.getPassword() != null && passwordEncoder.matches(email, user.getPassword()));
                if (leaked) {
                    user.setEmail(null);
                    userRepo.save(user);
                    n++;
                }
            }
            return n;
        });
        return cleaned == null ? 0 : cleaned;
    }
}
