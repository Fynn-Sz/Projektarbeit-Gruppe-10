// Hilfe-Assistent (Chatfenster, Ticket 16). Spricht per JSON mit POST /chat/nachricht.
//
// Barrierefreiheit (WCAG 2.2 AA):
// - Modaler <dialog> mit showModal(): Die Seite dahinter ist gesperrt, Escape schliesst, danach steht der Fokus
//   wieder auf dem Knopf "Hilfe-Assistent". Beim Oeffnen steht der Fokus im Eingabefeld (autofocus).
// - Der Verlauf hat role="log": Neue Nachrichten werden hoeflich vorgelesen, ohne den Fokus zu verschieben.
//   Jede Nachricht beginnt mit einer unsichtbaren Ueberschrift "Sie" bzw. "Assistent" - damit kann man im
//   Screenreader von Nachricht zu Nachricht springen.
// - Vorschlaege sind echte Schaltflaechen. Nach einem Klick bleibt der Fokus, wo er ist (die gewaehlte
//   Schaltflaeche wird nur markiert); so wird die Antwort ungestoert vorgelesen, und Tab fuehrt direkt zu den
//   neuen Schaltflaechen. Aeltere Vorschlaege werden gesperrt und fallen aus der Tab-Reihenfolge.
// - Sicherheit: Alle Texte vom Server werden mit textContent eingesetzt, nie als HTML. Links nur auf Seiten
//   dieser Anwendung.
document.addEventListener("DOMContentLoaded", () => {
    const dialog = document.getElementById("chat");
    const start = document.getElementById("chat-start");
    const oeffnen = document.getElementById("chat-oeffnen");
    if (!dialog || !start || !oeffnen || typeof dialog.showModal !== "function" || !window.fetch) {
        return; // Ohne Unterstuetzung bleibt der Hilfe-Assistent verborgen - alle Seiten gehen auch ohne ihn
    }
    const schliessen = document.getElementById("chat-schliessen");
    const verlauf = document.getElementById("chat-verlauf");
    const formular = document.getElementById("chat-formular");
    const eingabe = document.getElementById("chat-text");
    const wenigBewegung = window.matchMedia("(prefers-reduced-motion: reduce)");

    let begruesst = false;
    let laeuft = false;
    let letzteWahl = null;
    let laufendeNummer = 0;

    start.hidden = false;
    // Platz unter dem schwebenden Knopf, damit er nie den Fokus verdeckt (WCAG 2.4.11, app.css)
    document.documentElement.classList.add("mit-chat");

    oeffnen.addEventListener("click", () => {
        dialog.showModal();
        if (!begruesst) {
            begruesst = true;
            senden({ aktion: "START" }, null);
        }
    });
    schliessen.addEventListener("click", () => dialog.close());
    dialog.addEventListener("close", () => oeffnen.focus());
    // Escape schliesst nur den Chat, nicht zusaetzlich das mobile Menue dahinter (app.js)
    dialog.addEventListener("keydown", (ereignis) => {
        if (ereignis.key === "Escape") {
            ereignis.stopPropagation();
        }
    });

    formular.addEventListener("submit", (ereignis) => {
        ereignis.preventDefault();
        const text = eingabe.value.trim();
        if (!text || laeuft) {
            return;
        }
        eingabe.value = "";
        senden({ text }, text);
    });

    // ---------- Senden ----------

    async function senden(anfrage, eigeneNachricht) {
        if (laeuft) {
            return;
        }
        laeuft = true;
        // Bewusst ohne aria-busy: Manche Screenreader lesen eine so markierte Live-Region danach gar nicht vor
        if (eigeneNachricht) {
            nachricht("benutzer", [absatz(eigeneNachricht)]);
        }
        try {
            const antwort = await fetch("/chat/nachricht", {
                method: "POST",
                credentials: "same-origin",
                headers: {
                    "Content-Type": "application/json",
                    "Accept": "application/json",
                    "X-XSRF-TOKEN": csrfToken()
                },
                body: JSON.stringify(anfrage)
            });
            const typ = antwort.headers.get("Content-Type") || "";
            if (antwort.redirected || antwort.status === 401) {
                // Sitzung abgelaufen: Spring Security leitet dann zur Anmeldeseite um
                fehler("Ihre Sitzung ist abgelaufen. Bitte melden Sie sich neu an.",
                    { text: "Zur Anmeldung", url: "/anmelden" });
                return;
            }
            const daten = typ.includes("json") ? await antwort.json() : null;
            if (!antwort.ok || !daten) {
                fehler(daten && typeof daten.detail === "string" ? daten.detail : fehlertext(antwort.status));
                return;
            }
            altesSperren();
            zeigeAntwort(daten);
        } catch (e) {
            fehler("Die Verbindung hat nicht geklappt. Bitte versuchen Sie es noch einmal.");
        } finally {
            laeuft = false;
        }
    }

    function csrfToken() {
        const eintrag = document.cookie.split("; ").find((teil) => teil.startsWith("XSRF-TOKEN="));
        return eintrag ? decodeURIComponent(eintrag.substring("XSRF-TOKEN=".length)) : "";
    }

    function fehlertext(status) {
        if (status === 403) {
            return "Die Anfrage wurde abgelehnt. Bitte laden Sie die Seite neu und versuchen Sie es noch einmal.";
        }
        if (status === 429) {
            return "Sie haben in kurzer Zeit sehr viele Nachrichten geschickt. Bitte warten Sie eine Minute.";
        }
        return "Das hat leider nicht geklappt. Bitte versuchen Sie es später noch einmal.";
    }

    function fehler(text, link) {
        const teile = [hinweis(text)];
        if (link) {
            teile.push(linkListe([link]));
        }
        sichtbarMachen(nachricht("assistent", teile));
    }

    // Vorschlaege und Formulare frueherer Antworten sperren. Was gerade den Fokus hat, bleibt fokussierbar
    // (aria-disabled), sonst ginge der Fokus verloren.
    function altesSperren() {
        verlauf.querySelectorAll(".chat-aktiv").forEach((gruppe) => {
            gruppe.classList.remove("chat-aktiv");
            gruppe.querySelectorAll("button, input").forEach((element) => {
                if (element === letzteWahl) {
                    // Haken fuers Auge, "(gewählt)" fuer Screenreader - nicht nur ueber Farbe oder Symbol
                    element.classList.add("chat-gewaehlt");
                    element.prepend(symbol("haken"));
                    const zusatz = neu("span", " (gewählt)");
                    zusatz.className = "sr-only";
                    element.append(zusatz);
                }
                if (element === document.activeElement) {
                    element.setAttribute("aria-disabled", "true");
                    if (element.tagName === "INPUT") {
                        element.readOnly = true;
                    }
                } else {
                    element.disabled = true;
                }
            });
        });
        letzteWahl = null;
    }

    // ---------- Anzeige ----------

    function zeigeAntwort(daten) {
        const teile = [];
        (Array.isArray(daten.bausteine) ? daten.bausteine : []).forEach((baustein) => {
            const bauen = baustein && BAUSTEINE[baustein.typ];
            if (bauen) {
                teile.push(bauen(baustein));
            }
        });
        if (Array.isArray(daten.vorschlaege) && daten.vorschlaege.length > 0) {
            teile.push(vorschlagsListe(daten.vorschlaege));
        }
        sichtbarMachen(nachricht("assistent", teile));
    }

    function nachricht(von, teile) {
        const element = document.createElement("div");
        element.className = "chat-nachricht chat-nachricht--" + von;
        const wer = document.createElement("h3");
        wer.className = "sr-only";
        wer.textContent = von === "assistent" ? "Assistent:" : "Sie:";
        element.append(wer, ...teile);
        verlauf.append(element);
        return element;
    }

    function sichtbarMachen(element) {
        element.scrollIntoView({ block: "start", behavior: wenigBewegung.matches ? "auto" : "smooth" });
    }

    const BAUSTEINE = {
        text: (b) => gruppe(liste(b.absaetze).map(absatz)),
        liste: (b) => {
            const element = document.createElement(b.nummeriert ? "ol" : "ul");
            element.className = "chat-liste";
            liste(b.punkte).forEach((punkt) => element.append(neu("li", punkt)));
            return element;
        },
        hinweis: (b) => hinweis(b.text),
        karten: (b) => {
            const element = document.createElement("ul");
            element.className = "chat-karten";
            liste(b.karten).forEach((karte) => element.append(neu("li", null, [maschinenKarte(karte)])));
            return element;
        },
        links: (b) => linkListe(liste(b.links)),
        zeitraum: (b) => zeitraumFormular(b),
        tabelle: (b) => tabelle(b)
    };

    // Auswertung als echte Datentabelle: Ueberschrift (caption), Spaltenkoepfe (th scope=col), erste Spalte als
    // Zeilenkopf (th scope=row), Summe im tfoot. Zahlen rechtsbuendig. Ist die Tabelle breiter als das Fenster,
    // wird ihr Rahmen per Tastatur scrollbar (tabindex, WCAG 2.1.1) - sonst bleibt er aus der Tab-Reihenfolge.
    function tabelle(b) {
        const nummer = ++laufendeNummer;
        const spalten = liste(b.spalten);
        const rahmen = document.createElement("div");
        rahmen.className = "chat-tabelle-rahmen";
        const tabelleElement = document.createElement("table");
        tabelleElement.className = "chat-tabelle";
        const ueberschrift = neu("caption", b.titel);
        ueberschrift.id = "chat-tabelle-" + nummer;
        const kopf = document.createElement("thead");
        const kopfzeile = document.createElement("tr");
        spalten.forEach((spalte, index) => {
            const zelle = neu("th", spalte);
            zelle.scope = "col";
            if (index > 0) {
                zelle.className = "chat-zahl";
            }
            kopfzeile.append(zelle);
        });
        kopf.append(kopfzeile);
        const rumpf = document.createElement("tbody");
        liste(b.zeilen).forEach((werte) => rumpf.append(tabellenzeile(werte, spalten.length)));
        tabelleElement.append(ueberschrift, kopf, rumpf);
        if (Array.isArray(b.summe)) {
            const fuss = document.createElement("tfoot");
            fuss.append(tabellenzeile(b.summe, spalten.length));
            tabelleElement.append(fuss);
        }
        rahmen.append(tabelleElement);

        const pruefen = () => {
            if (rahmen.scrollWidth > rahmen.clientWidth + 1) {
                rahmen.tabIndex = 0;
                rahmen.setAttribute("role", "region");
                rahmen.setAttribute("aria-labelledby", ueberschrift.id);
            } else {
                rahmen.removeAttribute("tabindex");
                rahmen.removeAttribute("role");
                rahmen.removeAttribute("aria-labelledby");
            }
        };
        if (window.ResizeObserver) {
            new ResizeObserver(pruefen).observe(rahmen);
        } else {
            window.requestAnimationFrame(pruefen);
        }
        return rahmen;
    }

    function tabellenzeile(werte, anzahl) {
        const zeile = document.createElement("tr");
        liste(werte).slice(0, anzahl).forEach((wert, index) => {
            const zelle = neu(index === 0 ? "th" : "td", wert);
            if (index === 0) {
                zelle.scope = "row";
            } else {
                zelle.className = "chat-zahl";
            }
            zeile.append(zelle);
        });
        return zeile;
    }

    function maschinenKarte(karte) {
        const titelId = "chat-karte-" + (++laufendeNummer);
        const artikel = document.createElement("article");
        artikel.className = "chat-karte";
        artikel.setAttribute("aria-labelledby", titelId);
        const titel = neu("h4", karte.titel);
        titel.id = titelId;
        const merkmale = document.createElement("ul");
        merkmale.className = "chat-merkmale";
        liste(karte.merkmale).forEach((merkmal) => merkmale.append(neu("li", merkmal)));
        const preis = document.createElement("p");
        preis.className = "chat-preis";
        preis.append(neu("strong", karte.preis), " ", neu("span", karte.preisDetail));
        artikel.append(titel, merkmale, preis);
        const ziel = karte.aktion && sichereAdresse(karte.aktion.url);
        if (ziel) {
            const link = linkElement(karte.aktion, ziel);
            link.className = "btn btn-primaer btn-klein";
            artikel.append(link);
        }
        return artikel;
    }

    function linkListe(links) {
        const element = document.createElement("ul");
        element.className = "chat-links";
        links.forEach((verweis) => {
            const ziel = verweis && sichereAdresse(verweis.url);
            if (ziel) {
                element.append(neu("li", null, [linkElement(verweis, ziel)]));
            }
        });
        return element;
    }

    function linkElement(verweis, ziel) {
        const link = document.createElement("a");
        link.href = ziel;
        link.append(document.createTextNode(String(verweis.text || ziel)));
        if (verweis.zusatz) {
            // Macht den Linkzweck eindeutig ("Diese Maschine reservieren: Minibagger"), WCAG 2.4.4
            const zusatz = neu("span", verweis.zusatz);
            zusatz.className = "sr-only";
            link.append(zusatz);
        }
        if (verweis.download === true) {
            // Datei (z. B. Excel-Auswertung): wird heruntergeladen, die Seite bleibt offen
            link.setAttribute("download", "");
            link.append(symbol("download"));
        } else {
            link.append(symbol("pfeil"));
        }
        return link;
    }

    function vorschlagsListe(vorschlaege) {
        const element = document.createElement("ul");
        element.className = "chat-vorschlaege chat-aktiv";
        element.setAttribute("aria-label", "Vorschläge");
        vorschlaege.forEach((vorschlag) => {
            const knopf = document.createElement("button");
            knopf.type = "button";
            knopf.className = "btn btn-zweit btn-klein";
            knopf.textContent = String(vorschlag.text);
            knopf.addEventListener("click", () => {
                if (laeuft || !knopf.closest(".chat-aktiv")) {
                    return; // gesperrter Vorschlag einer frueheren Antwort
                }
                letzteWahl = knopf;
                senden({ aktion: vorschlag.aktion, parameter: vorschlag.parameter || {} }, String(vorschlag.text));
            });
            element.append(neu("li", null, [knopf]));
        });
        return element;
    }

    function zeitraumFormular(b) {
        const nummer = ++laufendeNummer;
        const formularZeitraum = document.createElement("form");
        formularZeitraum.className = "chat-zeitraum chat-aktiv";
        const gruppeFelder = document.createElement("fieldset");
        gruppeFelder.append(neu("legend", "Eigenen Zeitraum wählen"));
        const felder = document.createElement("div");
        felder.className = "chat-zeitraum-felder";
        const von = datumsfeld(felder, "chat-von-" + nummer, "Erster Miettag", b.min, b.max, b.von);
        const bis = datumsfeld(felder, "chat-bis-" + nummer, "Letzter Miettag", b.min, b.max, b.bis);
        von.addEventListener("change", () => {
            bis.min = von.value || b.min;
        });
        const knopf = document.createElement("button");
        knopf.type = "submit";
        knopf.className = "btn btn-zweit btn-klein";
        knopf.textContent = "Zeitraum übernehmen";
        gruppeFelder.append(felder, knopf);
        formularZeitraum.append(gruppeFelder);
        // submit kommt nur, wenn die Felder gueltig sind (required, min, max) - sonst zeigt der Browser den Fehler
        formularZeitraum.addEventListener("submit", (ereignis) => {
            ereignis.preventDefault();
            if (laeuft || !formularZeitraum.classList.contains("chat-aktiv")) {
                return;
            }
            letzteWahl = knopf;
            const parameter = Object.assign({}, b.parameter, { von: von.value, bis: bis.value });
            senden({ aktion: "MASCHINE_SUCHEN", parameter },
                "Zeitraum " + deutschesDatum(von.value) + " – " + deutschesDatum(bis.value));
        });
        return formularZeitraum;
    }

    function datumsfeld(behaelter, id, beschriftung, min, max, wert) {
        const feld = document.createElement("div");
        feld.className = "feld";
        const label = neu("label", beschriftung);
        label.htmlFor = id;
        const input = document.createElement("input");
        input.type = "date";
        input.id = id;
        input.name = id;
        input.required = true;
        if (min) {
            input.min = min;
        }
        if (max) {
            input.max = max;
        }
        if (wert) {
            input.value = wert;
        }
        feld.append(label, input);
        behaelter.append(feld);
        return input;
    }

    // ---------- Kleine Helfer ----------

    function absatz(text) {
        return neu("p", text);
    }

    function hinweis(text) {
        const element = document.createElement("p");
        element.className = "chat-hinweis-text";
        const art = neu("span", "Hinweis: ");
        art.className = "sr-only";
        element.append(symbol("warnung"), art, neu("span", text));
        return element;
    }

    function gruppe(kinder) {
        const element = document.createElement("div");
        element.className = "chat-text";
        element.append(...kinder);
        return element;
    }

    function neu(tag, text, kinder) {
        const element = document.createElement(tag);
        if (text !== null && text !== undefined) {
            element.textContent = String(text);
        }
        if (kinder) {
            element.append(...kinder);
        }
        return element;
    }

    function symbol(name) {
        const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
        svg.setAttribute("aria-hidden", "true");
        svg.setAttribute("focusable", "false");
        const use = document.createElementNS("http://www.w3.org/2000/svg", "use");
        use.setAttribute("href", "/img/icons.svg#" + name);
        svg.append(use);
        return svg;
    }

    function liste(wert) {
        return Array.isArray(wert) ? wert : [];
    }

    // Nur Seiten dieser Anwendung: "/..." - nicht "//host" oder "/\host" (Browser lesen beides als fremde Adresse)
    function sichereAdresse(url) {
        return typeof url === "string" && url.startsWith("/") && !url.startsWith("//") && !url.includes("\\")
            ? url : null;
    }

    function deutschesDatum(iso) {
        const teile = String(iso).split("-");
        return teile.length === 3 ? teile[2] + "." + teile[1] + "." + teile[0] : String(iso);
    }
});
