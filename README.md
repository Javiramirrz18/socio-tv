# Socio TV

Pantalla de inicio (launcher) propia para Android TV, estilo Apple TV: saludo y reloj, clima (Open-Meteo, sin clave), estado del Wi-Fi, entradas HDMI, barra de apps ordenable, panel de ajustes rápidos, fondos rotativos y protector de pantalla. Java puro, sin Gradle.

Se hizo para un Challenger 40DCOL (Android 14, ~1 GB de RAM). Pide Android 9 (API 28) o superior.

## Preparar las herramientas

No vienen en el repositorio. Van en estas carpetas, en la raíz:

| Carpeta | Contenido |
|---|---|
| `tools/jdk/<jdk-17...>/` | JDK 17 |
| `tools/sdk/build-tools/34.0.0/` | Android build-tools 34 |
| `tools/sdk/platforms/android-34/` | Plataforma Android 34 |
| `adb/platform-tools/` | adb (Android platform-tools) |

Se descargan de <https://developer.android.com/studio#command-line-tools-only> (aceptando la licencia de Android) y de <https://adoptium.net>. Con `sdkmanager`: `sdkmanager "build-tools;34.0.0" "platforms;android-34"`.

## Preparar el televisor

1. Activar las opciones de desarrollador (tocar varias veces "Compilación" en *Acerca de*).
2. Activar la depuración por red e identificar la IP del TV.
3. Conectar y aceptar el permiso en la pantalla del TV:

```powershell
.\adb\platform-tools\adb.exe connect IP_DEL_TV:5555
```

## Compilar e instalar

Elige una clave para tu firma (mínimo 6 caracteres). La primera compilación crea `launcher/socio.keystore`: guárdalo, porque sin él no se puede actualizar la app sin desinstalarla.

```powershell
$env:SOCIO_KS_PASS = "tu-clave"
```

```powershell
.\launcher\build.ps1 -Install -Tv IP_DEL_TV:5555
```

## Dejarlo como inicio

Con Socio TV instalado y probado, se desactiva el launcher original (en Google TV o Android TV suele ser `com.google.android.tvlauncher`; en otros modelos cambia):

```powershell
.\adb\platform-tools\adb.exe shell pm disable-user --user 0 com.google.android.tvlauncher
```

Para volver al original:

```powershell
.\adb\platform-tools\adb.exe shell pm enable com.google.android.tvlauncher
```

## Personalizar

- **Fondos:** copiar fotos a `/sdcard/Android/data/tv.socio.launcher/files/fondos`. Sin fotos, dibuja paisajes.
- **Ciudad del clima:** se escribe desde la propia pantalla.
- **Barra de apps:** mantener OK sobre una app. La lista inicial está en `DEFAULT_DOCK` (`MainActivity.java`).

## Skills

Este proyecto se hizo con Claude Code sin usar ni crear skills.

## Estado

La versión original quedó instalada en el TV. Esta copia cambia tres cosas (la clave y la IP ya no van escritas en el código, y la barra inicial tiene una app personal menos). Se compiló sin errores desde esta copia, pero no se volvió a instalar en el TV. El protector de pantalla quedó sin probar.
