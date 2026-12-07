# Build y lint (guardián de la build)

Fecha: 2026-11-23, 07:49–07:59. Comando, en `firmware/android`:
`$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug`

## Resultado
- `assembleDebug`: **pasa** (sin errores de compilación).
- `lintDebug`: **pasa** (la tarea no aborta). Sin avisos NewApi ni WrongThread.

## Arreglado
- `DrawAllocation` en `screens/ConfirmScreen.java:70` y `:74`: los dos `new RectF` de `onDraw` se cambian por un campo `barRect` reutilizado. Recompilado a las 07:51: build y lint pasan, 0 DrawAllocation.

## Severidad Error/Fatal que quedan (no son fallos reales en el Y1)
- `ExpiredTargetSdkVersion` (Fatal) — `app/build.gradle:37`. Es una regla de Google Play; el firmware no se publica allí. Se deja.
- `MissingPermission` BLUETOOTH_CONNECT — `screens/Screens.java:347`, `ui/ControlCenter.java:100-101`. Ese permiso solo existe desde API 31; en API 17 basta con BLUETOOTH/BLUETOOTH_ADMIN. Falso positivo; se puede silenciar con `@SuppressLint("MissingPermission")` si molesta.

## Avisos que quedan
- `DefaultLocale` (`toLowerCase()` sin `Locale`): `input/KeyRouter.java:150`, `library/Library.java:396, 419, 436, 474`, `media/Player.java:354`, `screens/Screens.java:294, 473`. Recomendado `Locale.ROOT` para claves internas.
- `StaticFieldLeak`: `library/Backdrop.java:35`, `media/Player.java:36`, `ui/Look.java:49`, `ui/Tiles.java:28`. Singletons de proceso único en un launcher; aceptable si guardan `getApplicationContext()`.
- `UnspecifiedRegisterReceiverFlag`: `LiquidActivity.java:136` (receptor `app.liquidy1.CAPTURA`). Los flags no existen en API 17; irrelevante. Además ese receptor asigna un Bitmap; es solo de depuración.
- `ViewConstructor`: todas las pantallas (`CargaScreen`, `ConfirmScreen`, `CoverFlowScreen`, `CronometroScreen`, `ExtrasScreen`, `HomeScreen`, `KeyTestScreen`, `ListScreen`, `NowPlayingScreen`, `TextScreen`, `BrightnessSheet`, `ControlCenter`). Solo afecta al editor de layouts; se ignora.
