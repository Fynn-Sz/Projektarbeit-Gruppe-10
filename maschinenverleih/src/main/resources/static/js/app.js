// Kleine Helfer fuer die Oberflaeche. Alle Seiten funktionieren auch ohne JavaScript.
document.addEventListener("DOMContentLoaded", () => {

    // Mobiles Menue auf- und zuklappen; Esc schliesst es wieder (Fokus zurueck auf den Schalter)
    const schalter = document.querySelector(".nav-schalter");
    const navigation = document.getElementById("hauptnavigation");
    if (schalter && navigation) {
        const menueSchliessen = (fokusZurueck) => {
            navigation.classList.remove("offen");
            schalter.setAttribute("aria-expanded", "false");
            if (fokusZurueck) {
                schalter.focus();
            }
        };
        schalter.addEventListener("click", () => {
            const offen = navigation.classList.toggle("offen");
            schalter.setAttribute("aria-expanded", String(offen));
        });
        document.addEventListener("keydown", (ereignis) => {
            if (ereignis.key === "Escape" && navigation.classList.contains("offen")) {
                menueSchliessen(true);
            }
        });
        // Verlaesst der Tastaturfokus das offene Menue, klappt es zu
        navigation.addEventListener("focusout", (ereignis) => {
            const ziel = ereignis.relatedTarget;
            if (navigation.classList.contains("offen") && ziel && !navigation.contains(ziel) && ziel !== schalter) {
                menueSchliessen(false);
            }
        });
    }

    // Hell-/Dunkelmodus. Ohne gespeicherte Wahl folgt die Seite der Systemeinstellung (reines CSS).
    // Die gespeicherte Wahl setzt schon das kleine Skript im <head>, damit nichts aufblitzt.
    const themeSchalter = document.getElementById("theme-schalter");
    if (themeSchalter) {
        const wurzel = document.documentElement;
        const systemHell = window.matchMedia("(prefers-color-scheme: light)");
        const istHell = () => (wurzel.dataset.theme ? wurzel.dataset.theme === "hell" : systemHell.matches);
        const aktualisieren = () => {
            themeSchalter.setAttribute("aria-pressed", String(istHell()));
            if (wurzel.dataset.theme) {
                // Browserleiste (mobil) an die manuelle Wahl anpassen
                const farbe = getComputedStyle(wurzel).getPropertyValue("--bg").trim();
                document.querySelectorAll('meta[name="theme-color"]').forEach((meta) => meta.setAttribute("content", farbe));
            }
        };
        themeSchalter.hidden = false;
        aktualisieren();
        themeSchalter.addEventListener("click", () => {
            const neu = istHell() ? "dunkel" : "hell";
            wurzel.dataset.theme = neu;
            try {
                localStorage.setItem("theme", neu);
            } catch (fehler) {
                // z. B. Speicher gesperrt: gilt dann nur fuer diese Seite
            }
            aktualisieren();
        });
        systemHell.addEventListener("change", aktualisieren);
    }

    // Nach dem Absenden mit Fehlern: Fehlerliste fokussieren, damit Screenreader sie sofort vorlesen.
    // data-fokus: z. B. die Ergebnis-Ueberschrift nach einem Import.
    const fokusZiel = document.querySelector("[data-fehlerliste], [data-fokus]");
    if (fokusZiel) {
        fokusZiel.focus();
    }

    // Sicherheitsabfrage: <form data-rueckfrage="Text" data-rueckfrage-titel="..." data-rueckfrage-knopf="...">
    const dialog = document.getElementById("rueckfrage");
    document.querySelectorAll("form[data-rueckfrage]").forEach((formular) => {
        formular.addEventListener("submit", (ereignis) => {
            if (formular.dataset.bestaetigt === "ja") {
                return;
            }
            ereignis.preventDefault();
            const ausloeser = ereignis.submitter || formular.querySelector("[type='submit']");
            if (!dialog || typeof dialog.showModal !== "function") {
                if (window.confirm(formular.dataset.rueckfrage)) {
                    formular.dataset.bestaetigt = "ja";
                    formular.submit();
                }
                return;
            }
            dialog.querySelector("#rueckfrage-titel").textContent = formular.dataset.rueckfrageTitel || "Sind Sie sicher?";
            dialog.querySelector("#rueckfrage-text").textContent = formular.dataset.rueckfrage;
            dialog.querySelector("#rueckfrage-ok").textContent = formular.dataset.rueckfrageKnopf || "Ja, fortfahren";
            dialog.returnValue = "";
            dialog.showModal();
            dialog.addEventListener("close", () => {
                if (dialog.returnValue === "ok") {
                    formular.dataset.bestaetigt = "ja";
                    formular.submit();
                } else if (ausloeser) {
                    // Abgebrochen (auch mit Esc): Fokus zurueck auf den ausloesenden Knopf
                    ausloeser.focus();
                }
            }, { once: true });
        });
    });

    // Zeitraum: "bis" darf nicht vor "von" liegen - Mindestdatum mitziehen
    document.querySelectorAll("[data-zeitraum]").forEach((bereich) => {
        const von = bereich.querySelector("input[name='von']");
        const bis = bereich.querySelector("input[name='bis']");
        if (!von || !bis) {
            return;
        }
        const angleichen = () => {
            if (von.value) {
                bis.min = von.value;
                if (bis.value && bis.value < von.value) {
                    bis.value = von.value;
                }
            }
        };
        von.addEventListener("change", angleichen);
        angleichen();
    });

    // Datei-Upload: gewaehlten Dateinamen anzeigen, Drag & Drop hervorheben
    document.querySelectorAll(".ablage").forEach((ablage) => {
        const eingabe = ablage.querySelector("input[type='file']");
        const anzeige = ablage.querySelector(".ablage-datei");
        if (!eingabe) {
            return;
        }
        eingabe.addEventListener("change", () => {
            if (anzeige) {
                anzeige.textContent = eingabe.files.length ? eingabe.files[0].name : "";
            }
        });
        ["dragenter", "dragover"].forEach((art) => ablage.addEventListener(art, () => ablage.classList.add("ziehen")));
        ["dragleave", "drop"].forEach((art) => ablage.addEventListener(art, () => ablage.classList.remove("ziehen")));
    });

    // Benutzerformular: Feld "Kunde" nur bei der Rolle Kunde zeigen. Ausgeblendet ist die Auswahl auch deaktiviert
    // und wird nicht gesendet. Ohne JavaScript bleibt das Feld sichtbar - der Server ignoriert den Kunden bei der
    // Mitarbeiterrollen ohnehin (die Regeln erzwingt immer der Server).
    document.querySelectorAll("[data-rolle-auswahl]").forEach((rolle) => {
        const kundenFeld = rolle.form && rolle.form.querySelector("[data-nur-kunde]");
        if (!kundenFeld) {
            return;
        }
        const auswahl = kundenFeld.querySelector("select");
        const umschalten = () => {
            const istKunde = rolle.value === "KUNDE";
            kundenFeld.hidden = !istKunde;
            if (auswahl) {
                auswahl.disabled = !istKunde;
                auswahl.required = istKunde;
            }
        };
        rolle.addEventListener("change", umschalten);
        umschalten();
    });

    // Drucken-Knopf auf der Bestaetigungsseite
    document.querySelectorAll("[data-drucken]").forEach((knopf) => {
        knopf.addEventListener("click", () => window.print());
    });

    // Breite Tabellen scrollen in ihrem Rahmen. Chrome schiebt ein nur teilweise sichtbares Element beim
    // Fokussieren nicht nach - z. B. den E-Mail-Link am rechten Rand bei 320 px. Daher bei Tastaturfokus selbst
    // in den sichtbaren Bereich holen (WCAG 2.4.11 / 2.4.7); die Maus verschiebt nichts.
    document.addEventListener("focusin", (ereignis) => {
        const ziel = ereignis.target;
        if (ziel instanceof Element && ziel.closest(".tabelle-rahmen") && !ziel.matches(".tabelle-rahmen")
                && ziel.matches(":focus-visible")) {
            ziel.scrollIntoView({ block: "nearest", inline: "nearest" });
        }
    });
});
