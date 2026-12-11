package de.projektarbeit.maschinenverleih.security;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import de.projektarbeit.maschinenverleih.model.Benutzer;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.repository.BenutzerRepository;

/**
 * AK 6 bei gleichzeitigen Anfragen: Die Pruefung "letzter aktiver Administrator" sperrt die Zeilen aller aktiven
 * Verwaltungskonten (SELECT ... FOR UPDATE). Eine zweite Pruefung wartet, bis die erste Transaktion fertig ist,
 * und sieht danach den neuen Stand. Zwei Administratoren koennen sich so nicht gleichzeitig gegenseitig
 * deaktivieren - einer von beiden bekommt 409.
 * <p>
 * Bewusst OHNE @Transactional: Die beiden Transaktionen laufen in zwei Threads und muessen wirklich committen.
 * Das Testkonto wird danach geloescht. Andere Konten werden waehrend des Tests nur kurz gesperrt, nie geaendert.
 */
@SpringBootTest
class LetzterAdminSperreIntegrationTest {

    private static final String PRAEFIX = "test-sperre-";

    @Autowired
    private BenutzerRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbc;

    private Benutzer testadmin;

    @BeforeEach
    void testkontoAnlegen() {
        testadmin = repository.save(new Benutzer(PRAEFIX + UUID.randomUUID().toString().substring(0, 8),
                new BCryptPasswordEncoder(4).encode("wird-nicht-benutzt"), Rolle.ADMINISTRATOR, null));
    }

    @AfterEach
    void aufraeumen() {
        jdbc.update("DELETE FROM benutzer WHERE benutzername LIKE ?", PRAEFIX + "%");
    }

    @Test
    void zweitePruefungWartetAufDieSperreUndSiehtDenNeuenStand() throws Exception {
        var transaktion = new TransactionTemplate(transactionManager);
        var gesperrt = new CountDownLatch(1);
        var freigeben = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            // Transaktion 1: sperrt alle aktiven Administratorkonten, deaktiviert das Testkonto und committet erst spaeter
            Future<?> erste = threads.submit(() -> transaktion.executeWithoutResult(status -> {
                var konto = repository.findeUndSperreAktiveAdministratoren().stream()
                        .filter(b -> b.getId().equals(testadmin.getId()))
                        .findFirst().orElseThrow();
                konto.setAktiv(false);
                repository.saveAndFlush(konto);
                gesperrt.countDown();
                warte(freigeben);
            }));
            assertThat(gesperrt.await(20, SECONDS)).isTrue();

            // Transaktion 2: dieselbe Pruefung muss warten, solange Transaktion 1 laeuft
            Future<List<Long>> zweite = threads.submit(() -> transaktion.execute(status ->
                    repository.findeUndSperreAktiveAdministratoren().stream().map(Benutzer::getId).toList()));
            assertThat(wartetAufZeilensperre()).as("zweite Pruefung wartet auf die Zeilensperre").isTrue();
            assertThat(zweite.isDone()).isFalse();

            freigeben.countDown();
            erste.get(20, SECONDS);
            // Nach dem Commit: Das deaktivierte Testkonto zaehlt nicht mehr als aktiver Administrator
            assertThat(zweite.get(20, SECONDS)).doesNotContain(testadmin.getId());
        } finally {
            freigeben.countDown();
            threads.shutdown();
            threads.awaitTermination(20, SECONDS);
        }
    }

    /** Fragt PostgreSQL, ob gerade eine Abfrage auf benutzer auf eine Sperre wartet (max. 10 Sekunden). */
    private boolean wartetAufZeilensperre() throws InterruptedException {
        for (int versuch = 0; versuch < 200; versuch++) {
            Long wartend = jdbc.queryForObject("SELECT COUNT(*) FROM pg_stat_activity WHERE datname = current_database() "
                    + "AND wait_event_type = 'Lock' AND query ILIKE '%benutzer%'", Long.class);
            if (wartend != null && wartend > 0) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    private static void warte(CountDownLatch signal) {
        try {
            if (!signal.await(20, SECONDS)) {
                throw new IllegalStateException("Kein Freigabesignal erhalten");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
