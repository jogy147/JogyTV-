# JogyTV · 0.3.0

Schlanker IPTV-Client für Google TV / Android TV. Eigenständiges, natives Layout ohne WebView im TV-Player. Video spielt direkt über eine einzige LibVLC-Instanz mit Hardwaredecoder. Keine mitgelieferten IPTV-Quellen, kein Konto, keine Werbung.

## Download und Entwicklungsstand

Aktuell: **0.3.0 (öffentliche Testversion)**.

### APK direkt herunterladen

- **[JogyTV-0.3.0-armeabi-v7a.apk – Chromecast / Google TV HD (32 Bit)](https://github.com/jogy147/JogyTV-/releases/download/v0.3.0/JogyTV-0.3.0-armeabi-v7a.apk)**
- [JogyTV-0.3.0-arm64-v8a.apk – 64-Bit-Android-TV](https://github.com/jogy147/JogyTV-/releases/download/v0.3.0/JogyTV-0.3.0-arm64-v8a.apk)
- [Alle Releases, Quellcodepaket und Prüfsummen](https://github.com/jogy147/JogyTV-/releases)

Die veröffentlichten APKs sind dieselben signierten Testdateien, die zuvor direkt verteilt wurden. Sie können über eine bestehende JogyTV-Testinstallation mit derselben Signatur installiert werden. Eine separate GitHub-CI-Debug-APK kann eine andere Signatur haben. Dies ist eine Testversion.

- [Android-Builds und Testergebnisse](https://github.com/jogy147/JogyTV-/actions)
- [Build- und Teststatus](BUILD-STATUS.md)
- [Abhängigkeiten und Lizenzhinweise](THIRD_PARTY.md)

## APK per „Send Files to TV“ installieren

1. **Send Files to TV** aus dem Play Store auf Android-Handy und Google-TV-Stick installieren.
2. Die passende JogyTV-APK auf dem Handy herunterladen. Für den Chromecast HD zuerst die Variante `armeabi-v7a` probieren.
3. Beide Geräte mit demselben WLAN verbinden. Die App auf dem Fernseher öffnen und **Receive** wählen.
4. Auf dem Handy die App öffnen, **Send** wählen, die APK aus Downloads auswählen und den Fernseher als Ziel wählen.
5. Über die empfangene Datei am Fernseher die Installation starten. Falls nötig, die Installation unbekannter Apps für die verwendete Datei-App erlauben. Falls Send Files to TV die APK nicht öffnen kann, einen Android-TV-Dateimanager verwenden und die Datei im Download-Ordner öffnen.
6. Bei einer Version mit derselben Signatur einfach aktualisieren – nicht deinstallieren. Gespeicherte Quellen und Favoriten bleiben normalerweise erhalten. Danach JogyTV unter Apps starten und die Erlaubnis für unbekannte Apps bei Bedarf wieder entziehen.

## Einrichtung

1. APK für die passende Android-ABI installieren (`armeabi-v7a` oder `arm64-v8a`). Der Chromecast mit Google TV HD verwendet häufig eine 32-Bit-Android-Umgebung; die ABI lässt sich mit `adb shell getprop ro.product.cpu.abilist` prüfen.
2. App auf dem Fernseher öffnen. **Einrichtung → Handy / PC im Heimnetz** auswählen.
3. QR-Code mit der Handykamera scannen (oder die angezeigte Adresse im Browser eingeben). Beide Geräte müssen im gleichen vertrauenswürdigen Heimnetz sein.
4. M3U-Link oder Xtream Codes (direkte API; Server inklusive `http://` bzw. `https://`, Benutzername, Passwort) eintragen und übernehmen.
5. Alternativ direkt am Stick über die Fernbedienung eingeben.

Der lokale Einrichtungsserver ist nur während des Dialogs aktiv, maximal zehn Minuten, mit zufälliger Zugangsadresse. HTTP ist unverschlüsselt; deshalb ausschließlich im vertrauenswürdigen Heimnetz verwenden. Zugangsdaten/Playlist werden im privaten App-Speicher gespeichert, nicht zusätzlich in die Cloud übertragen; sie sind dort nicht separat verschlüsselt. HTTP-IPTV-Quellen sind absichtlich erlaubt, HTTPS wird empfohlen. Die App verbindet sich nur mit eigener IPTV-Quelle und deren Streams. Nutze ausschließlich Streams, für die Du Zugangsrechte besitzt.

## Bedienung

- Gelbe Umrandung zeigt die gerade per Fernbedienung fokussierte Schaltfläche oder Listenzeile; der gewählte Bereich und die gewählte Gruppe haben dauerhaft grünen Hintergrund, fetten Text und einen Punkt. Die Zeile oben zeigt den aktuellen Bereich, den Original-Gruppennamen bzw. die Suche und die Eintragszahl.
- Beim Laden der Senderliste erscheint oben ein animierter Ladebalken mit dem tatsächlichen Schritt (Verbindung, Download in KB, Auswertung bzw. Xtream-Bereich, Speichern). Nach Abschluss wird die Anzahl der Einträge oder ein Fehler angezeigt.

- Breitere Gruppen- und Senderlisten, schmalere Vorschau. 24/7-Gruppen zeigen nach Möglichkeit nur den Namen hinter dem Präfix; bei Namenskollisionen bleibt die vollständige Bezeichnung sichtbar. Langes OK auf einer Anbietergruppe öffnet die Gruppenaktionen und zeigt ihren Originalnamen.
- Live-TV: Beim Start eines Senders werden aktuelle und nächste Sendung mit Zeiten und Fortschritt angezeigt. **Programm** öffnet die vom Anbieter gelieferten weiteren Einträge. Xtream nutzt die Anbieter-EPG-API; M3U nutzt eine XMLTV-URL aus der Kopfzeile oder Einrichtung → EPG-Adresse (XMLTV), passend zur tvg-id.
- Filme und Serien: eigene native Kartenliste mit Bild, Titel, Jahr/Laufzeit und Kurzbeschreibung, soweit der Anbieter sie liefert. Linke Kategorien-/Staffelspalte; OK spielt Film/Folge direkt im Vollbild oder öffnet eine Serie. Langes OK öffnet die vollständige Info und Favoriten. Zurück führt zur vorherigen Auswahl. Bilder und ergänzende Filminfos werden nur für sichtbare Karten einzeln geladen; Serienbeschreibungen aus der aktualisierten Liste, Episodendaten aus der Serien-API. Einmal Aktualisieren ergänzt vorhandene ältere Caches. Live-TV behält die bisherige Ansicht mit Vorschau und EPG.
- Oben Live-TV, Filme oder Serien wählen. Links: Gruppen; in der Mitte: Einträge. OK startet die Vorschau.
- Erneut OK auf demselben Sender oder Vollbild-Schaltfläche: Vollbild.
- Live-TV im Vollbild: OK/Zurück öffnet Übersicht, Hoch/Runter wechselt Sender, Rechts öffnet das Player-Menü (Tonspur, Untertitel, Bildformat, Ton-Sync).
- Filme und Serienfolgen im Vollbild: Links/Rechts springt 10 Sekunden zurück/vor, gedrückt halten beschleunigt (30 Sekunden pro Sprung nach mehreren Wiederholungen). Unten pausiert bzw. setzt fort, oben öffnet das Player-Menü. OK/Zurück öffnet Übersicht. Die Zeitleiste zeigt Position und Dauer, sofern vom Stream geliefert. Spulen setzt einen seekbaren Stream voraus.
- Serien-Wiedergabe: Im Vollbild erscheint während des Intros (wenn gültige Anbieter-Zeitmarken vorliegen) eine OK-Aufforderung. Ohne Zeitmarken wird in den ersten vier Minuten ein manueller, einstellbarer Sprung angezeigt (Standard 60 s). Nur auf OK, niemals automatisch. Zurück führt immer zur Übersicht. Nach dem normalen Ende einer Xtream-Folge startet die nächste verfügbare Folge nach 10 s, auch beim Staffelwechsel; OK startet sofort, Zurück bricht ab. Bei unbekannter Dauer oder vorzeitigem Ende ist der Start der nächsten Folge nur manuell möglich. Einrichtung → Serien-Wiedergabe: Auto-Folge, Countdown und Intro-Sprung. Bei unstrukturierten M3U-Einträgen kein automatischer Wechsel zu einer möglicherweise fremden Serie.
- Einrichtung → Gespeicherte Zugangsdaten anzeigen: gespeicherte Quelle, Xtream-Server/Benutzername sofern erkennbar, Passwort und vollständiger Link erst auf Wunsch. Der Dialog ist gegen Bildschirmaufnahmen geschützt.
- Favorit-Schaltfläche oder langes OK auf einem Listeneintrag: Favorit wechseln.
- Suche oben: Live-TV, Filme oder Serien auswählen, Titel eingeben, mit Suchen oder Tastatur-Suchtaste bestätigen. Die Suche umfasst alle sichtbaren Gruppen im gewählten Bereich.
- Einrichtung → Gruppenreihenfolge: DE zuerst (Standard), AT, CH, eigene Kennung oder alphabetisch. Ausgeblendete Gruppen bleiben ausgeblendet; angeheftete Gruppen stehen davor.
- Ton-Sync in der Vorschau oder im Player-Menü: in 100-ms-Schritten Ton früher/später setzen; pro Stream gespeichert. 0 ms setzt zurück.
- Einrichtung → Netzwerkpuffer: 900/1500/2500/4000 ms; Standard 1500 ms. Gilt beim nächsten Streamstart.
- Aktualisieren lädt den zuletzt eingegebenen Link erneut, auch nach einem fehlgeschlagenen Import. Bei einem Fehler bleibt die bisherige Liste erhalten. Bei einem Neustart ohne gültigen Cache wird der gespeicherte Link automatisch erneut geladen. Unter Einrichtung → Letzter Importstatus steht die letzte Diagnose.

### Neu in 0.3.0

- **Filme/Serien → Weiterschauen:** gespeicherte Positionen werden lokal wieder aufgenommen. Bei normaler Auswahl eines begonnenen Films/einer Folge gibt es „Fortsetzen“ oder „Von vorne starten“. Bei normalen Folgenenden erscheint „✓ Gesehen“. Der Verlauf erfasst nur gestartete Streams, maximal 800 Einträge je Profil, mit gehashten Kennungen statt Stream-URLs. Einrichtung → Wiedergabeverlauf löschen. Fortsetzen setzt einen seekbaren Stream mit bekannter Dauer voraus.
- **Zuletzt gesehen** in allen drei Bereichen. Bei Xtream-Serien führt „Weiterschauen“ zur gespeicherten Folge, wenn sie noch vorhanden ist; die Folgen werden weiterhin nur bei Bedarf geladen. M3U-Episoden bleiben Einzel-Einträge.
- **Player-Menü** im Vollbild: bei Filmen und Serien Hoch drücken, bei Live-TV Rechts. Tonspuren und Untertitel stammen vom laufenden Stream; Untertitel lassen sich ausschalten. Bildformat Original/16:9/4:3/21:9 wird lokal gespeichert. Ton-Sync bleibt wie bisher verfügbar.
- Gruppe mit langem OK auswählen: nach oben verschieben, Fixierung aufheben oder ausblenden. Unter Einrichtung → Ausgeblendete Gruppen anzeigen lässt sie sich wieder einblenden (für den gerade gewählten Bereich).
- Einrichtung → Playlist automatisch aktualisieren: Aus, 12, 24 (Standard) oder 48 Stunden; Prüfung beim App-Start, kein Hintergrunddienst. Bei laufender Wiedergabe wird die neue Liste erst beim nächsten Start sichtbar; bisherige Liste bleibt bei Fehlern erhalten. Ein neu eingegebener, noch nicht erfolgreich importierter Link wird nicht automatisch mit dem alten Katalog vermischt.
- **TV-Guide** (Live-TV, oben): vier Sender pro Seite, Zeitachse in Zwei-Stunden-Fenstern, links Sender direkt starten, Programmkachel für Details wählen. Es werden nur die Sender der aktuellen Seite geladen; XMLTV wird einmal für die Seite gestreamt. Die verfügbaren Programme und Vorschauzeit hängen vom Anbieter ab; Xtream-Kurz-EPG liefert häufig nur wenige Sendungen.
- Einrichtung → IPTV-Profile: bis zu acht getrennte Profile mit eigenen Zugangsdaten, Playlist, Favoriten, Verlauf und Einstellungen. Das bisherige Profil bleibt als „Standard“ erhalten. Kein Jugendschutz/PIN, keine Cloud-Synchronisierung.

## Build

Android Studio oder JDK 17/21, Android SDK 35, Gradle 8.9, Internetzugang zu Google Maven und Maven Central. `./gradlew :app:assembleDebug :app:testDebugUnitTest` baut und prüft das Projekt. APKs liegen in `app/build/outputs/apk/debug/`.

Für ADB-Installation zunächst Entwickleroptionen und Wireless Debugging des Sticks aktivieren, dann entsprechend den am Stick gezeigten Pairing-/Verbindungsadressen `adb pair HOST:PORT` und `adb connect HOST:PORT`. `adb install -r app/build/outputs/apk/debug/app-armeabi-v7a-debug.apk` (ABI ggf. ändern).

## Umfang / Grenzen

0.3.0: Wiedergabeverlauf, Fortsetzen, Gesehen-Markierung, Ton-/Untertitelspuren, Bildformat, Gruppenverwaltung, automatische Aktualisierung, Profile und paginierter TV-Guide.

0.2.1: Intro überspringen, einstellbarer Countdown zur nächsten Folge, Staffelübergang und Abbruch.

0.2.0: Bildkarten für Filme, Serien und Folgen, bedarfsweises Laden sichtbarer Inhalte, vollständige Info und direkter Vollbildstart.

0.1.9: Lesbare Episodentitel, breitere Folgenliste, mehrzeiliger Titel und vollständige Folgeninfo.

0.1.8: Senderbezogenes EPG (Xtream / XMLTV), bedarfsgeladene Episodenbilder und Staffel-/Folgenübersicht mit Direktstart im Vollbild.

0.1.7: Dauerhafte Aktivmarkierung für Bereich und Gruppe, zusätzliche Ortszeile über dem Katalog.

0.1.6: Vor-/Zurückspulen für VOD, Zeit-/Fortschrittsanzeige, Pause/Fortsetzen sowie Einsicht in lokal gespeicherte Zugangsdaten.

0.1.5: Gelber D-Pad-Fokusrahmen (3 dp), Ladeanzeige für Cache und Playlist-Import mit Abschlussmeldung.

0.1.4: Optimierte Spaltenbreiten (32/33/35 %), zweizeilige Gruppen, gekürzte 24/7-Gruppennamen ohne Änderung der Gruppenzuordnung.

0.1.3: Bereichsübergreifender Suchdialog mit auswählbarem Bereich, Suche über alle Kategorien des Bereichs, DE-Gruppen zuerst (konfigurierbar), Ton-Synchronisation pro Stream und einstellbarer Netzwerkpuffer. Authentifizierter Xtream-API-Import über player_api.php mit getrennten Katalogen für Live-TV, Filme und Serien, Serienfolgen werden erst beim Auswählen abgerufen. Der bereits gespeicherte Xtream-artige M3U-Link wird nach einem HTTP-884-Fehler als Xtream-Zugang erkannt; alternativ in Einrichtung → Gespeicherten Link als Xtream-API laden. Ein Anbieter muss diesen API-Zugang unterstützen und das Konto freigeben. M3U-Import inklusive gzip und HTTP-Weiterleitungen, getrennte Bereiche Live-TV, Filme und Serien mit Gruppen, Favoriten, Suche, Vorschau/Vollbild, Wiederverbindungsversuche und lokalem QR-Webformular. Die Zuordnung erfolgt nach URL-Pfad, Playlist-Metadaten und Gruppen; bei uneindeutigen Anbieterdaten kann eine Zuordnung abweichen. Bei Xtream öffnet eine Serie die nach Staffel sortierten Folgen. Bei reinem M3U sind Episoden weiterhin Listeneinträge. Kein Auto-Start des letzten Senders, keine Nextcloud-Synchronisierung. Startzeit, Umschaltzeit und tatsächliche Geräteleistung müssen auf echter Hardware gemessen werden. Kein DRM-Client. Die Debug-APKs sind zum Testen, nicht als langfristig signierte Releases.

## Lizenz

JogyTV-Quellcode: GPL-3.0-or-later. Separat eingebundene LibVLC (VideoLAN) und ZXing unter ihren jeweiligen Lizenzen; siehe `THIRD_PARTY.md`. Bei öffentlicher APK-Verteilung müssen die Lizenz- und Quellcodepflichten der Abhängigkeiten erfüllt und die benötigten korrespondierenden Quellen bereitgestellt werden.
