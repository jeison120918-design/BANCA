# Mi Banca POS — Punto de Venta Local (Android)

Aplicación Android (Capacitor + WebView + plugin nativo de impresión) para un **único vendedor / un solo teléfono / un solo local**.
100% offline: todos los datos se guardan en el propio teléfono (`localStorage` del WebView).

**Versión 2.1** · Añade impresión térmica Bluetooth (58 mm / 80 mm) e impresión PDF A4 nativa del sistema Android.

## Funcionalidades

- 🔐 **Login por PIN de 4 dígitos** (por defecto `1234`, cambiable en Configuración → Seguridad).
- 🎰 **Venta de jugadas**: Quiniela · Palé · Tripleta con teclado numérico grande.
- 🎟️ **Emisión de ticket** con:
  - 🖨️ **Impresión térmica Bluetooth** en impresoras de **58 mm** y **80 mm** (ESC/POS).
  - 📄 **Impresión PDF A4** nativa del sistema Android (Google Cloud Print / Mopria / HP / guardar como PDF).
  - 📱 Compartir por WhatsApp / apps del sistema.
- 🏆 **Registro de números ganadores por sorteo** — la app detecta automáticamente los tickets ganadores.
- 💵 **Marcado de pagos de premios** a clientes.
- 📊 **Contabilidad completa**: ingresos, premios pagados, otros gastos por categoría, **ganancia neta**.
- 🗓️ **Filtros por rango**: hoy, ayer, semana, mes, personalizado.
- 📄 **Reporte contable PDF A4** e **exportación CSV**.
- 🔒 **Cierre de caja diario** con histórico.
- 💾 **Respaldo y restauración** en JSON descargable.
- ⚙️ Config: nombre del local, dirección, teléfono, emoji/logo, multiplicadores, límites de venta e **impresora Bluetooth**.

## Cambios v2.1 (Fix crítico)

- ✅ **Los PDF A4 y reportes contables ahora sí se imprimen** — antes `window.print()` era ignorado por el WebView; ahora se usa el `PrintManager` nativo de Android, que abre el diálogo de impresión oficial con opciones de guardar como PDF, enviar a impresora Wi-Fi/USB, etc.
- ✅ **Impresión térmica Bluetooth** en anchos de **58 mm** y **80 mm** con comandos ESC/POS.
- ✅ **Auto-limpieza del carrito** después de emitir el ticket (antes las jugadas persistían visibles hasta pulsar “Nueva venta”).
- ✅ **Nueva pestaña Configuración → Impresora**: seleccionar impresora emparejada, prueba de impresión y auto-impresión al cobrar.

## Configurar la impresora térmica

1. Enciende tu impresora térmica Bluetooth y ponla en modo emparejamiento.
2. Empar\u00e9jala desde **Ajustes de Android → Bluetooth**.
3. Abre la app → **⚙️ Config → Impresora**.
4. Elige el **ancho de papel** (58 mm o 80 mm) según tu modelo.
5. Pulsa **🔄 Buscar emparejadas** y selecciónala en el desplegable.
6. Pulsa **🧪 Prueba de impresión** para verificar.
7. Opcionalmente activa **Imprimir automáticamente** para que salga el ticket sin pulsar nada al cobrar.
8. **💾 Guardar configuración**.

## Compilar en Codemagic

El proyecto ya incluye `codemagic.yaml` listo. Solo necesitas:

1. Subir este proyecto a un repositorio (GitHub / GitLab / Bitbucket).
2. Conectarlo en **Codemagic → Add Application**.
3. Elegir el workflow `android-debug` (o `android-release-unsigned`) y presionar **Start new build**.

El APK saldrá en `android/app/build/outputs/apk/debug/app-debug.apk` como artefacto descargable.

### Compilar en local (opcional)

```bash
npm install
npx cap sync android
cd android
./gradlew assembleDebug
```

APK: `android/app/build/outputs/apk/debug/app-debug.apk`

## Estructura

```
├── www/index.html                          # Toda la UI web (HTML + CSS + JS en un archivo)
├── capacitor.config.json                   # Config Capacitor
├── package.json                            # Deps Capacitor
├── codemagic.yaml                          # Pipeline CI
└── android/                                # Proyecto Android nativo (Gradle)
    ├── app/
    │   ├── build.gradle                    # versionCode 3, versionName "2.1"
    │   └── src/main/
    │       ├── AndroidManifest.xml         # permisos INTERNET + BLUETOOTH_*
    │       ├── java/com/bancarpro/app/
    │       │   ├── MainActivity.java       # inyecta PrinterBridge en el WebView
    │       │   └── PrinterBridge.java      # PDF A4 (PrintManager) + Térmica BT (ESC/POS)
    │       ├── res/…
    │       └── assets/public/index.html    # copia sincronizada del www/index.html
    └── …
```

## API JS ↔ Nativo

El bridge expuesto por `PrinterBridge.java` es accesible en el WebView como `window.AndroidPrinter`:

| Método | Descripción |
| ------ | ----------- |
| `printPdfA4(html, jobName)` | Abre el diálogo del PrintManager nativo con el HTML como contenido A4 |
| `listPairedBluetooth()` | Retorna JSON con las impresoras BT emparejadas (`[{name, address}]`) |
| `printThermal(text, widthMm, macAddress)` | Envía comandos ESC/POS a la impresora térmica (58 o 80 mm) |
| `hasBluetooth()` / `hasPrintService()` | Diagnóstico de capacidades del dispositivo |

Los resultados se emiten por `window.dispatchEvent(new CustomEvent('androidPrinter', { detail:{event, msg} }))`.

## Permisos

- `INTERNET` — para el WebView.
- `BLUETOOTH`, `BLUETOOTH_ADMIN` — Android ≤ 11.
- `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` — Android 12+ (se piden en tiempo de ejecución la primera vez).
- No requiere ubicación (usamos `neverForLocation`).

## Personalización rápida

- **Nombre del local, dirección, teléfono, emoji**: `⚙️ Config → Mi Local`.
- **Multiplicadores de pago** (× por RD$1 apostado): `Config → Precios`.
- **Loterías activas**: `Config → Loterías`.
- **Impresora térmica**: `Config → 🖨️ Impresora`.

## Notas de seguridad

- El PIN se guarda en el mismo teléfono. Si lo olvidas, borra los datos de la app desde Android (Ajustes → Aplicaciones → Mi Banca POS → Almacenamiento → Borrar datos) — perderás la información. Por eso: **haz respaldos periódicos** desde `Config → Datos → Exportar respaldo`.
