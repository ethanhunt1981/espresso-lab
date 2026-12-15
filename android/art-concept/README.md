# Android Art Concept

Referenz- und Quellmaterial für die Gestaltung der Android-App. Der Ordner dient
nur als Vorlage und wird **nicht** ins APK eingebaut.

> Die Bilddateien selbst sind über `.gitignore` vom Repository ausgeschlossen —
> teils wegen der Rechte Dritter, teils wegen der Dateigröße (zusammen ~18 MB).
> Im Repo liegt nur diese Beschreibung; die Frames lassen sich mit den unten
> dokumentierten Parametern neu erzeugen.

## Referenz

| Datei | Zweck |
| --- | --- |
| `referenz-cafe-app-design-itboomi.jpg` | Fremdes Referenzbild (Quelle: itboomi.com). Reine Stilvorlage für Farbwelt, Typografie und Kartenaufbau. Es wurde kein Bildinhalt daraus übernommen. |
| `render-espresso-shot-gemini.png` | Älteres eigenes KI-Render (Gemini, Hochformat). Nicht mehr in Verwendung, bleibt als Zwischenstand liegen. |

## Brüh-Szene (Bildsequenz)

Die Brüh-Szene im Studio ist eine **Bildsequenz aus sechs Frames** derselben
Szene, die sich nur im Füllstand der Tasse unterscheiden. Die App blendet sie
weich über den Bezugsfortschritt über.

| Datei | Füllstand |
| --- | --- |
| `shot-frame-0-empty.jpeg` | leer |
| `shot-frame-1-20.jpeg` | 20 % |
| `shot-frame-2-40.jpeg` | 40 % |
| `shot-frame-3-60.jpeg` | 60 % |
| `shot-frame-4-80.jpeg` | 80 % |
| `shot-frame-5-100.jpeg` | 90 % |

Alle sechs wurden einzeln geprüft: Drift im Bereich Maschine/Hintergrund
1,6–1,9 von 255, Tassenkontur auf ±0,1 % identisch — die Bilder sind also
praktisch deckungsgleich.

### Aufbereitung

Die Rohbilder (2720×1530, JPEG) werden auf die Tassen-Szene beschnitten,
verkleinert und als App-Assets abgelegt:

- Beschnitt: seitlich je 10 %, oben 16 %, unten 4 %
  → `crop=2176:1224:272:244`
- Skalierung: `scale=1000:562` (16:9)
- Ergebnis: WebP, Qualität 82, ca. 26 KB pro Frame
- Ziel: `android/app/src/main/res/drawable-nodpi/shot_frame_0..5.webp`
- Vorschau der Ergebnisse: `_preview/preview_frame_N.jpg`

Der komplette Befehl pro Frame (ffmpeg):

```text
ffmpeg -y -i shot-frame-1-20.jpeg -vf "crop=2176:1224:272:244,scale=1000:562" \
  -c:v libwebp -quality 82 -compression_level 6 -preset picture shot_frame_1.webp
```

WebP statt JPEG spart hier 58 % (371 KB → 156 KB) bei praktisch gleicher Optik.
Der Code referenziert die Frames als `R.drawable.shot_frame_0..5`, das Format
ist für den Aufruf egal.

Gezeichnet werden in `ShotAnimationView` nur noch die bewegten Teile:
animierter Kaffeestrahl mit Tropfen und Spritzer, Dampf und der warme
Lichtschein. Maschine, Tasse und Untertasse kommen aus den Fotos.
