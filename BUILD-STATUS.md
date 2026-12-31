# Build- und Teststatus 0.3.0

- Intro-Prompt im Vollbild: optional gültige Anbieter-Zeitmarken, ansonsten einstellbarer manueller Sprung.
- Nächste Xtream-Serienfolge mit einstellbarem 10-s-Countdown (Standard), OK sofort, Zurück abbrechen, Staffelwechsel; bei unklarer Dauer oder vorzeitigem Ende nur manuell. Einstellungen lokal gespeichert.
- Keine zusätzliche Bild-/Netzwerkbelastung; ein TV-Timer während der Wiedergabe.
- TV-Praxistest weiterhin offen.

## Änderungen 0.2.0

- Native Kartenliste für Filme/Serien/Folgen, Live-TV bleibt dreispaltig. Titel, Bild, Jahr/Laufzeit und Beschreibung soweit verfügbar.
- Recycelte Zeilen, 4 MiB Bildcache, maximal je ein Bild-/Metadatenauftrag gleichzeitig, nur sichtbare Karten, kein Abruf des gesamten Filmkatalogs im Hintergrund.
- Xtream-Serienbeschreibung aus Katalog (Aktualisieren bei älterem Cache); Filmdetails bei Bedarf über get_vod_info. Kein externer Metadatenanbieter.
- Vollbild mit OK, Rückkehr zur vorherigen Auswahl, langes OK für vollständigen Titel und Favoriten.
- TV-Praxistest weiterhin offen.

## Änderungen 0.1.9

- Staffelspalte 18 %, Folgen 46 %, Vorschau 36 % nur in der Xtream-Folgenansicht. Bis zu zwei Zeilen pro Folge und drei Titelzeilen rechts; vollständiger Titel in Folgeninfo.
- Mehrfach vorkommende Seriennamen und Folgenkennungen werden nur bei erkennbarer Übereinstimmung gekürzt. Fehlende Titel werden als solche angezeigt.
- TV-Praxistest weiterhin offen.

## Änderungen 0.1.8

- EPG mit aktueller/nächster Sendung, Fortschritt und Liste verfügbarer Programme; Xtream-EPG oder XMLTV-Adresse, keine externen Programmquellen mitgeliefert.
- Xtream-Staffel- und Folgenübersicht mit Bild, Kurzbeschreibung, direktem Vollbild und Rückkehr zur Liste; nur Bilder des Anbieters, kleiner RAM-Cache, separate Hintergrundjobs.
- EPG und Bilder müssen vom Anbieter verfügbar sein; echter TV-Test steht aus.

## Änderungen 0.1.7

- Aktiver Bereich und Gruppe mit eigener grüner Fläche und fettem Text, gelber D-Pad-Rahmen unverändert.
- Durchgehende Navigationszeile mit Bereich, Originalgruppennamen oder Suchbegriff und Anzahl der Einträge; bei Suche keine irreführende aktive Gruppe.
- Physischer TV-Test steht aus.

## Änderungen 0.1.6

- VOD-Vollbildsteuerung mit ±10 s / beschleunigten ±30 s Sprüngen, wenn LibVLC Seekability meldet; Zeit-/Fortschrittsanzeige und Pause/Fortsetzen.
- In Einrichtung gespeicherte Zugangsdaten sichtbar; Passwort und Link zunächst verdeckt, nur lokal, geschütztes Dialogfenster.
- Streaming und Tastenverhalten auf realem Gerät noch zu prüfen.

## Änderungen 0.1.5

- Gelber 3-dp-Fokusrahmen für TV-Schaltflächen und Listenzeilen, auch in App-Dialogen; gelbe Unterstreichung für fokussierte Eingabefelder. Native Zustände statt zusätzlicher Animationen.
- Sichtbare Ladeleiste mit echten Import-Schritten und Abschlussmeldung; kein fiktiver Prozentsatz.
- Fokusdarstellung und Ladeleiste müssen am echten Stick geprüft werden.

## Änderungen 0.1.4

- Spaltenbreiten 32/33/35 Prozent; 24/7-Präfixe nur in der Anzeige gekürzt; Originalbezeichnungen via langem OK.
- Die TV-Ansicht muss am physischen Chromecast geprüft werden.

## Änderungen 0.1.3

- Neue TV-Suche: Bereich frei auswählbar, Suchdialog mit explizitem Tastaturfokus und IME-Suche, Suche unabhängig von der ausgewählten Gruppe, Anzeige Trefferzahl und keine Treffer, vereinheitlichte Fokus-/Gruppenauswahl.
- Länderpriorität: standardmäßig DE vor anderen Gruppen, alternativ AT/CH/eigene Kennung oder alphabetisch. Alle/Favoriten bleiben als Sondergruppen oben; innerhalb des Landes bleibt die Anbieter-Senderreihenfolge erhalten.
- Ton-Synchronisation: LibVLC Audio-Delay in 100-ms-Schritten bis ±5 s, pro Stream gespeichert. Positive Werte verzögern den Ton, negative spielen den Ton früher. Einstellbarer Netzwerkpuffer, standardmäßig 1500 ms. Das kann bei Pufferproblemen helfen, behebt aber nicht automatisch jeden A/V-Versatz.
- Testfälle für Gruppensortierung, Suche in einem synthetischen Film-/Serienkatalog in vergleichbarer Größe und Delay-Einheiten, zusätzlich die bisherigen Import-/Xtream-Tests.
- Der physische HD-Stick wurde in der Entwicklungsumgebung nicht verbunden; Fernbedienung, Tastaturdialog und tatsächliche A/V-Synchronisation sind daher auf dem Gerät zu prüfen. Android-SDK-Build analog 0.1.2; gleiche Testsignatur, Updates behalten die vorhandenen App-Daten.

## Validierung 0.1.4

- 15 lokale JUnit-Tests bestanden, einschließlich Kürzungsregeln und Namenskollisionen.
- Installationsanleitung für Send Files to TV in README.

## Validierung 0.1.5

- 16 lokale JUnit-Tests bestanden. Neuer Test prüft die tatsächliche Byte-Meldung vor der Auswertungsphase; Xtream-Test prüft die Reihenfolge der Import-Schritte.
- Sichtprüfung der TV-Fokuszustände und Ladeanzeige auf physischem Gerät steht aus.

## Validierung 0.1.6

- 18 lokale JUnit-Tests bestanden. Zwei zusätzliche Tests für Sprungweite/Grenzen und Anzeige der Wiedergabeposition.
- LibVLC-API gegen eingebundene 3.6.2-Klassen kompiliert. Seekability, Anzeige im Videofenster und Zugangsdaten-Dialog auf echtem TV-Stick nicht praktisch geprüft.

## Validierung 0.1.7

- 19 lokale JUnit-Tests bestanden. Neuer Test prüft Navigationszeile für Bereich, Gruppe, Favoriten, Suche und Anzahl.
- UI-Darstellung am echten Fernseher steht aus.

## Validierung 0.1.8

- 22 lokale JUnit-Tests bestanden. Neue Tests für XMLTV-Zeitzonen, Senderzuordnung, Programmfortschritt und M3U-EPG-Adresse; Xtream-Test um EPG und Folgenmetadaten erweitert.
- UI, Streaming und die tatsächlichen Anbieterantworten am physischen Stick müssen geprüft werden.

## Validierung 0.1.9

- 25 lokale JUnit-Tests bestanden. Drei neue Tests für normalisierte Folgentitel, Metadaten-Fallback und Schutz aussagekräftiger Titel; der bestehende Xtream-Integrationstest prüft zusätzlich einen zusammengesetzten Serien-/Folgentitel.
- Die Darstellung am Fernseher und reale Anbieter-Metadaten müssen weiterhin am Gerät geprüft werden.

## Validierung 0.2.0

- 28 lokale JUnit-Tests bestanden. Neue Tests für Metadatenformatierung, Zusammenführen von Katalog-/Detaildaten und M3U-Metadaten; der Xtream-Integrationstest prüft zusätzlich Filme, Serien und Folgen einschließlich Jahr/Laufzeit.
- Fernbedienung, Kartenlayout und tatsächliche Performance am physischen HD-Stick noch nicht geprüft.

## Validierung 0.2.1

- 32 lokale JUnit-Tests bestanden. Neue Tests für Intro-Zeitmarken, begrenzten manuellen Sprung, Folgenreihenfolge und Countdown; Xtream-Test prüft numerische Folgen-/Staffeldaten und Intro-Metadaten.
- Der vorherige GitHub-Gradle-Build scheiterte am redundanten `ndk.abiFilters` neben ABI-Splits; diese redundante Konfiguration wurde entfernt.
- Fernbedienung, echtes LibVLC-Spulen, tatsächlicher Streamabschluss und Countdown am HD-Stick noch nicht praktisch geprüft.


## Validierung 0.3.0

- Native Oberfläche, eine LibVLC-Instanz; keine neue Laufzeitabhängigkeit.
- Tests: Verlauf/Rangfolge/Fortsetzen/Gesehen/keine Stream-URLs im Verlauf, Gruppenreihenfolge und Filter, XMLTV-Mehrsenderseite sowie vorherige Parser-/EPG-/Intrologik.
- Keine TV-Hardware im Build-System angeschlossen: reale D-Pad-Bedienung, EPG-Anbieterabdeckung, Tonspuren, Spulen und Bildformat müssen auf dem Chromecast HD im Alltag überprüft werden.
- Private Test-APKs werden mit derselben lokalen Signatur wie 0.2.1 gebaut. Schlüssel bleibt außerhalb des Repositorys. Öffentliche Release-APK weiterhin nicht veröffentlicht.
- GitHub CI 0.2.1: Android-Testcompiler konnte JDK-spezifisches `com.sun.net.httpserver` nicht auflösen. Für 0.3.0 verwenden die vorhandenen HTTP-Integrationstests einen kleinen Loopback-Testserver auf Basis von `ServerSocket` (nur Testcode).
- 38 lokale JUnit-Tests erfolgreich, einschließlich des neuen HTTP-Testservers.
- Beide APKs mit SDK 35 gebaut, Signatur geprüft und identisch zur jeweiligen 0.2.1-APK; Paket-ID de.jogy.tv, versionCode 13, versionName 0.3.0; jeweils genau eine ABI.
