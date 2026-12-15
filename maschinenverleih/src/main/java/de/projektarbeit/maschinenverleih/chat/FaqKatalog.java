package de.projektarbeit.maschinenverleih.chat;

import static de.projektarbeit.maschinenverleih.model.Berechtigung.ABRECHNUNG_EXPORTIEREN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.BENUTZER_VERWALTEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.EIGENE_KUNDENDATEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_ALLE_BEARBEITEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_EIGENE;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.RESERVIERUNGEN_FREIGEBEN;
import static de.projektarbeit.maschinenverleih.model.Berechtigung.STAMMDATEN_BEARBEITEN;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

/**
 * Die haeufigen Fragen (FAQ) des Hilfe-Assistenten - in Stufe 1 fest im Code, in Stufe 4 in der Datenbank und
 * von Administrator und Sachbearbeitung pflegbar.
 * <p>
 * Die Reihenfolge zaehlt: Beim Oeffnen des Chats erscheinen die ersten drei sichtbaren Eintraege mit
 * {@code aufStart()}, und bei gleich guten Treffern im Freitext gewinnt der fruehere Eintrag.
 * Die Texte nennen die Beschriftungen genau so, wie sie auf den Seiten stehen.
 */
@Component
public class FaqKatalog {

    private static final List<FaqEintrag> EINTRAEGE = List.of(
            // ---------- Mitarbeiter ----------
            FaqEintrag.neu("anfragen-bearbeiten", "Wie bearbeite ich offene Anfragen?")
                    .nurMit(RESERVIERUNGEN_FREIGEBEN).aufStart()
                    .antwort("Kunden reservieren nicht sofort verbindlich, sondern stellen eine Anfrage. Die Maschine "
                            + "ist im Zeitraum dann schon für sie vorgemerkt.")
                    .schritte("Öffnen Sie die Reservierungen mit dem Status „Angefragt“.",
                            "Wählen Sie eine Anfrage aus.",
                            "Klicken Sie auf „Bestätigen“ – oder schreiben Sie eine Begründung für den Kunden und "
                                    + "klicken Sie auf „Anfrage ablehnen“.")
                    .link("Offene Anfragen anzeigen", "/reservierungen?status=ANGEFRAGT")
                    .stichwoerter("anfrage*:1 angefragt:2 offen*:1 freigeb*:2 freigabe*:2 bestaetig*:2 ablehn*:2 "
                            + "lehn*:1 bearbeit*:1 entscheid*:1")
                    .fertig(),
            FaqEintrag.neu("fuer-kunden-reservieren", "Wie reserviere ich für einen Kunden?")
                    .nurMit(RESERVIERUNGEN_ALLE_BEARBEITEN).aufStart().sucheAnbieten()
                    .antwort("Suchen Sie unter „Suchen & Reservieren“ eine freie Maschine, klicken Sie auf „Diese "
                                    + "Maschine reservieren“ und wählen Sie im Formular den Kunden aus.",
                            "Mit „Verbindlich reservieren“ ist die Reservierung sofort bestätigt – anders als "
                                    + "Anfragen, die Kunden selbst stellen.")
                    .link("Suchen & Reservieren", "/suche")
                    .stichwoerter("reservier*:2 buch*:1 kunde*:1 telefon*:1 anruf*:1 verbindlich*:1")
                    .fertig(),
            FaqEintrag.neu("abrechnung", "Wo finde ich die Abrechnung und den Excel-Export?")
                    .nurMit(ABRECHNUNG_EXPORTIEREN).aufStart()
                    .antwort("Unter „Abrechnung“ wählen Sie einen Zeitraum von höchstens 366 Tagen und sehen die "
                                    + "Umsätze nach Leistungszeitraum: Eine Reservierung über das Monatsende zählt in "
                                    + "jedem Monat nur mit ihren Tagen darin. Die Beträge sind netto, stornierte "
                                    + "Reservierungen werden nicht berechnet.",
                            "Mit „Als Excel herunterladen“ speichern Sie das Ergebnis als Datei.")
                    .link("Abrechnung öffnen", "/abrechnung")
                    .stichwoerter("abrechnung*:3 abrechnen:3 export*:2 excel:2 umsatz*:2 umsaetze:2 auswert*:2 "
                            + "statistik*:2 rechnung*:1 monat*:1 jahr*:1 netto:1")
                    .fertig(),
            FaqEintrag.neu("benutzer", "Wie lege ich ein Benutzerkonto an?")
                    .nurMit(BENUTZER_VERWALTEN).aufStart()
                    .antwort("Unter „Benutzer“ legen Sie ein Konto mit Startpasswort an und wählen die Rolle – bei "
                                    + "der Rolle Kunde auch den zugehörigen Kunden.",
                            "Nicht mehr benötigte Konten deaktivieren Sie, statt sie zu löschen. So bleibt "
                                    + "nachvollziehbar, wer was geändert hat.")
                    .link("Benutzer anlegen", "/benutzer/neu")
                    .link("Alle Benutzer", "/benutzer")
                    .stichwoerter("benutzer*:2 konto:1 konten:1 zugang*:2 zugaenge:2 rolle*:2 berechtigung*:2 "
                            + "rechte:1 mitarbeiter*:1 deaktivier*:2 sperr*:1 freischalt*:1")
                    .fertig(),
            FaqEintrag.neu("maschinen-pflegen", "Wie lege ich Maschinen an oder importiere sie?")
                    .nurMit(STAMMDATEN_BEARBEITEN).aufStart()
                    .antwort("Unter „Maschinen“ legen Sie mit „Maschine anlegen“ einzelne Maschinen an. Viele "
                                    + "Maschinen auf einmal übernehmen Sie mit „Excel importieren“ – am besten mit der "
                                    + "Excel-Vorlage.",
                            "Bearbeiten und löschen können Sie Maschinen über die Symbole in der Liste. Jede "
                                    + "Änderung steht in der Historie der Maschine.")
                    .link("Maschine anlegen", "/maschinen/neu")
                    .link("Excel importieren", "/maschinen/import")
                    .link("Excel-Vorlage herunterladen", "/vorlagen/Maschinen_Import_Vorlage.xlsx")
                    .stichwoerter("maschine*:1 anleg*:1 leg*:1 neu*:1 import*:2 vorlage*:2 excel:1 inventar*:1 "
                            + "bestand:1 hinzufueg*:2 erfass*:2 pfleg*:1")
                    .fertig(),
            FaqEintrag.neu("kunden-pflegen", "Wie lege ich Kunden an oder importiere sie?")
                    .nurMit(STAMMDATEN_BEARBEITEN)
                    .antwort("Unter „Kunden“ legen Sie mit „Kunde anlegen“ einzelne Kunden an. Kunden aus dem alten "
                                    + "System übernehmen Sie mit „Altdaten importieren“.",
                            "Anmelden kann sich ein Kunde erst, wenn ein Administrator ein Benutzerkonto mit der "
                                    + "Rolle Kunde für ihn angelegt hat.")
                    .link("Kunde anlegen", "/kunden/neu")
                    .link("Altdaten importieren", "/kunden/import")
                    .stichwoerter("kunde*:2 kundin*:2 anleg*:1 leg*:1 neu*:1 import*:1 altdaten:2 erfass*:1")
                    .fertig(),

            // ---------- Kunden ----------
            FaqEintrag.neu("reservierung-ablauf", "Wie läuft eine Reservierung ab?")
                    .nurMit(RESERVIERUNGEN_EIGENE).aufStart().sucheAnbieten()
                    .schritte("Suchen Sie unter „Suchen & Reservieren“ eine freie Maschine für Ihren Zeitraum.",
                            "Klicken Sie auf „Diese Maschine reservieren“ und dann auf „Reservierung anfragen“. "
                                    + "Die Maschine ist im Zeitraum damit für Sie vorgemerkt.",
                            "Ihre Anfrage hat zunächst den Status „Angefragt“. Unsere Sachbearbeitung bestätigt "
                                    + "sie oder lehnt sie mit Begründung ab.",
                            "Erst nach der Bestätigung ist die Reservierung verbindlich.")
                    .antwort("So reservieren Sie eine Maschine:")
                    .link("Meine Reservierungen", "/reservierungen")
                    .stichwoerter("ablauf*:2 laeuft:1 funktionier*:2 reservier*:2 buch*:1 anfrag*:1 angefragt:1 "
                            + "bestaetig*:1 verbindlich*:2 status:1")
                    .fertig(),
            FaqEintrag.neu("stornieren", "Wie storniere ich eine Reservierung?")
                    .nurMit(RESERVIERUNGEN_EIGENE).aufStart()
                    .antwort("Öffnen Sie die Reservierung unter „Meine Reservierungen“. Eine offene Anfrage nehmen "
                                    + "Sie mit „Anfrage zurückziehen“ zurück, eine bestätigte Reservierung beenden Sie "
                                    + "mit „Stornieren“. Stornierte Reservierungen werden nicht berechnet.",
                            "Abgelehnte und bereits stornierte Reservierungen lassen sich nicht mehr ändern.")
                    .link("Meine Reservierungen", "/reservierungen")
                    .stichwoerter("storn*:3 zurueckzieh*:3 zurueckgezogen:3 zurueck*:1 absagen:2 absag*:1 "
                            + "abbestell*:2 abbrech*:2 kuendig*:2 loesch*:1 rueckgaengig:2 widerruf*:2")
                    .fertig(),
            FaqEintrag.neu("preise", "Wie wird der Mietpreis berechnet?")
                    .nurMit(RESERVIERUNGEN_EIGENE, RESERVIERUNGEN_ALLE_BEARBEITEN).aufStart().sucheAnbieten()
                    .antwort("Mietpreis = Tagesmietpreis × Miettage. Der erste und der letzte Tag zählen mit: Von "
                                    + "Montag bis Mittwoch sind es also 3 Miettage.",
                            "Alle Preise verstehen sich zuzüglich Mehrwertsteuer. Abgerechnet wird nach "
                                    + "tatsächlicher Mietdauer.")
                    .stichwoerter("preis*:2 mietpreis*:3 kost*:2 teuer*:2 guenstig*:2 gebuehr*:2 tarif*:2 mwst:2 "
                            + "mehrwertsteuer:2 netto:1 brutto:1 miettag*:2 berechn*:1 bezahl*:1 zahl*:1 euro:1")
                    .fertig(),
            FaqEintrag.neu("abgelehnt", "Meine Anfrage wurde abgelehnt – was nun?")
                    .nurMit(RESERVIERUNGEN_EIGENE).sucheAnbieten()
                    .antwort("Die Begründung unserer Sachbearbeitung steht in der Reservierung unter „Meine "
                                    + "Reservierungen“.",
                            "Sie können jederzeit eine neue Anfrage stellen, zum Beispiel für einen anderen Zeitraum "
                                    + "oder eine andere Maschine. Fragen zur Entscheidung beantwortet Ihnen unsere "
                                    + "Sachbearbeitung.")
                    .link("Meine Reservierungen", "/reservierungen")
                    .link("Kontakt (Impressum)", "/impressum")
                    .stichwoerter("abgelehnt:3 ablehn*:2 abgewiesen:2 absage:2 warum:1 begruendung*:2 grund:1")
                    .fertig(),
            FaqEintrag.neu("kontaktdaten", "Wie ändere ich meine Anschrift oder Kontaktdaten?")
                    .nurMit(EIGENE_KUNDENDATEN)
                    .antwort("Ihre gespeicherten Daten sehen Sie unter „Meine Daten“. Änderungen an Anschrift oder "
                            + "Kontaktdaten nimmt unsere Sachbearbeitung vor – bitte sprechen Sie uns an.")
                    .link("Meine Daten", "/meine-daten")
                    .link("Kontakt (Impressum)", "/impressum")
                    .stichwoerter("anschrift*:2 adresse*:2 kontaktdaten:3 telefonnummer*:2 handynummer*:2 umzug:2 "
                            + "umgezogen:2 daten:1 aender*:1 firma*:1 name*:1 mail*:1")
                    .fertig(),

            // ---------- Alle ----------
            FaqEintrag.neu("passwort", "Wie ändere ich mein Passwort?")
                    .antwort("Klicken Sie oben auf „Passwort ändern“ (Schlüssel-Symbol). Das neue Passwort muss "
                                    + "mindestens 12 Zeichen lang sein – ein langer Satz ist leichter zu merken und "
                                    + "sicherer als ein kurzes, kompliziertes Wort.",
                            "Passwort vergessen? Dann kann ein Administrator Ihnen ein neues Passwort setzen.")
                    .link("Passwort ändern", "/konto/passwort")
                    .stichwoerter("passwort*:3 passwoerter:3 kennwort*:3 pw:2 anmeld*:1 login:1 einlogg*:1 "
                            + "vergessen:1 zugangsdaten:2")
                    .fertig(),
            FaqEintrag.neu("datenschutz", "Was passiert mit meinen Daten im Chat?")
                    .antwort("Der Hilfe-Assistent arbeitet nach festen Regeln – ohne künstliche Intelligenz und "
                                    + "ohne fremde Dienste. Ihre Nachrichten werden nur für die Antwort auf unserem "
                                    + "Server verarbeitet und nicht gespeichert. Beim Seitenwechsel ist der Verlauf "
                                    + "gelöscht.",
                            "Alles Weitere steht in der Datenschutzerklärung.")
                    .link("Datenschutzerklärung", "/datenschutz")
                    .stichwoerter("datenschutz*:3 dsgvo:3 daten:1 gespeichert:2 speicher*:1 cookie*:2 "
                            + "privatsphaere:2 ki:1 kuenstlich*:1 chatverlauf:2 verlauf:1")
                    .fertig(),
            FaqEintrag.neu("kontakt", "Wie erreiche ich den Maschinenverleih?")
                    .antwort("Unsere Kontaktdaten stehen im Impressum. Bei Fragen zu einer bestimmten Reservierung "
                            + "nennen Sie bitte ihre Nummer (z. B. #12).")
                    .link("Impressum mit Kontaktdaten", "/impressum")
                    .stichwoerter("kontakt*:2 impressum:3 erreich*:2 anruf*:2 telefon*:2 ansprechpartner*:2 "
                            + "mensch*:2 sachbearbeit*:2 support:2 email:1 mail*:1")
                    .fertig());

    public List<FaqEintrag> alle() {
        return EINTRAEGE;
    }

    public Optional<FaqEintrag> finde(String id) {
        return EINTRAEGE.stream().filter(eintrag -> eintrag.id().equals(id)).findFirst();
    }

    public List<FaqEintrag> sichtbarFuer(ChatBenutzer benutzer) {
        return EINTRAEGE.stream().filter(eintrag -> eintrag.sichtbarFuer(benutzer)).toList();
    }
}
