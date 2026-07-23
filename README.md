# VozLectora

App Android para convertir texto largo a audio con voces neuronales naturales
(motor Piper/VITS vía sherpa-onnx, 100% offline), con pausas correctas en
puntos y comas, reproducción en la app y exportación a MP3.

## Cómo compilar

1. Sube este proyecto a un repo de GitHub (nuevo, no hace falta que sea el mismo de RamCleaner).
2. Ve a la pestaña **Actions** del repo y ejecuta el workflow **Build APK**
   (o simplemente haz push a `main`, se dispara solo).
3. Cuando termine, descarga el APK desde el artefacto `VozLectora-debug`.

## Voces incluidas

Todas las voces vienen del catálogo abierto (licencia MIT) de modelos Piper
convertidos por el proyecto sherpa-onnx. Se descargan la primera vez que las
uses (no vienen dentro del APK, para no complicar la compilación), y quedan
guardadas en el celular para usarlas sin conexión después.

Puedes agregar más voces fácilmente editando `Voice.kt`: el catálogo completo
está en https://k2-fsa.github.io/sherpa/onnx/tts/all/ — cada voz de ese
catálogo tiene su URL de descarga en formato
`vits-piper-<idioma>-<nombre>-<calidad>.tar.bz2`.

## Importar tus propias voces

La app permite importar un `.zip` con un modelo Piper (`.onnx` + su config
`.json` o `.yaml`). Si el zip no trae `tokens.txt` (las voces Piper "crudas"
no lo traen), la app intenta generarlo automáticamente a partir del
`phoneme_id_map` de la config.

**Importante:** esto funciona con voces Piper/VITS reales. Las voces que se
descargan dentro de la app **MultiTTS** no son compatibles — esas son voces
propietarias de otras empresas (Microsoft, Samsung, Acapella, Vocalizer...)
que MultiTTS reproduce con decodificadores propios hechos por ingeniería
inversa. Replicar eso no es algo que se pueda ni deba construir aquí.

## Cómo se agrega el motor de voz (sherpa-onnx)

La primera versión intentaba traer el motor como dependencia de JitPack, pero
ese paquete no existe publicado ahí (dio error 401). Se cambió por algo más
confiable: el propio workflow de GitHub Actions descarga, en cada compilación:

1. El código Kotlin oficial del motor (`Tts.kt`), directo del repo de sherpa-onnx.
2. Las librerías nativas (.so) ya compiladas, del último release publicado.

Ambas cosas son descargas simples de GitHub, sin depender de resolución de
Maven/JitPack, así que es mucho más difícil que vuelva a fallar por este motivo.

## Si la compilación vuelve a fallar

Si aparece otro error en Actions, pégame el log completo y lo reviso. Ya
verifiqué el código de `TtsEngine.kt` contra el código fuente real de
sherpa-onnx, así que debería compilar limpio ahora.

## Estructura del proyecto

```
app/src/main/java/com/vozlectora/app/
├── MainActivity.kt        → interfaz (Compose)
├── MainViewModel.kt       → lógica y estado de la pantalla
├── Voice.kt               → modelo de voz y catálogo incluido
├── VoiceManager.kt        → descarga/instala/importa voces
├── PiperConfigUtils.kt    → genera tokens.txt desde config .json/.yaml
├── TtsEngine.kt           → motor de síntesis (sherpa-onnx)
├── TextChunker.kt         → separa el texto en frases con pausas
└── AudioPlayerExporter.kt → reproduce y exporta a MP3
```
