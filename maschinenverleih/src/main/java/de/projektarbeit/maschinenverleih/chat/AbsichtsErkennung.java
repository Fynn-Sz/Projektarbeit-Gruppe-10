package de.projektarbeit.maschinenverleih.chat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import de.projektarbeit.maschinenverleih.chat.DatumsErkennung.Richtung;
import de.projektarbeit.maschinenverleih.chat.DatumsErkennung.Zeitangabe;
import de.projektarbeit.maschinenverleih.dto.KategorieResponse;
import de.projektarbeit.maschinenverleih.dto.StandortResponse;
import de.projektarbeit.maschinenverleih.model.Maschine;
import de.projektarbeit.maschinenverleih.repository.MaschineRepository;
import de.projektarbeit.maschinenverleih.service.AuswertungService.Gruppe;
import de.projektarbeit.maschinenverleih.service.AuswertungService.StatusFilter;
import de.projektarbeit.maschinenverleih.service.KategorieService;
import de.projektarbeit.maschinenverleih.service.StandortService;

/**
 * Ordnet Freitext einer Aktion zu - regelbasiert, ohne KI: Jede moegliche Absicht hat Stichwoerter mit Gewichten
 * (siehe {@link Stichwort}); es gewinnt die Absicht mit den meisten Punkten. Bei Gleichstand gewinnt die zuerst
 * gepruefte: Suche, haeufige Fragen (in ihrer Reihenfolge), Datenabfragen (Preis, Maschinendaten,
 * Reservierungen, offene Anfragen, Auswertung), dann Smalltalk. Unter {@value #MINDESTPUNKTE} Punkten gilt die
 * Frage als nicht verstanden.
 * <p>
 * Zusaetzlich liest die Erkennung Angaben aus dem Text, damit der Assistent nicht nachfragen muss:
 * Kategorien, Standorte und Maschinen (aus der Datenbank, auch ueber eigene Begriffe), Zeitraeume und Dauer
 * ({@link DatumsErkennung}), Reservierungsnummern ("#12") und die Gliederung einer Auswertung ("pro Monat").
 * Datenabfragen ohne Bezug (z. B. "Was kostet das?" ohne Maschine oder Dauer) zaehlen nicht - so bleibt
 * "Wie wird der Mietpreis berechnet?" eine haeufige Frage.
 * <p>
 * Rechte prueft die Erkennung nicht (das macht der ChatService) - mit einer Ausnahme: Ob "meine Anfragen" die
 * eigenen Reservierungen (Kunde) oder die Arbeitsliste der offenen Anfragen (Mitarbeiter) meint, haengt davon
 * ab, ob der Benutzer alle Reservierungen sieht.
 */
@Component
public class AbsichtsErkennung {

    static final int MINDESTPUNKTE = 2;
    static final int PUNKTE_KATEGORIE = 3;
    static final int PUNKTE_STANDORT = 2;
    static final int PUNKTE_MASCHINE = 2;
    static final int PUNKTE_NUMMER = 3;
    static final int PUNKTE_ZEIT = 1;
    /** "Wie ..."-Fragen sind meist Anleitungen - ausser "wie viel", "wie lange" usw. */
    static final int PUNKTE_WIE = 1;

    private static final List<Stichwort> SUCHE = Stichwort.liste(
            "such* find* miet* leih* ausleih* verfuegbar* =frei =freie* brauch*:1 benoetig*:1 maschine*:1 "
                    + "geraet*:1 reservier*:1");
    private static final List<Stichwort> PREIS = Stichwort.liste(
            "kost*:3 preis*:3 teuer*:2 guenstig*:2 =wieviel:1 euro:1 tagesmiet*:2 =miete:1");
    private static final List<Stichwort> INFO = Stichwort.liste(
            "baujahr*:3 hersteller*:3 =alt:2 =aelter:1 betriebsstund*:3 =stunden:1 wartung*:2 garantie*:3 =daten:1 "
                    + "datenblatt:3 =infos:2 information*:2 details:2 technisch*:2 inventarnummer*:2 =wo:1 steht:1");
    private static final List<Stichwort> RESERVIERUNG = Stichwort.liste(
            "=meine:2 =mein:1 =meiner:1 =meinen:1 reservierung*:2 anfrage*:2 buchung*:2 gebucht:1 status:2 "
                    + "bestaetigt:2 abgelehnt:1 storniert:1 =wann:1 =stand:1");
    private static final List<Stichwort> OFFEN = Stichwort.liste(
            "offen*:2 anfrage*:2 angefragt:2 unbearbeitet*:3 =wartend:2 =warten:1 =anzahl:1 =viele:1 =neue:1");
    private static final List<Stichwort> AUSWERTUNG = Stichwort.liste(
            "auswert*:3 statistik*:3 umsatz*:3 =umsaetze:3 kennzahl*:3 report*:2 bericht*:2 buchungen:1 "
                    + "reservierungen:1 =anzahl:1 =viele:1 aufgeschluesselt:2 aufschluessel*:2 untergliede*:2 "
                    + "gliederung*:1 gegliedert:1 =pro:1 =je:1 monatlich:1 quartalsweise:1 auslastung:2 =summe:1");
    private static final List<Stichwort> TICKET_BASIS = Stichwort.liste("anliegen*:2 ticket*:2");
    private static final List<Stichwort> TICKET_MELDEN = Stichwort.liste(
            "schaden*:4 =schaeden:4 defekt*:4 kaputt*:4 stoerung*:4 ausfall*:4 ausgefallen:4 reklam*:4 beschwer*:4 "
                    + "unfall*:4 mangel*:3 mangelhaft*:3 werkstattauftrag*:4 anliegen*:2 ticket*:2 "
                    + "=melden:2 =melde:2 =anlegen:1 =erfassen:2");
    private static final List<Stichwort> TICKET_MELDEN_VERB = Stichwort.liste(
            "meld*:2 =anleg*:2 erfass*:2 einreich*:2 erstell*:2");
    private static final List<Stichwort> TICKET_STATUS_ZUSATZ = Stichwort.liste(
            "=meine:2 =mein:2 =meines:2 =meiner:2 =meinen:2 =stand:2 status:2 bearbeitungsstand*:3 "
                    + "offen*:2 =anzahl:2 =viele:2 =alle:1");
    private static final List<Stichwort> THEMEN = Stichwort.liste("faq:3 themen:3 thema:3 haeufig* fragen:1 uebersicht:1");
    private static final List<Stichwort> HILFE = Stichwort.liste("hilfe help menue start optionen kannst helfen:1");
    private static final List<Stichwort> DANK = Stichwort.liste("danke:3 dank dankeschoen:3 merci thx super:1 toll:1");
    private static final List<Stichwort> ABSCHIED = Stichwort.liste("tschuess:3 ciao:3 bye:3 wiedersehen:3");
    private static final List<Stichwort> GRUSS = Stichwort.liste(
            "hallo hi hey moin servus gruess* guten:1 tag:1 morgen:1 abend:1");

    /** Nach "wie" keine Anleitung, sondern eine Menge: "wie viel", "wie lange" ... */
    private static final Set<String> WIE_MENGE = Set.of("viel", "viele", "lange", "hoch", "teuer", "alt", "oft",
            "gross", "weit", "schwer");

    private static final String MONATE = "januar|februar|maerz|april|mai|juni|juli|august|september|oktober"
            + "|november|dezember|jan|feb|mrz|apr|jun|jul|aug|sep|okt|nov|dez";
    /** "#12", "Nr. 12", "Reservierung 12", "Anfrage Nr. 12" - aber nicht "Anfrage 3. März" oder "Anliegen Nr. 12". */
    private static final Pattern NUMMER = Pattern.compile(
            "(?:#\\s?|\\b(?:nr|nummer|reservierungsnummer|reservierung|anfrage|buchung)\\.?\\s?(?:nr\\.?\\s?)?)"
                    + "(\\d{1,9})\\b(?!\\.\\d)(?!\\.?\\s?(?:" + MONATE + ")\\b)");
    private static final Pattern TICKET_NUMMER = Pattern.compile(
            "\\b(?:anliegen|tickets?)\\s+(?:(?:nr|nummer)\\.?\\s?)?\\d{1,9}\\b");
    /** Inventarnummern wie "M-0001" (Buchstaben, optional Bindestrich, Ziffern). */
    private static final Pattern INVENTARNUMMER = Pattern.compile("\\b([a-z]{1,4})\\s?-?\\s?(\\d{2,8})\\b");
    private static final Pattern GRUPPE = Pattern.compile(
            "\\b(?:pro|je|jede[nmrs]?|nach|einzelne[nmrs]?|aufgeteilt|aufgeschluesselt|untergliedert|gegliedert"
                    + "|getrennt)\\s(?:den\\s|die\\s|der\\s|dem\\s)?(monat|quartal|kategorie|standort|maschine|geraet"
                    + "|kunde|kundin)");

    private final FaqKatalog katalog;
    private final SynonymKatalog synonyme;
    private final KategorieService kategorieService;
    private final StandortService standortService;
    private final MaschineRepository maschineRepository;

    public AbsichtsErkennung(FaqKatalog katalog, SynonymKatalog synonyme, KategorieService kategorieService,
            StandortService standortService, MaschineRepository maschineRepository) {
        this.katalog = katalog;
        this.synonyme = synonyme;
        this.kategorieService = kategorieService;
        this.standortService = standortService;
        this.maschineRepository = maschineRepository;
    }

    /** Was moechte der Benutzer? Leerer Text ergibt die Begruessung. */
    public Absicht erkenne(String text, ChatBenutzer benutzer) {
        return erkenne(text, benutzer, LocalDate.now());
    }

    public Absicht erkenne(String text, ChatBenutzer benutzer, LocalDate heute) {
        List<String> woerter = synonyme.ersetzeWoerter(TextNormalisierer.woerter(text));
        if (woerter.isEmpty()) {
            return new Absicht(ChatAktion.START, Map.of());
        }
        String normalisiert = String.join(" ", woerter);
        Erwaehnt erwaehnt = erwaehnt(text, woerter);
        Zeitangabe zukunft = DatumsErkennung.erkenne(text, heute, Richtung.ZUKUNFT);
        String nummer = nummer(text);

        var kandidaten = new ArrayList<Kandidat>();
        kandidaten.add(suche(woerter, erwaehnt, zukunft));
        boolean anleitung = istAnleitung(woerter);
        for (FaqEintrag eintrag : katalog.sichtbarFuer(benutzer)) {
            int punkte = Stichwort.punkte(eintrag.stichwoerter(), woerter);
            if (anleitung && punkte >= MINDESTPUNKTE) {
                punkte += PUNKTE_WIE;
            }
            kandidaten.add(new Kandidat(new Absicht(ChatAktion.FAQ, Map.of(FaqHandler.THEMA, eintrag.id())), punkte));
        }
        kandidaten.add(preis(woerter, erwaehnt, zukunft));
        kandidaten.add(maschinenInfo(woerter, erwaehnt));
        kandidaten.addAll(reservierungen(woerter, benutzer, nummer));
        kandidaten.add(auswertung(text, woerter, normalisiert, heute));
        kandidaten.addAll(tickets(woerter, normalisiert));
        kandidaten.add(new Kandidat(new Absicht(ChatAktion.THEMEN, Map.of()), Stichwort.punkte(THEMEN, woerter)));
        kandidaten.add(start(StartHandler.HILFE, HILFE, woerter));
        kandidaten.add(start(StartHandler.DANK, DANK, woerter));
        kandidaten.add(start(StartHandler.ABSCHIED, ABSCHIED, woerter));
        kandidaten.add(start(StartHandler.GRUSS, GRUSS, woerter));

        Kandidat bester = kandidaten.getFirst();
        for (Kandidat kandidat : kandidaten) {
            if (kandidat.punkte() > bester.punkte()) {
                bester = kandidat;
            }
        }
        return bester.punkte() >= MINDESTPUNKTE
                ? bester.absicht()
                : new Absicht(ChatAktion.START, Map.of(StartHandler.ANLASS, StartHandler.UNKLAR));
    }

    // ---------- Kandidaten ----------

    private static Kandidat suche(List<String> woerter, Erwaehnt erwaehnt, Zeitangabe zeit) {
        int punkte = Stichwort.punkte(SUCHE, woerter);
        var parameter = new HashMap<String, String>();
        List<Long> kategorien = erwaehnt.kategorien().isEmpty() && erwaehnt.maschine() != null
                ? List.of(erwaehnt.maschine().getKategorie().getId())
                : erwaehnt.kategorien();
        if (!kategorien.isEmpty()) {
            punkte += PUNKTE_KATEGORIE;
            if (kategorien.size() == 1) {
                parameter.put(MaschinenSucheHandler.KATEGORIE, kategorien.getFirst().toString());
            }
        }
        if (!erwaehnt.standorte().isEmpty()) {
            punkte += PUNKTE_STANDORT;
            if (erwaehnt.standorte().size() == 1) {
                parameter.put(MaschinenSucheHandler.STANDORT, erwaehnt.standorte().getFirst().toString());
            }
        }
        if (punkte > 0 && zeit.vollstaendig()) {
            punkte += PUNKTE_ZEIT;
            parameter.put(MaschinenSucheHandler.VON, zeit.von().toString());
            parameter.put(MaschinenSucheHandler.BIS, zeit.bis().toString());
        }
        return new Kandidat(new Absicht(ChatAktion.MASCHINE_SUCHEN, parameter), punkte);
    }

    /** Nur mit Bezug: Maschine, Kategorie oder Dauer. */
    private static Kandidat preis(List<String> woerter, Erwaehnt erwaehnt, Zeitangabe zeit) {
        var parameter = new HashMap<String, String>();
        int punkte = 0;
        int bezug = 0;
        if (erwaehnt.maschine() != null) {
            parameter.put(PreisHandler.MASCHINE, erwaehnt.maschine().getId().toString());
            bezug += PUNKTE_MASCHINE;
        } else if (erwaehnt.kategorien().size() == 1) {
            parameter.put(PreisHandler.KATEGORIE, erwaehnt.kategorien().getFirst().toString());
            bezug += PUNKTE_MASCHINE;
        }
        Integer tage = zeit.tage();
        if (tage != null) {
            parameter.put(PreisHandler.TAGE, tage.toString());
            if (zeit.vollstaendig()) {
                parameter.put(PreisHandler.VON, zeit.von().toString());
                parameter.put(PreisHandler.BIS, zeit.bis().toString());
            }
            bezug += PUNKTE_ZEIT;
        }
        if (bezug > 0) {
            punkte = Stichwort.punkte(PREIS, woerter);
            punkte = punkte == 0 ? 0 : punkte + bezug;
        }
        return new Kandidat(new Absicht(ChatAktion.PREIS, parameter), punkte);
    }

    /** Nur mit Bezug: Maschine oder Kategorie. */
    private static Kandidat maschinenInfo(List<String> woerter, Erwaehnt erwaehnt) {
        var parameter = new HashMap<String, String>();
        int bezug = 0;
        if (erwaehnt.maschine() != null) {
            parameter.put(MaschinenInfoHandler.MASCHINE, erwaehnt.maschine().getId().toString());
            bezug = PUNKTE_MASCHINE;
        } else if (erwaehnt.kategorien().size() == 1) {
            parameter.put(MaschinenInfoHandler.KATEGORIE, erwaehnt.kategorien().getFirst().toString());
            bezug = 1;
        }
        int punkte = bezug == 0 ? 0 : Stichwort.punkte(INFO, woerter);
        return new Kandidat(new Absicht(ChatAktion.MASCHINEN_INFO, parameter), punkte == 0 ? 0 : punkte + bezug);
    }

    /**
     * Kunde: eigene Reservierungen ("Ist meine Anfrage bestätigt?"). Mitarbeiter: eine bestimmte Reservierung
     * ("Status von #12") oder die offenen Anfragen.
     */
    private static List<Kandidat> reservierungen(List<String> woerter, ChatBenutzer benutzer, String nummer) {
        var parameter = new HashMap<String, String>();
        if (nummer != null) {
            parameter.put(ReservierungenHandler.NUMMER, nummer);
        }
        int bonus = nummer == null ? 0 : PUNKTE_NUMMER;
        int reservierung = Stichwort.punkte(RESERVIERUNG, woerter);
        int offen = Stichwort.punkte(OFFEN, woerter);
        if (!benutzer.siehtAlleReservierungen()) {
            int punkte = Math.max(reservierung, offen);
            return List.of(new Kandidat(new Absicht(ChatAktion.RESERVIERUNGEN, parameter),
                    punkte == 0 && bonus == 0 ? 0 : punkte + bonus));
        }
        return List.of(
                new Kandidat(new Absicht(ChatAktion.RESERVIERUNGEN, parameter), bonus == 0 ? 0 : reservierung + bonus),
                new Kandidat(new Absicht(ChatAktion.OFFENE_ANFRAGEN, Map.of()), offen));
    }

    private static Kandidat auswertung(String text, List<String> woerter, String normalisiert, LocalDate heute) {
        int punkte = Stichwort.punkte(AUSWERTUNG, woerter);
        var parameter = new HashMap<String, String>();
        Zeitangabe zeit = DatumsErkennung.erkenne(text, heute, Richtung.VERGANGENHEIT);
        if (punkte > 0 && zeit.vollstaendig()) {
            punkte += PUNKTE_ZEIT;
            parameter.put(AuswertungHandler.VON, zeit.von().toString());
            parameter.put(AuswertungHandler.BIS, zeit.bis().toString());
        }
        String gruppe = gruppe(woerter, normalisiert);
        if (gruppe != null) {
            parameter.put(AuswertungHandler.GRUPPE, gruppe);
        }
        String status = status(woerter);
        if (status != null) {
            parameter.put(AuswertungHandler.STATUS, status);
        }
        return new Kandidat(new Absicht(ChatAktion.AUSWERTUNG, parameter), punkte);
    }

    /**
     * Anliegen melden ("Der Minibagger funktioniert nicht", "Schaden melden") vs. Status eigener Anliegen bzw.
     * offener Tickets ("Stand meines Anliegens", "meine Anliegen", "offene Tickets").
     * "Anfrage", "#12" und "Nr. 12" bleiben Reservierungen: TICKETS zaehlt nur mit "Anliegen" oder "Ticket".
     */
    private static List<Kandidat> tickets(List<String> woerter, String normalisiert) {
        int melden = Stichwort.punkte(TICKET_MELDEN, woerter);
        if (istStoerungsPhrase(normalisiert)) {
            melden += 4;
        }
        int basis = Stichwort.punkte(TICKET_BASIS, woerter);
        int statusPunkte = 0;
        if (basis > 0 && Stichwort.punkte(TICKET_MELDEN_VERB, woerter) == 0) {
            int zusatz = Stichwort.punkte(TICKET_STATUS_ZUSATZ, woerter);
            if (zusatz > 0) {
                statusPunkte = basis + zusatz;
            }
        }
        return List.of(
                new Kandidat(new Absicht(ChatAktion.TICKETS, Map.of()), statusPunkte),
                new Kandidat(new Absicht(ChatAktion.TICKET_MELDEN, Map.of()), melden));
    }

    private static boolean istStoerungsPhrase(String normalisiert) {
        return normalisiert.contains("funktioniert nicht")
                || normalisiert.contains("geht nicht")
                || normalisiert.contains("springt nicht")
                || normalisiert.contains("startet nicht")
                || normalisiert.contains("laeuft nicht");
    }

    private static Kandidat start(String anlass, List<Stichwort> stichwoerter, List<String> woerter) {
        return new Kandidat(new Absicht(ChatAktion.START, Map.of(StartHandler.ANLASS, anlass)),
                Stichwort.punkte(stichwoerter, woerter));
    }

    // ---------- Angaben aus dem Text ----------

    /** Kategorien, Standorte und hoechstens eine eindeutig genannte Maschine. */
    record Erwaehnt(List<Long> kategorien, List<Long> standorte, Maschine maschine) {
    }

    private Erwaehnt erwaehnt(String text, List<String> woerter) {
        List<SynonymKatalog.Synonym> eigene = synonyme.alle();
        List<Long> kategorien = passende(kategorieService.alle(), KategorieResponse::id,
                kategorie -> List.of(kategorie.name()),
                kategorie -> begriffe(eigene, s -> kategorie.id().equals(s.kategorieId())),
                woerter);
        List<Long> standorte = passende(standortService.alle(), StandortResponse::id,
                standort -> standort.ort() == null ? List.of(standort.name()) : List.of(standort.name(), standort.ort()),
                standort -> begriffe(eigene, s -> standort.id().equals(s.standortId())),
                woerter);
        return new Erwaehnt(kategorien, standorte, maschine(text, woerter));
    }

    private static List<String> begriffe(List<SynonymKatalog.Synonym> eigene,
            java.util.function.Predicate<SynonymKatalog.Synonym> gehoertDazu) {
        return eigene.stream().filter(gehoertDazu).map(SynonymKatalog.Synonym::begriff).toList();
    }

    /**
     * Eine Maschine, wenn sie eindeutig genannt ist: ueber die Inventarnummer ("M-0001") oder ueber
     * kennzeichnende Woerter ihrer Bezeichnung bzw. ihres Herstellers ("Minibagger", "Rüttelplatte", "Genie").
     * Hier zaehlen nur ganze Woerter (mit Tippfehlern) - "Bagger" allein meint die Kategorie, nicht den
     * "Minibagger".
     */
    private Maschine maschine(String text, List<String> woerter) {
        List<Maschine> alle = maschineRepository.alleMitKategorieUndStandort();
        Matcher m = INVENTARNUMMER.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String gesucht = m.group(1) + m.group(2);
            for (Maschine maschine : alle) {
                if (TextNormalisierer.normalisiere(maschine.getInventarnummer()).replace(" ", "").equals(gesucht)) {
                    return maschine;
                }
            }
        }
        Map<Maschine, Integer> treffer = new LinkedHashMap<>();
        for (Maschine maschine : alle) {
            String kategorie = TextNormalisierer.normalisiere(maschine.getKategorie().getName());
            var namensWoerter = new ArrayList<>(TextNormalisierer.woerter(maschine.getBezeichnung()));
            if (maschine.getHersteller() != null) {
                namensWoerter.addAll(TextNormalisierer.woerter(maschine.getHersteller()));
            }
            int anzahl = (int) namensWoerter.stream().distinct()
                    .filter(w -> w.length() >= 4 && w.chars().anyMatch(Character::isLetter))
                    .filter(w -> !Aehnlichkeit.gleich(w, kategorie))
                    .filter(w -> woerter.stream().anyMatch(wort -> Aehnlichkeit.gleich(wort, w)))
                    .count();
            if (anzahl > 0) {
                treffer.put(maschine, anzahl);
            }
        }
        int beste = treffer.values().stream().max(Integer::compare).orElse(0);
        List<Maschine> besteMaschinen = treffer.entrySet().stream().filter(e -> e.getValue() == beste)
                .map(Map.Entry::getKey).toList();
        return besteMaschinen.size() == 1 ? besteMaschinen.getFirst() : null;
    }

    static String nummer(String text) {
        if (text == null) {
            return null;
        }
        String ohneTicketNummern = TICKET_NUMMER.matcher(DatumsErkennung.vorbereiten(text)).replaceAll(" ");
        Matcher m = NUMMER.matcher(ohneTicketNummern);
        return m.find() ? m.group(1) : null;
    }

    /** Gliederung einer Auswertung ("pro Monat", "monatlich", "nach Kategorien", "insgesamt"). */
    static String gruppe(List<String> woerter, String normalisiert) {
        Matcher m = GRUPPE.matcher(normalisiert);
        if (m.find()) {
            return switch (m.group(1)) {
                case "monat" -> Gruppe.MONAT.name();
                case "quartal" -> Gruppe.QUARTAL.name();
                case "kategorie" -> Gruppe.KATEGORIE.name();
                case "standort" -> Gruppe.STANDORT.name();
                case "maschine", "geraet" -> Gruppe.MASCHINE.name();
                default -> Gruppe.KUNDE.name();
            };
        }
        if (woerter.stream().anyMatch(w -> w.startsWith("monatlich"))) {
            return Gruppe.MONAT.name();
        }
        if (woerter.stream().anyMatch(w -> w.startsWith("quartalsweise") || w.startsWith("vierteljaehrlich"))) {
            return Gruppe.QUARTAL.name();
        }
        if (woerter.stream().anyMatch(w -> w.equals("insgesamt") || w.equals("gesamt") || w.startsWith("gesamtsumme"))
                || normalisiert.contains("wie viele") || woerter.contains("anzahl")) {
            return Gruppe.GESAMT.name();
        }
        return null;
    }

    /** Status fuer eine Auswertung, wenn genannt; sonst zaehlen die bestaetigten Reservierungen. */
    static String status(List<String> woerter) {
        if (woerter.stream().anyMatch(w -> w.startsWith("storn"))) {
            return StatusFilter.STORNIERT.name();
        }
        if (woerter.stream().anyMatch(w -> w.startsWith("abgelehnt") || w.startsWith("ablehnung"))) {
            return StatusFilter.ABGELEHNT.name();
        }
        if (woerter.stream().anyMatch(w -> w.startsWith("angefragt") || w.startsWith("anfrage") || w.startsWith("offen"))) {
            return StatusFilter.ANGEFRAGT.name();
        }
        return null;
    }

    /** "Wie storniere ich ...?" - aber nicht "Wie viele ...?" */
    private static boolean istAnleitung(List<String> woerter) {
        for (int i = 0; i < woerter.size(); i++) {
            if (woerter.get(i).equals("wie")) {
                return i + 1 >= woerter.size() || !WIE_MENGE.contains(woerter.get(i + 1));
            }
        }
        return false;
    }

    /**
     * IDs aller Eintraege, deren Name (oder Ort) oder eigener Begriff im Text vorkommt. Bei Namen zaehlen nur
     * Woerter ab 4 Buchstaben ("und", "am" usw. nicht); eigene Begriffe sind bewusst gepflegt und zaehlen auch
     * kurz ("GT") - kurze aber nur genau so geschrieben.
     */
    private static <T> List<Long> passende(List<T> eintraege, Function<T, Long> id, Function<T, List<String>> namen,
            Function<T, List<String>> begriffe, List<String> woerter) {
        var treffer = new ArrayList<Long>();
        for (T eintrag : eintraege) {
            boolean passt = namen.apply(eintrag).stream()
                    .flatMap(name -> TextNormalisierer.woerter(name).stream())
                    .filter(namensWort -> namensWort.length() >= 4)
                    .anyMatch(namensWort -> woerter.stream().anyMatch(wort -> nennt(wort, namensWort)))
                    || begriffe.apply(eintrag).stream().anyMatch(begriff -> woerter.stream()
                            .anyMatch(wort -> wort.equals(begriff) || (begriff.length() >= 4 && nennt(wort, begriff))));
            if (passt && !treffer.contains(id.apply(eintrag))) {
                treffer.add(id.apply(eintrag));
            }
        }
        return treffer;
    }

    /**
     * Nennt das Wort aus dem Freitext den Namen? Auch mit Tippfehler, in der Mehrzahl ("Radladern") und in
     * zusammengesetzten Woertern ("Minibagger", "Bühne" fuer "Arbeitsbühne").
     */
    static boolean nennt(String wort, String namensWort) {
        return Aehnlichkeit.gleich(wort, namensWort)
                || wort.startsWith(namensWort)
                || (namensWort.length() >= Stichwort.MIN_LAENGE_IM_WORT && wort.endsWith(namensWort))
                || (wort.length() >= Stichwort.MIN_LAENGE_IM_WORT && namensWort.endsWith(wort));
    }

    /** Erkannte Absicht: welche Aktion mit welchen Angaben. */
    public record Absicht(ChatAktion aktion, Map<String, String> parameter) {

        public Absicht {
            parameter = Map.copyOf(parameter);
        }
    }

    private record Kandidat(Absicht absicht, int punkte) {
    }
}
