package de.projektarbeit.maschinenverleih.chat;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import de.projektarbeit.maschinenverleih.service.AuditService;

/**
 * Herzstueck des Hilfe-Assistenten: ermittelt die Absicht (Schaltflaeche oder Freitext), prueft die Rechte und
 * gibt die Frage an den zustaendigen {@link ChatHandler}.
 * <p>
 * Regeln:
 * <ul>
 *   <li>Rechte werden hier auf dem Server geprueft - fuer die Anfrage selbst und fuer jeden Vorschlag in der
 *       Antwort. Der Browser bekommt nie eine Schaltflaeche fuer etwas, das der Benutzer nicht darf.</li>
 *   <li>Eine nicht erlaubte Aktion aus einer Schaltflaeche kann nur aus einer manipulierten Anfrage stammen:
 *       Sie landet wie jeder verweigerte Zugriff im Audit-Log. Freitext dagegen ist harmlos ("Ich suche einen
 *       Bagger" von der Buchhaltung) und bekommt nur einen freundlichen Hinweis.</li>
 *   <li>Nachrichten werden weder gespeichert noch protokolliert, und der Assistent aendert keine Daten.</li>
 * </ul>
 */
@Service
public class ChatService {

    private final Map<ChatAktion, ChatHandler> handler = new EnumMap<>(ChatAktion.class);
    private final AbsichtsErkennung erkennung;
    private final StartHandler startHandler;
    private final AuditService auditService;

    public ChatService(List<ChatHandler> alleHandler, AbsichtsErkennung erkennung, StartHandler startHandler,
            AuditService auditService) {
        for (ChatHandler einer : alleHandler) {
            if (handler.put(einer.aktion(), einer) != null) {
                throw new IllegalStateException("Zwei Chat-Handler fuer " + einer.aktion());
            }
        }
        for (ChatAktion aktion : ChatAktion.values()) {
            if (!handler.containsKey(aktion)) {
                throw new IllegalStateException("Kein Chat-Handler fuer " + aktion);
            }
        }
        this.erkennung = erkennung;
        this.startHandler = startHandler;
        this.auditService = auditService;
    }

    public ChatAntwort beantworte(ChatAnfrage anfrage, ChatBenutzer benutzer) {
        return beantworte(anfrage, benutzer, LocalDate.now());
    }

    /** Wie {@link #beantworte(ChatAnfrage, ChatBenutzer)} mit festem Datum (fuer Tests). */
    public ChatAntwort beantworte(ChatAnfrage anfrage, ChatBenutzer benutzer, LocalDate heute) {
        boolean ausSchaltflaeche = anfrage.aktion() != null;
        AbsichtsErkennung.Absicht absicht = ausSchaltflaeche
                ? new AbsichtsErkennung.Absicht(anfrage.aktion(), anfrage.parameter())
                : erkennung.erkenne(anfrage.text(), benutzer, heute);
        ChatHandler zustaendig = handler.get(absicht.aktion());

        if (!benutzer.darfEine(zustaendig.berechtigungen())) {
            protokolliere(ausSchaltflaeche, benutzer, absicht);
            return nichtErlaubt("Die Funktion „" + zustaendig.bezeichnung()
                    + "“ ist für Ihr Benutzerkonto nicht freigeschaltet.", benutzer);
        }
        if (!zustaendig.erlaubtFuer(benutzer, absicht.parameter())) {
            protokolliere(ausSchaltflaeche, benutzer, absicht);
            return nichtErlaubt(zustaendig.keineAuskunft(), benutzer);
        }
        ChatAntwort antwort = zustaendig.beantworte(new ChatKontext(benutzer, absicht.parameter(), heute));
        return nurErlaubteVorschlaege(antwort, benutzer);
    }

    private ChatAntwort nichtErlaubt(String hinweis, ChatBenutzer benutzer) {
        return nurErlaubteVorschlaege(new ChatAntwort(List.of(new Baustein.Hinweis(hinweis)),
                startHandler.startVorschlaege(benutzer)), benutzer);
    }

    private ChatAntwort nurErlaubteVorschlaege(ChatAntwort antwort, ChatBenutzer benutzer) {
        return antwort.nurVorschlaege(vorschlag -> {
            ChatHandler fuerVorschlag = handler.get(vorschlag.aktion());
            return benutzer.darfEine(fuerVorschlag.berechtigungen())
                    && fuerVorschlag.erlaubtFuer(benutzer, vorschlag.parameter());
        });
    }

    /** Nur Aktion und Benutzer - nie den Inhalt einer Nachricht. */
    private void protokolliere(boolean ausSchaltflaeche, ChatBenutzer benutzer, AbsichtsErkennung.Absicht absicht) {
        if (ausSchaltflaeche) {
            auditService.protokolliereZugriffVerweigert(benutzer.benutzername(), "chat", null,
                    "POST /chat/nachricht – Hilfe-Assistent: " + absicht.aktion() + " ohne Berechtigung");
        }
    }
}
