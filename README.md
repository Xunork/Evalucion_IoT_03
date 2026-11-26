# TempoRaptor

Monitoreo inteligente de terrarios para reptiles: una app Android (Kotlin + Jetpack Compose) y una placa WeMos D1 (ESP8266) con:
- sensor DHT11 (temperatura y humedad del aire)
- sonda de humedad de suelo
- servo
- buzzer

## Estructura

| Carpeta | Contenido |
|---|---|
| `app/` | Aplicación Android |
| `firmware/TempoRaptor_ESP8266/` | Firmware de la placa |
| `sincronizacion-nube/` | Apps Script que guarda las lecturas en Google Sheets |
| `correo-bienvenida/` | Apps Script que envía el correo de bienvenida al iniciar sesión con Google |
| `docs/` | Evidencia por indicador de la evaluación y plan de contingencia |

## Configuración

Las claves no están en el repositorio. Hay que crearlas en dos archivos locales.

### 1. Firmware: `firmware/TempoRaptor_ESP8266/secrets.h`

Copia `secrets.example.h` como `secrets.h` y completa los valores:

| Constante | Valor |
|---|---|
| `WIFI_SSID` / `WIFI_PASS` | Red Wi-Fi a la que se conecta la placa |
| `AP_SSID` / `AP_PASS` | Red de respaldo que la placa enciende si no encuentra el Wi-Fi |
| `IOT_HMAC_KEY` | Clave compartida con la app: 64 caracteres hexadecimales (32 bytes) |

`AP_PASS` debe tener al menos 8 caracteres, una mayúscula y un símbolo. Si no cumple, el firmware no compila.

Para generar una clave nueva:

```
python3 -c "import secrets; print(secrets.token_hex(32))"
```

### 2. App: `local.properties`

```
sdk.dir=/ruta/al/Android/Sdk
iot.hmacKey=<el mismo valor que IOT_HMAC_KEY>
google.webClientId=<Client ID web de OAuth, para "Continuar con Google">
welcomeEmail.scriptUrl=<URL /exec de correo-bienvenida, opcional>
sync.scriptUrl=<URL /exec de sincronizacion-nube, opcional>
sync.hmacKey=<clave de 64 caracteres hex para la sincronización>
```

Si `iot.hmacKey` no coincide con la de la placa, la app rechaza todos sus datos.

## Cargar el firmware

- Placa: **LOLIN(WEMOS) D1 mini** (`esp8266:esp8266:d1_mini`), núcleo ESP8266 3.1.x.
- Librerías: *DHT sensor library* y *Adafruit Unified Sensor*.
- Con arduino-cli:

```
arduino-cli compile --fqbn esp8266:esp8266:d1_mini firmware/TempoRaptor_ESP8266
arduino-cli upload  --fqbn esp8266:esp8266:d1_mini -p /dev/ttyUSB0 firmware/TempoRaptor_ESP8266
```

## Protocolo placa ↔ app

El mismo protocolo funciona por Wi-Fi (HTTP en el puerto 80 y UDP en el 4210) y por cable USB serie (115200 baudios, una orden por línea).

| HTTP | Serie | Qué hace |
|---|---|---|
| `GET /datos` | `DATOS` | Lectura actual, umbrales, estado y nonce |
| `GET /historial?desde=N&max=M` | `HIST N M` | Muestras del búfer con secuencia mayor que N (una cada 30 s, hasta 360) |
| `GET /cmd?p=<payload>&s=<firma>` | `CMD <payload> <firma>` | Orden firmada |
| UDP `TEMPORAPTOR_DISCOVER` | — | Descubrimiento de la placa en la red |

- **Firma de las respuestas:** cada respuesta JSON termina en `"sig"`, que es HMAC-SHA256 del texto anterior a `,"sig":"` más `}`.
- **Formato de las órdenes:**
  - `umbrales;tMin:20.0;tMax:30.0;aMin:40.0;aMax:80.0;sMin:30;sMax:85;n:<nonce>`
  - `control;accion:activar;n:<nonce>`
- **Nonce:** cambia después de cada orden aceptada.
- **Bloqueo:** con 5 firmas inválidas seguidas, la placa rechaza las órdenes durante 30 s.
- **Registro serie:** los mensajes de diagnóstico empiezan con `#`.

## Sincronización con Google Sheets (`sincronizacion-nube/Code.gs`)

1. Crea una hoja de cálculo de Google y abre **Extensiones → Apps Script**. Pega el código.
2. En **Configuración del proyecto → Propiedades del script**, agrega `SYNC_KEY` con el mismo valor que `sync.hmacKey`.
3. **Implementar → Nueva implementación → Aplicación web**, con "Ejecutar como: Yo" y "Quién tiene acceso: Cualquier usuario".
4. Copia la URL que termina en `/exec` en `sync.scriptUrl` y vuelve a compilar la app.

El script verifica la firma HMAC de cada lote, no guarda filas repetidas y agrega las lecturas a la hoja `Lecturas`.

## Correo de bienvenida (`correo-bienvenida/Code.gs`)

1. En el script, cambia `WEB_CLIENT_ID` por el mismo valor que `google.webClientId`.
2. Publícalo como aplicación web, con "Ejecutar como: Yo" y acceso "Cualquier usuario".
3. Copia la URL en `welcomeEmail.scriptUrl`.

El script valida el token de Google antes de enviar el correo y lo envía una sola vez por cuenta.

## Compilar y probar la app

```
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Requiere Android 7.0 (API 24) o superior. La conexión por cable USB-OTG funciona en teléfonos con USB host.
