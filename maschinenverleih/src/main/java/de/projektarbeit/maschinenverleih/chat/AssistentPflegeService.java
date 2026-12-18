package de.projektarbeit.maschinenverleih.chat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.projektarbeit.maschinenverleih.dto.ChatFaqRequest;
import de.projektarbeit.maschinenverleih.dto.ChatHinweisRequest;
import de.projektarbeit.maschinenverleih.dto.ChatSynonymRequest;
import de.projektarbeit.maschinenverleih.model.AuditAktion;
import de.projektarbeit.maschinenverleih.model.ChatFaq;
import de.projektarbeit.maschinenverleih.model.ChatHinweis;
import de.projektarbeit.maschinenverleih.model.ChatSynonym;
import de.projektarbeit.maschinenverleih.model.Kategorie;
import de.projektarbeit.maschinenverleih.model.Rolle;
import de.projektarbeit.maschinenverleih.model.Standort;
import de.projektarbeit.maschinenverleih.repository.ChatFaqRepository;
import de.projektarbeit.maschinenverleih.repository.ChatHinweisRepository;
import de.projektarbeit.maschinenverleih.repository.ChatSynonymRepository;
import de.projektarbeit.maschinenverleih.repository.KategorieRepository;
import de.projektarbeit.maschinenverleih.repository.StandortRepository;
import de.projektarbeit.maschinenverleih.service.AuditService;

/**
 * Pflege des Hilfe-Assistenten (Seite /assistent): haeufige Fragen, eigene Begriffe und befristete Hinweise.
 * Nur mit CHAT_PFLEGEN (Administrator, Sachbearbeitung) - erzwungen durch die URL-Regel /assistent/** und hier.
 * <ul>
 *   <li>Jede Aenderung steht mit altem und neuem Stand im Audit-Log (Tabellen chat_faq, chat_synonym,
 *       chat_hinweis).</li>
 *   <li>Nach dem Speichern verwerfen FAQ- und Begriffskatalog ihren Zwischenspeicher ({@link AssistentGeaendert});
 *       der Assistent antwortet sofort mit dem neuen Stand.</li>
 *   <li>Texte erscheinen im Chat immer als reiner Text (textContent), nie als HTML - auch ein eingegebenes
 *       &lt;script&gt; bleibt harmlos. Links sind nur innerhalb der Anwendung erlaubt.</li>
 * </ul>
 */
@Service
@PreAuthorize("hasAuthority('CHAT_PFLEGEN')")
@Transactional
public class AssistentPflegeService {

    static final int MAX_LINKS = 5;
    static final int MAX_SCHRITTE = 12;
    /** Ein Hinweis gilt hoechstens ein Jahr - damit keiner "fuer immer" vergessen wird. */
    static final int MAX_HINWEIS_TAGE = 366;

    static final String TABELLE_FAQ = "chat_faq";
    static final String TABELLE_BEGRIFF = "chat_synonym";
    static final String TABELLE_HINWEIS = "chat_hinweis";

    static final String WORT_ERSETZEN = "wort";
    private static final Pattern BEDEUTUNG = Pattern.compile("(kategorie|standort)-(\\d{1,18})");
    private static final Pattern WORT = Pattern.compile("[a-z0-9]{2,50}");

    /** Stand einer Frage fuer das Audit-Log. */
    record FaqStand(String frage, String antwort, String schritte, String links, String stichwoerter,
            Set<Rolle> zielgruppen, int reihenfolge, boolean aufStart, boolean sucheAnbieten, boolean aktiv) {

        static FaqStand von(ChatFaq f) {
            return new FaqStand(f.getFrage(), f.getAntwort(), f.getSchritte(), f.getLinks(), f.getStichwoerter(),
                    f.getZielgruppen().isEmpty() ? Set.of() : EnumSet.copyOf(f.getZielgruppen()), f.getReihenfolge(),
                    f.isAufStart(), f.isSucheAnbieten(), f.isAktiv());
        }
    }

    record HinweisStand(String text, LocalDate gueltigVon, LocalDate gueltigBis) {

        static HinweisStand von(ChatHinweis h) {
            return new HinweisStand(h.getText(), h.getGueltigVon(), h.getGueltigBis());
        }
    }

    record BegriffStand(String begriff, String bedeutung) {

        static BegriffStand von(ChatSynonym s) {
            return new BegriffStand(s.getBegriff(), AssistentPflegeService.bedeutung(s));
        }
    }

    private final ChatFaqRepository fragen;
    private final ChatHinweisRepository hinweise;
    private final ChatSynonymRepository begriffe;
    private final KategorieRepository kategorien;
    private final StandortRepository standorte;
    private final AuditService audit;
    private final ApplicationEventPublisher ereignisse;

    public AssistentPflegeService(ChatFaqRepository fragen, ChatHinweisRepository hinweise,
            ChatSynonymRepository begriffe, KategorieRepository kategorien, StandortRepository standorte,
            AuditService audit, ApplicationEventPublisher ereignisse) {
        this.fragen = fragen;
        this.hinweise = hinweise;
        this.begriffe = begriffe;
        this.kategorien = kategorien;
        this.standorte = standorte;
        this.audit = audit;
        this.ereignisse = ereignisse;
    }

    // ---------- Haeufige Fragen ----------

    @Transactional(readOnly = true)
    public List<ChatFaq> alleFragen() {
        return fragen.alleSortiert();
    }

    @Transactional(readOnly = true)
    public ChatFaq frage(Long id) {
        return fragen.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diese Frage gibt es nicht (mehr)."));
    }

    public ChatFaq frageAnlegen(ChatFaqRequest request) {
        pruefeFrage(request, null);
        var faq = new ChatFaq();
        uebernimm(faq, request);
        faq = fragen.save(faq);
        audit.protokolliere(AuditAktion.ANGELEGT, TABELLE_FAQ, faq.getId(), null, FaqStand.von(faq));
        geaendert();
        return faq;
    }

    public ChatFaq frageAendern(Long id, ChatFaqRequest request) {
        ChatFaq faq = frage(id);
        pruefeFrage(request, id);
        FaqStand alt = FaqStand.von(faq);
        uebernimm(faq, request);
        faq = fragen.saveAndFlush(faq);
        FaqStand neu = FaqStand.von(faq);
        if (!alt.equals(neu)) {
            audit.protokolliere(AuditAktion.GEAENDERT, TABELLE_FAQ, id, alt, neu);
            geaendert();
        }
        return faq;
    }

    public ChatFaq frageLoeschen(Long id) {
        ChatFaq faq = frage(id);
        audit.protokolliere(AuditAktion.GELOESCHT, TABELLE_FAQ, id, FaqStand.von(faq), null);
        fragen.delete(faq);
        geaendert();
        return faq;
    }

    private void pruefeFrage(ChatFaqRequest r, Long id) {
        String frage = r.frage().strip();
        if (id == null ? fragen.existsByFrageIgnoreCase(frage) : fragen.existsByFrageIgnoreCaseAndIdNot(frage, id)) {
            throw ungueltig("Frage „" + frage + "“ gibt es schon. Bitte ändern Sie die vorhandene Frage.");
        }
        pruefePlatzhalter("Antwort", r.antwort());
        pruefePlatzhalter("Schritte", r.schritte());
        if (FaqEintrag.zeilen(r.schritte()).size() > MAX_SCHRITTE) {
            throw ungueltig("Schritte: höchstens " + MAX_SCHRITTE + " Schritte (ein Schritt pro Zeile).");
        }
        List<String> links = FaqEintrag.zeilen(r.links());
        if (links.size() > MAX_LINKS) {
            throw ungueltig("Links: höchstens " + MAX_LINKS + " Links (ein Link pro Zeile).");
        }
        for (String zeile : links) {
            try {
                FaqEintrag.link(zeile);
            } catch (IllegalArgumentException e) {
                throw ungueltig("Links: " + e.getMessage());
            }
        }
        for (String teil : r.stichwoerter().strip().split("\\s+")) {
            try {
                Stichwort.von(teil);
            } catch (IllegalArgumentException e) {
                throw ungueltig("Stichwörter: „" + teil + "“ ist ungültig. Erlaubt sind einzelne Wörter, optional mit "
                        + "* am Ende (Wortanfang), = am Anfang (nur genau dieses Wort) und :1 bis :"
                        + Stichwort.MAX_GEWICHT + " am Ende (Gewicht).");
            }
        }
    }

    private static void pruefePlatzhalter(String feld, String text) {
        Set<String> unbekannt = Platzhalter.unbekannte(text);
        if (!unbekannt.isEmpty()) {
            throw ungueltig(feld + ": Den Platzhalter {" + unbekannt.iterator().next() + "} gibt es nicht. Erlaubt sind: "
                    + String.join(", ", Platzhalter.REIHENFOLGE.stream().map(p -> "{" + p + "}").toList()) + ".");
        }
    }

    private static void uebernimm(ChatFaq faq, ChatFaqRequest r) {
        faq.setFrage(r.frage().strip());
        faq.setAntwort(normalisiereZeilen(r.antwort()));
        faq.setSchritte(leerAlsNull(String.join("\n", FaqEintrag.zeilen(r.schritte()))));
        faq.setLinks(leerAlsNull(String.join("\n", FaqEintrag.zeilen(r.links()))));
        faq.setStichwoerter(String.join(" ", r.stichwoerter().strip().split("\\s+")));
        faq.setZielgruppen(r.zielgruppen());
        faq.setReihenfolge(r.reihenfolge());
        faq.setAufStart(r.aufStart());
        faq.setSucheAnbieten(r.sucheAnbieten());
        faq.setAktiv(r.aktiv());
    }

    // ---------- Hinweise ----------

    @Transactional(readOnly = true)
    public List<ChatHinweis> alleHinweise(LocalDate heute) {
        return hinweise.alleFuerPflege(heute);
    }

    @Transactional(readOnly = true)
    public ChatHinweis hinweis(Long id) {
        return hinweise.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diesen Hinweis gibt es nicht (mehr)."));
    }

    public ChatHinweis hinweisAnlegen(ChatHinweisRequest request, LocalDate heute) {
        pruefeHinweis(request, heute);
        var hinweis = new ChatHinweis();
        uebernimm(hinweis, request);
        hinweis = hinweise.save(hinweis);
        audit.protokolliere(AuditAktion.ANGELEGT, TABELLE_HINWEIS, hinweis.getId(), null, HinweisStand.von(hinweis));
        geaendert();
        return hinweis;
    }

    public ChatHinweis hinweisAendern(Long id, ChatHinweisRequest request, LocalDate heute) {
        ChatHinweis hinweis = hinweis(id);
        pruefeHinweis(request, heute);
        HinweisStand alt = HinweisStand.von(hinweis);
        uebernimm(hinweis, request);
        hinweis = hinweise.saveAndFlush(hinweis);
        HinweisStand neu = HinweisStand.von(hinweis);
        if (!alt.equals(neu)) {
            audit.protokolliere(AuditAktion.GEAENDERT, TABELLE_HINWEIS, id, alt, neu);
            geaendert();
        }
        return hinweis;
    }

    public ChatHinweis hinweisLoeschen(Long id) {
        ChatHinweis hinweis = hinweis(id);
        audit.protokolliere(AuditAktion.GELOESCHT, TABELLE_HINWEIS, id, HinweisStand.von(hinweis), null);
        hinweise.delete(hinweis);
        geaendert();
        return hinweis;
    }

    private static void pruefeHinweis(ChatHinweisRequest r, LocalDate heute) {
        if (r.gueltigBis().isBefore(r.gueltigVon())) {
            throw ungueltig("Gültig bis darf nicht vor „Gültig von“ liegen.");
        }
        if (r.gueltigBis().isBefore(heute)) {
            throw ungueltig("Gültig bis liegt in der Vergangenheit – der Hinweis würde nie angezeigt.");
        }
        if (ChronoUnit.DAYS.between(r.gueltigVon(), r.gueltigBis()) + 1 > MAX_HINWEIS_TAGE) {
            throw ungueltig("Gültig bis: Ein Hinweis gilt höchstens ein Jahr. Dauerhafte Informationen gehören in eine "
                    + "häufige Frage.");
        }
    }

    private static void uebernimm(ChatHinweis hinweis, ChatHinweisRequest r) {
        hinweis.setText(r.text().strip().replaceAll("\\s+", " "));
        hinweis.setGueltigVon(r.gueltigVon());
        hinweis.setGueltigBis(r.gueltigBis());
    }

    // ---------- Eigene Begriffe ----------

    @Transactional(readOnly = true)
    public List<ChatSynonym> alleBegriffe() {
        return begriffe.alleSortiert();
    }

    public ChatSynonym begriffAnlegen(ChatSynonymRequest request) {
        String begriff = einWort(request.begriff(), "Begriff");
        if (begriffe.existsByBegriff(begriff)) {
            throw ungueltig("Begriff „" + begriff + "“ gibt es schon. Löschen Sie ihn zuerst, um seine Bedeutung zu ändern.");
        }
        kategorien.findAll().stream().filter(k -> TextNormalisierer.normalisiere(k.getName()).equals(begriff)).findFirst()
                .ifPresent(k -> {
                    throw ungueltig("Begriff „" + begriff + "“ ist schon der Name der Kategorie " + k.getName()
                            + " – den versteht der Assistent ohnehin.");
                });
        standorte.findAll().stream().filter(s -> TextNormalisierer.normalisiere(s.getName()).equals(begriff)).findFirst()
                .ifPresent(s -> {
                    throw ungueltig("Begriff „" + begriff + "“ ist schon der Name des Standorts " + s.getName()
                            + " – den versteht der Assistent ohnehin.");
                });

        ChatSynonym synonym;
        String bedeutung = request.bedeutung().strip();
        Matcher m = BEDEUTUNG.matcher(bedeutung);
        if (WORT_ERSETZEN.equals(bedeutung)) {
            if (request.ersatz() == null || request.ersatz().isBlank()) {
                throw ungueltig("Ersatzwort: Bitte geben Sie das Wort ein, das der Assistent stattdessen verstehen soll.");
            }
            String ersatz = einWort(request.ersatz(), "Ersatzwort");
            if (ersatz.equals(begriff)) {
                throw ungueltig("Ersatzwort muss sich vom Begriff unterscheiden.");
            }
            synonym = ChatSynonym.fuerWort(begriff, ersatz);
        } else if (m.matches() && m.group(1).equals("kategorie")) {
            Kategorie kategorie = kategorien.findById(Long.valueOf(m.group(2)))
                    .orElseThrow(() -> ungueltig("Bedeutung: Diese Kategorie gibt es nicht (mehr)."));
            synonym = ChatSynonym.fuerKategorie(begriff, kategorie);
        } else if (m.matches()) {
            Standort standort = standorte.findById(Long.valueOf(m.group(2)))
                    .orElseThrow(() -> ungueltig("Bedeutung: Diesen Standort gibt es nicht (mehr)."));
            synonym = ChatSynonym.fuerStandort(begriff, standort);
        } else {
            throw ungueltig("Bedeutung: Bitte wählen Sie aus, was der Begriff bedeutet.");
        }
        synonym = begriffe.save(synonym);
        audit.protokolliere(AuditAktion.ANGELEGT, TABELLE_BEGRIFF, synonym.getId(), null, BegriffStand.von(synonym));
        geaendert();
        return synonym;
    }

    public ChatSynonym begriffLoeschen(Long id) {
        ChatSynonym synonym = begriffe.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Diesen Begriff gibt es nicht (mehr)."));
        audit.protokolliere(AuditAktion.GELOESCHT, TABELLE_BEGRIFF, id, BegriffStand.von(synonym), null);
        begriffe.delete(synonym);
        geaendert();
        return synonym;
    }

    /** "Kategorie Arbeitsbühne", "Standort Gütersloh" oder "Wort „preis“" - fuer Liste und Audit-Log. */
    public static String bedeutung(ChatSynonym s) {
        if (s.getKategorie() != null) {
            return "Kategorie " + s.getKategorie().getName();
        }
        if (s.getStandort() != null) {
            return "Standort " + s.getStandort().getName();
        }
        return "Wort „" + s.getErsatz() + "“";
    }

    /** Vereinheitlichtes einzelnes Wort (klein, ae statt ä) oder Fehler mit Feldname. */
    private static String einWort(String eingabe, String feld) {
        String wort = TextNormalisierer.normalisiere(eingabe == null ? "" : eingabe);
        if (!WORT.matcher(wort).matches()) {
            throw ungueltig(feld + ": Bitte genau ein Wort aus Buchstaben oder Ziffern eingeben (mindestens 2 Zeichen, "
                    + "ohne Leerzeichen).");
        }
        return wort;
    }

    // ---------- Hilfen ----------

    private void geaendert() {
        ereignisse.publishEvent(new AssistentGeaendert());
    }

    private static ResponseStatusException ungueltig(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }

    /** Zeilenenden vereinheitlichen, Leerzeichen am Zeilenende entfernen, hoechstens eine Leerzeile. */
    private static String normalisiereZeilen(String text) {
        var zeilen = new ArrayList<String>();
        for (String zeile : text.strip().split("\\R", -1)) {
            String z = zeile.stripTrailing();
            if (!(z.isEmpty() && !zeilen.isEmpty() && zeilen.get(zeilen.size() - 1).isEmpty())) {
                zeilen.add(z);
            }
        }
        return String.join("\n", zeilen);
    }

    private static String leerAlsNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }
}
