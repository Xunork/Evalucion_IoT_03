# Plan de contingencia y continuidad operativa — TempoRaptor

**Objetivo:** que el reptil nunca quede sin monitoreo ni alarma, aunque falle la
comunicación entre la app y los sensores.

**Principio de diseño:** la placa decide sola. La app configura y observa, pero el
control (alarma, buzzer y servo) corre en el microcontrolador con los últimos umbrales
recibidos. Por eso perder la app o la red no detiene el control del terrario.

## Escenarios

| # | Falla | Cómo se detecta | Respuesta automática | Recuperación | Pérdida de datos |
|---|---|---|---|---|---|
| 1 | El teléfono pierde el Wi-Fi o se aleja | La app no recibe respuesta firmada | Aviso rojo "Sin conexión con la placa desde HH:mm" en la app. La placa sigue controlando el terrario y guardando una muestra cada 30 s | Al volver la conexión, la app descarga el historial faltante y envía las órdenes en espera | Ninguna hasta 3 h de corte (360 muestras) |
| 2 | Se cae el router o el Wi-Fi de la placa | `WiFi.status()` en la placa | Reconexión automática. A los 30 s la placa enciende su red de respaldo `TempoRaptor_IoT` (192.168.4.1) | La app la encuentra sola (último paso de la búsqueda). Al volver el Wi-Fi la placa apaga la red de respaldo | Ninguna |
| 3 | No hay ninguna red disponible | — | Conectar el teléfono por **cable USB-OTG**: la app usa la comunicación serie | Automática al enchufar (Android ofrece abrir TempoRaptor) | Ninguna |
| 4 | El usuario da una orden sin conexión | `sendCommand` devuelve `UNREACHABLE` | La orden se guarda en SQLite (`comandos_pendientes`) y se avisa al usuario | Se envía sola al reconectar (solo la última de cada tipo) | Ninguna |
| 5 | No hay Internet (nube) | `NET_CAPABILITY_VALIDATED` | Las lecturas quedan en el teléfono como pendientes | Subida automática con reintentos crecientes (30 s a 30 min), o con el botón "Sincronizar" | Ninguna (también se puede exportar a CSV) |
| 6 | Corte de energía de la placa | Cambia el `boot` | Al encender recupera los umbrales de la EEPROM (con CRC32) y retoma el control | La app detecta el nuevo `boot` y descarga el búfer nuevo | Se pierden las muestras en RAM del período sin luz |
| 7 | Falla del sensor DHT11 (cable suelto) | 5 lecturas inválidas seguidas | Alarma `FALLA_SENSOR` (buzzer y servo) y alerta "Falla del sensor DHT11" en la app | Vuelve a la normalidad apenas el sensor responde | Ninguna (las lecturas inválidas no se guardan) |
| 8 | Ataque o mensaje alterado | Firma HMAC inválida o nonce vencido | Se rechaza y se cuenta en "Mensajes rechazados". Con 5 firmas inválidas, bloqueo de 30 s | Automática | Ninguna |
| 9 | Batería del teléfono baja | `EnergyPolicy` | Baja la frecuencia de consulta y de subida a la nube | Vuelve a normal al cargar | Ninguna (el búfer de la placa cubre la diferencia) |

## Roles y acciones manuales
- **Cuidador:** si el aviso rojo dura más de 10 minutos, revisar que la placa tenga
  luz (página `http://<ip>/` o la red `TempoRaptor_IoT`) y, si hace falta, conectar
  por cable USB-OTG.
- **Mantenimiento:** el registro serie de la placa (115200 baudios, líneas `#`)
  muestra el estado de Wi-Fi, energía y alarmas para diagnosticar.

## Pruebas realizadas (26-11-2026)
1. Se apagó el Wi-Fi del teléfono a las 10:58:40 durante unos 2 minutos. La app mostró
   el aviso de contingencia y la placa siguió con la alarma activa.
2. Durante el corte se activó "Servo / Riego". La orden quedó en espera y, al
   reconectar, la placa la recibió (`ALERTA [MANUAL]`). Órdenes en espera: 0.
3. Las muestras 29 a 32, tomadas durante el corte, se descargaron sin huecos: 34 en la
   placa y 34 en el teléfono.
4. Se reinició la placa y recuperó los umbrales 28–32 °C desde la EEPROM.
