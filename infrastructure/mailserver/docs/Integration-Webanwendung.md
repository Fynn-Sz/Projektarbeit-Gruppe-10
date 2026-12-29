# Übergabe an Fynn

Die Anwendungsintegration und das Deployment liegen bei Fynn. Die vorbereitete compose.mail.yaml im App-Verzeichnis wurde zusammen mit der Basiskonfiguration validiert. Die Aktivierung ist offen.

- Zusätzlich zum Datenbanknetz das interne Netz gruppe10-mail-app verwenden. Die Bindung der Website an 127.0.0.1 auf Port 8080 beibehalten.
- SMTP über mail.bbk-it-10.de auf Port 587 mit Anmeldung, verpflichtendem STARTTLS und Hostnamenprüfung. Benutzer und Absender noreply@bbk-it-10.de. Das Anwendungspasswort separat zuweisen.
- Den vorbereiteten Java-Truststore schreibgeschützt einbinden und nach Image-Updates auf Basis des neuen Standard-Truststores erneuern. Zertifikatslaufzeiten überwachen.
- Nur freigegebene Testempfänger verwenden. Postfix schreibt den Absender für GMX um. Reservierung und Stornierung gemeinsam prüfen und den Eingang sowie die Antwortzustellung dokumentieren.
