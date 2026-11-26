# TempoRaptor — Evidencia por indicador (Evaluación 3, IoT y Aplicación Móvil)

Sistema: app Android (Kotlin + Jetpack Compose) + WeMos D1 (ESP8266) con DHT11, sonda de
humedad de suelo, servo y buzzer.

| Parte | Ubicación |
|---|---|
| Firmware de la placa | `firmware/TempoRaptor_ESP8266/TempoRaptor_ESP8266.ino` |
| Seguridad (HMAC) en la app | `app/src/main/java/com/example/temporaptor/data/IotSecurity.kt` |
| Cliente de la placa (USB / Wi-Fi) | `data/Esp8266SensorClient.kt` |
| Comunicación serie USB-OTG (CH340) | `data/UsbSerialLink.kt` |
| Almacenamiento local (SQLite) | `data/ReadingStore.kt` |
| Sincronización (búfer → teléfono → nube) | `data/IotSyncEngine.kt`, `data/CloudSync.kt` |
| Almacenamiento externo (Google Sheets) | `sincronizacion-nube/Code.gs` |
| Política de energía | `data/EnergyPolicy.kt` |
| Pantalla de diagnóstico | `SensorScanActivity.kt` (Perfil → "Sensores IoT, seguridad y energía") |
| Pruebas unitarias | `app/src/test/java/com/example/temporaptor/IotSecurityTest.kt` |
| Plan de contingencia | `docs/PLAN_CONTINGENCIA.md` |

---

## 3.1.1 Seguridad, integridad y reconexión

### 3.1.1.1 Envío de información segura
- **Autenticación de mensajes HMAC-SHA256** con una clave compartida de 256 bits. Cada
  respuesta de la placa lleva `"sig"` y la app descarta todo lo que no esté firmado.
- **Órdenes firmadas con nonce de un solo uso**: la placa entrega un `nonce` aleatorio,
  la app firma `orden;parámetros;n:<nonce>`, y tras aceptar una orden la placa cambia el
  nonce. Una orden capturada no se puede volver a usar (anti-replay).
- **Bloqueo por fuerza bruta**: con 5 firmas inválidas seguidas, la placa rechaza las
  órdenes durante 30 s.
- Las rutas antiguas sin autenticación (`/umbrales`, `/control`) responden `410` y la
  página web de la placa es de solo lectura.
- La clave de la red de respaldo debe cumplir una política (mínimo 8 caracteres, una mayúscula y un símbolo) que el firmware verifica al compilar (`static_assert`).
- Las credenciales del Wi-Fi y la clave están en `secrets.h` (excluido de git) y en
  `local.properties`, no en el código.
- Las contraseñas de usuario se guardan con PBKDF2-SHA256 y salt, y la nube se usa solo
  por HTTPS.

### 3.1.1.2 Integridad de los datos
- La firma HMAC cubre el JSON exacto que se envía: si cambia un solo carácter, la app lo
  rechaza (prueba `signedJson_tamperedValue_isRejected`).
- **Antirrepetición de lecturas**: cada respuesta lleva `boot` (id de arranque) y `up`
  (tiempo encendido). Si llega una respuesta más vieja que la última aceptada, se
  descarta.
- Cada muestra del búfer tiene un número de secuencia, así el teléfono detecta los
  huecos. En SQLite la clave única `(boot, seq)` impide duplicados.
- La app valida los rangos físicos (por ejemplo, temperatura entre -20 y 80 °C) y la
  placa valida los umbrales recibidos (mín < máx, dentro de límites) antes de aplicarlos.
- La EEPROM de la placa guarda los umbrales con CRC32.
- Contadores visibles en pantalla: "Mensajes con firma válida" y "Mensajes rechazados".

### 3.1.1.3 Reconexión automática
- **App**: en cada ciclo busca la placa en este orden: USB → última IP → descubrimiento
  UDP (broadcast) → barrido de la subred → red de respaldo `192.168.4.1`.
- **Placa**: usa `WiFi.setAutoReconnect(true)`. Si no hay Wi-Fi en 30 s, enciende su
  red de respaldo `TempoRaptor_IoT`, y la apaga sola cuando vuelve el Wi-Fi.
- Si la orden falla porque el nonce cambió, la app pide uno nuevo y reintenta una vez.

### 3.1.1.4 Almacenamiento temporal en el móvil y en el microcontrolador
- **Microcontrolador**: búfer circular en RAM de 360 muestras, una cada 30 s (3 horas).
  Se consulta con `GET /historial?desde=N` o `HIST N` por serie.
- **Móvil**: base SQLite `temporaptor_lecturas.db` con dos tablas:
  - `lecturas`: las muestras, con la marca `sincronizada`.
  - `comandos_pendientes`: órdenes dadas sin conexión.
- **Prueba realizada**: se apagó el Wi-Fi del teléfono durante unos 2 minutos. Al
  reconectar, la app descargó las muestras 29 a 32, tomadas durante el corte, sin
  huecos (se comprobó con el CSV exportado).

## 3.1.2 Comunicación serial y almacenamiento (app móvil)

### 3.1.2.5 La app envía instrucciones por comunicación serial
- `UsbSerialLink.kt` implementa el driver del **CH340** (el chip USB-serie de la WeMos)
  con la API USB Host de Android, a 115200 baudios 8N1. La app envía
  `CMD <payload> <firma>`, `DATOS` y `HIST`.
- Al enchufar la placa por cable USB-OTG, Android ofrece abrir TempoRaptor (filtro
  `usb_device_filter.xml`).
- Por Wi-Fi se usa el mismo protocolo (`/cmd`, `/datos`, `/historial`).

### 3.1.2.6 La app recibe instrucciones por comunicación serial
- Lee líneas JSON firmadas por el puerto serie. Ignora las líneas de registro (`#`) y
  verifica la firma antes de usar el dato.

### 3.1.2.7 Almacenamiento temporal para sincronizar con almacenamiento externo
- Las lecturas quedan en SQLite como `sincronizada = 0`. `CloudSync` las sube por
  HTTPS a Google Sheets en lotes de 200, firmados con HMAC, cuando hay Internet
  validado. Solo se marcan como sincronizadas cuando el servidor confirma. Si falla,
  reintenta con espera creciente (de 30 s hasta 30 min).
- Cada lote tiene un id, así que si se reenvía no se duplica en la hoja.
- Las órdenes dadas sin conexión se guardan y se envían solas al volver la placa
  (probado: "Servo / Riego" activado sin Wi-Fi llegó a la placa al reconectar).
- Además, **Exportar CSV** guarda todas las lecturas en Descargas (almacenamiento
  externo del teléfono).

## 3.1.3 Microcontrolador y consumo energético

### 3.1.3.8 El microcontrolador envía información
- La placa envía JSON firmado por tres canales:
  - HTTP (`/datos`, `/historial`)
  - UDP (respuesta al descubrimiento)
  - **puerto serie** (respuestas a `DATOS`/`HIST`/`CMD` y registro `#` cada muestreo)

### 3.1.3.9 El microcontrolador recibe instrucciones por serie
- `leerSerie()` / `procesarLineaSerie()` en el firmware atiende `DATOS`, `PING`,
  `HIST <desde> [max]` y `CMD <payload> <firma>`, con la misma seguridad que por Wi-Fi.
- Probado desde el notebook por `/dev/ttyUSB0`:

```
DATOS firma valida: True
Firma alterada detectada: True
Orden con firma falsa -> firma
Orden firmada con nonce viejo -> nonce
Orden valida -> tMin 21.0, firma resp True, nonce rotado True
Repetir la misma orden (replay) -> nonce
firma falsa #6 -> bloqueado
Tras reinicio: umbrales desde EEPROM tMin/tMax = 28.0 32.0
```

### 3.1.3.10 Consumo de energía (sensores y móvil)
**Placa**
- Muestreo adaptativo: cada 2 s si alguien consultó en el último minuto o hay alarma;
  cada 10 s si no.
- La red propia (AP) solo se enciende como respaldo: un AP no deja dormir la radio.
- Con Wi-Fi normal usa `WIFI_MODEM_SLEEP` y `delay(2)` en el `loop()`.
- Potencia de transmisión reducida a 17 dBm (el máximo es 20,5).
- El servo se desenergiza 0,7 s después de moverse (un servo sostenido consume aunque
  no se mueva).
- `WiFi.persistent(false)`: no reescribe la flash en cada conexión.

**Teléfono**
- La consulta solo corre con la app en primer plano (`repeatOnLifecycle(STARTED)`).
- Planes según batería, en `EnergyPolicy.kt`:

| Modo | Lectura en vivo | Historial | Barrido de red | Subida a la nube |
|---|---|---|---|---|
| Normal / cargando | 2 s | 30 s | 60 s | 1 min |
| Ahorro (< 30 %) | 5 s | 60 s | 3 min | 5 min (lotes de ≥ 20) |
| Crítico (< 15 % o ahorro del sistema) | 10 s | 2 min | desactivado | 15 min (lotes de ≥ 60) |

- Se quitaron los permisos de Bluetooth y ubicación, que no se usaban.

## 3.1.4 Estándares, datos personales y continuidad

### 3.1.4.11 Seguridad de la conexión según estándares ISO
| Control | Implementación |
|---|---|
| ISO/IEC 27001 A.8.5 Autenticación segura | Órdenes con HMAC-SHA256 + nonce; bloqueo tras 5 intentos |
| ISO/IEC 27001 A.8.24 Uso de criptografía | HMAC-SHA256 (256 bits), PBKDF2 para contraseñas, HTTPS a la nube |
| ISO/IEC 27001 A.8.20 Seguridad de redes | AP solo de respaldo con clave aleatoria de 12 caracteres; política verificada al compilar (mín. 8 caracteres, una mayúscula, un símbolo); rutas sin autenticación desactivadas |
| ISO/IEC 27001 A.8.9 Gestión de la configuración | Credenciales en `secrets.h` / `local.properties`, fuera de git |
| ISO/IEC 27001 A.8.15 Registro | Contadores de mensajes verificados/rechazados; registro serie de la placa |
| IEC 62443-4-2 CR 3.1 Integridad de la comunicación | Firma de cada mensaje; antirrepetición |
| IEC 62443-4-2 CR 1.11 Intentos fallidos | Bloqueo de 30 s tras 5 firmas inválidas |
| ISO/IEC 27400 (seguridad IoT) | Clave por dispositivo, actualización de firmware por cable, mínima superficie expuesta |

**Riesgo aceptado y documentado:** el tráfico local placa↔app va en HTTP sin cifrar. Es
autenticado e íntegro (HMAC), pero no confidencial: se pueden leer las mediciones de
temperatura y humedad, que no son datos personales. TLS en el ESP8266 requiere
certificados que Android no acepta sin una CA propia. Queda como mejora futura.

### 3.1.4.12 Protección de datos personales (Ley 19.628 / Ley 21.719)
- Las contraseñas se guardan con PBKDF2-SHA256 (salt aleatorio y comparación en tiempo
  constante), con bloqueo por intentos fallidos.
- Login con Google: se valida emisor, audiencia, expiración y nonce del token.
- Los datos de la app se excluyen de los respaldos en la nube y de la transferencia
  entre dispositivos (`backup_rules.xml`, `data_extraction_rules.xml`).
- **Minimización**: se eliminaron los permisos de ubicación y Bluetooth. Lo que se
  sincroniza a la nube no incluye datos personales: solo mediciones, `boot` y número de
  secuencia, sin correo ni nombre.

### 3.1.4.13 Plan de contingencia y continuidad operativa
Ver `docs/PLAN_CONTINGENCIA.md`. En la app, la tarjeta de conexión muestra el aviso
"Plan de contingencia activo" con la hora del corte y las órdenes en espera.

### 3.1.4.14 Compatibilidad con versiones de Android y hardware
- `minSdk 24` (Android 7.0) a `targetSdk 37`.
- Ramas por versión de Android:
  - permiso de notificaciones (API 33+)
  - `PendingIntent.FLAG_MUTABLE` para el permiso USB (API 31+)
  - `MediaStore.Downloads` (API 29+), con alternativa en la carpeta externa de la app
    para Android 7 a 9
  - `ContextCompat.registerReceiver` (receptor no exportado)
- USB host declarado `required="false"`: la app se instala también en teléfonos sin OTG.
- Sin código nativo: funciona en arm64-v8a, armeabi-v7a y x86/x86_64.
- Probado en un Motorola moto e32 (Android 11, API 30).
