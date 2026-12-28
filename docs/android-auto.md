# Handy-App und Android Auto

Das Modul `mobile/` ist die Handy-App. Sie nutzt denselben Play-Eintrag wie
die Uhr-App (`one.srz.finwatch`) und bringt zwei getrennte Dinge ins Auto:

| | Musik, Hörbücher | Video |
|---|---|---|
| Nutzbar | auch während der Fahrt | nur geparkt |
| Oberfläche | zeichnet Android Auto | `MainActivity` auf dem Auto-Display |
| Technik | `PlaybackService` (`MediaLibraryService`), `automotive_app_desc.xml` | `CAR_LAUNCHER` und `appCategory="video"` im Manifest |
| Voraussetzung | Android 9 | Android 15, siehe unten |
| Status bei Google | offiziell unterstützt | **Beta, Freigabe nötig** |

## Video: was offiziell gilt

Stand Dezember 2026:

- Laut [Entwicklerdoku](https://developer.android.com/training/cars/parked/auto)
  sind Spiele die einzige allgemein freigegebene Park-Kategorie in Android
  Auto. Video ist eine
  [Beta](https://developer.android.com/training/cars/parked/video) mit
  [Bewerbungsformular](https://forms.gle/VsXEdDEBidxw8q8u8).
- Der **interne Test** ist der einzige Test-Track ohne
  [Auto-Prüfung](https://developer.android.com/training/cars/distribute#understand-review).
  `play-publish.yml` lässt die Handy-App deshalb nur dorthin.
- Ob Android Auto die App ohne Freigabe auf dem Auto-Display anzeigt, ist
  nicht dokumentiert und muss im Auto getestet werden.

Die App gibt sich bewusst nicht als Spiel aus, um die Sperre zu umgehen: Das
wäre eine falsche Angabe gegenüber Play und würde den Eintrag gefährden, in
dem auch die Uhr-App liegt.

## Sicherheit beim Fahren

Video läuft nur, solange der Player im Vordergrund ist (`VideoGate`). Fährt
das Auto los, verdeckt Android Auto die Activity und das Video pausiert. Der
Dienst selbst erzwingt das, daher können auch Lenkradtasten es nicht
fortsetzen. In der Medienansicht von Android Auto tauchen Videos nie auf.

## Hochladen

1. GitHub → Actions → **Play Store upload** → *Run workflow*
2. `app`: **mobile**, `track`: **internal**
3. `versionCode`: Nummer des Builds. Der Build addiert 1.000.000, damit sich
   Uhr und Handy nicht in die Quere kommen.

Fehlt das Secret `PLAY_SERVICE_ACCOUNT_JSON`, lädt der Workflow nichts hoch,
hängt aber das signierte AAB als Artefakt an den Lauf. Das dann in der Play
Console von Hand unter **Testen → Interner Test → Neuer Release** hochladen,
Formfaktor Smartphone, nicht Wear OS.

In der Play Console einmalig:

1. **Test und Veröffentlichung → Erweiterte Einstellungen → Formfaktoren**:
   Android Auto hinzufügen.
2. **Interner Test → Tester**: eigenes Google-Konto eintragen und den
   Opt-in-Link auf dem Handy öffnen.

## Im Auto testen

1. App über den internen Test installieren und auf dem Handy anmelden.
2. Handy verbinden: Finwatch erscheint bei den Medien-Apps.
3. Fehlt das Video-Symbol: Android-Auto-Einstellungen → zehnmal auf
   *Version* tippen → Entwicklereinstellungen → **Unbekannte Quellen**. Laut
   [Google](https://developer.android.com/training/cars/testing) gilt der
   Schalter auch für geparkte Apps.
4. Im Stand ein Video starten, dann einen Gang einlegen: Es muss pausieren.
