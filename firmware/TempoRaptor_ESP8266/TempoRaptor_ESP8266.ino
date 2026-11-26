#include <ESP8266WiFi.h>
#include <ESP8266WebServer.h>
#include <WiFiUdp.h>
#include <EEPROM.h>
#include <Crypto.h>
#include <DHT.h>
#include <Servo.h>
#include "secrets.h"

constexpr size_t largoTexto(const char* s) { return *s ? 1 + largoTexto(s + 1) : 0; }
constexpr bool tieneMayuscula(const char* s) { return *s && ((*s >= 'A' && *s <= 'Z') || tieneMayuscula(s + 1)); }
constexpr bool esSimbolo(char c) {
  return c > ' ' && c <= '~' && !(c >= 'A' && c <= 'Z') && !(c >= 'a' && c <= 'z') && !(c >= '0' && c <= '9');
}
constexpr bool tieneSimbolo(const char* s) { return *s && (esSimbolo(*s) || tieneSimbolo(s + 1)); }
static_assert(largoTexto(AP_PASS) >= 8 && largoTexto(AP_PASS) <= 63, "AP_PASS: debe tener entre 8 y 63 caracteres (WPA2)");
static_assert(tieneMayuscula(AP_PASS), "AP_PASS: debe tener al menos una letra mayúscula");
static_assert(tieneSimbolo(AP_PASS), "AP_PASS: debe tener al menos un símbolo (por ejemplo # ! * % + - _ . @)");

#define PIN_DHT 4
#define DHTTYPE DHT11
#define PIN_SUELO A0
#define PIN_SERVO 5
#define PIN_BUZZER 12

const bool BUZZER_ACTIVO_EN_BAJO = false;
const int VALOR_SECO = 1023;
const int VALOR_MOJADO = 400;

const unsigned long MUESTREO_ACTIVO_MS = 2000;
const unsigned long MUESTREO_AHORRO_MS = 10000;
const unsigned long VENTANA_ACTIVA_MS = 60000;
const unsigned long INTERVALO_HISTORIAL_MS = 30000;
const unsigned long ESPERA_AP_RESPALDO_MS = 30000;
const unsigned long SERVO_DESENERGIZAR_MS = 700;
const unsigned long BLOQUEO_FIRMAS_MS = 30000;
const uint8_t MAX_FIRMAS_INVALIDAS = 5;
const uint8_t FALLAS_DHT_PARA_ALARMA = 5;
const float POTENCIA_TX_DBM = 17.0;

struct Umbrales {
  float tMin, tMax, aMin, aMax;
  int16_t sMin, sMax;
};
Umbrales umbrales = {20.0, 30.0, 40.0, 80.0, 30, 85};

const uint32_t EEPROM_MAGIC = 0x54525032;
struct BloqueEeprom {
  uint32_t magic;
  Umbrales u;
  uint32_t crc;
};

struct Muestra {
  uint32_t seq;
  uint32_t t;
  int16_t temp10;
  uint8_t aire;
  uint8_t suelo;
  uint8_t alarma;
};
const uint16_t HIST_CAP = 360;
Muestra historial[HIST_CAP];
uint16_t histCabeza = 0;
uint16_t histCantidad = 0;
uint32_t histUltimoSeq = 0;

DHT dht(PIN_DHT, DHTTYPE);
Servo miServo;
ESP8266WebServer server(80);
WiFiUDP udp;
const unsigned int PUERTO_UDP = 4210;

uint8_t claveHmac[32];
char bootId[9];
char nonceActual[9];
uint8_t firmasInvalidas = 0;
unsigned long bloqueadoHasta = 0;

float temperatura = 0.0;
float humedadAire = 0.0;
int humedadSueloPorcentaje = 0;
int lecturaBrutaADC = 0;
bool estadoAlarma = false;
bool modoManual = false;
bool sensorDhtOk = true;
uint8_t fallasDhtSeguidas = 0;
String motivoAlarma = "OK";

int servoAngulo = -1;
bool servoAdjunto = false;
unsigned long servoMovidoEn = 0;

unsigned long ultimaLectura = 0;
unsigned long ultimoHistorial = 0;
unsigned long ultimaConsultaCliente = 0;
unsigned long wifiPerdidoDesde = 0;
bool apEncendido = false;
bool wifiConectadoAntes = false;
String lineaSerie;

static uint8_t hexNib(char c) {
  if (c >= '0' && c <= '9') return c - '0';
  if (c >= 'a' && c <= 'f') return c - 'a' + 10;
  if (c >= 'A' && c <= 'F') return c - 'A' + 10;
  return 0;
}

void cargarClave() {
  const char* hex = IOT_HMAC_KEY;
  for (int i = 0; i < 32; i++) claveHmac[i] = (hexNib(hex[2 * i]) << 4) | hexNib(hex[2 * i + 1]);
}

String hmacHex(const String& mensaje) {
  uint8_t out[32];
  experimental::crypto::SHA256::hmac(mensaje.c_str(), mensaje.length(), claveHmac, sizeof(claveHmac), out, sizeof(out));
  static const char* H = "0123456789abcdef";
  String s;
  s.reserve(64);
  for (int i = 0; i < 32; i++) {
    s += H[out[i] >> 4];
    s += H[out[i] & 0x0f];
  }
  return s;
}

bool igualesTiempoConstante(const String& a, const String& b) {
  if (a.length() != b.length()) return false;
  uint8_t d = 0;
  for (unsigned int i = 0; i < a.length(); i++) d |= a[i] ^ b[i];
  return d == 0;
}

void nuevoAleatorioHex(char* dst) {
  snprintf(dst, 9, "%08x", (unsigned int)RANDOM_REG32);
}

String firmar(const String& cuerpoJson) {
  String firmado = cuerpoJson.substring(0, cuerpoJson.length() - 1);
  firmado += ",\"sig\":\"";
  firmado += hmacHex(cuerpoJson);
  firmado += "\"}";
  return firmado;
}

void logMsg(const String& s) {
  Serial.print("# ");
  Serial.println(s);
}

uint32_t crc32(const uint8_t* data, size_t len) {
  uint32_t crc = 0xFFFFFFFF;
  for (size_t i = 0; i < len; i++) {
    crc ^= data[i];
    for (int k = 0; k < 8; k++) crc = (crc >> 1) ^ (0xEDB88320 & -(crc & 1));
  }
  return ~crc;
}

void cargarUmbralesGuardados() {
  BloqueEeprom b;
  EEPROM.get(0, b);
  if (b.magic == EEPROM_MAGIC && b.crc == crc32((uint8_t*)&b.u, sizeof(b.u))) {
    umbrales = b.u;
    logMsg("Umbrales recuperados de EEPROM");
  } else {
    logMsg("EEPROM vacía o dañada: usando umbrales por defecto");
  }
}

void guardarUmbrales() {
  BloqueEeprom actual;
  EEPROM.get(0, actual);
  if (actual.magic == EEPROM_MAGIC && memcmp(&actual.u, &umbrales, sizeof(umbrales)) == 0) return;
  BloqueEeprom b;
  b.magic = EEPROM_MAGIC;
  b.u = umbrales;
  b.crc = crc32((uint8_t*)&b.u, sizeof(b.u));
  EEPROM.put(0, b);
  EEPROM.commit();
  logMsg("Umbrales guardados en EEPROM");
}

void controlarBuzzer(bool encender) {
  if (BUZZER_ACTIVO_EN_BAJO) digitalWrite(PIN_BUZZER, encender ? LOW : HIGH);
  else digitalWrite(PIN_BUZZER, encender ? HIGH : LOW);
}

void moverServo(int angulo) {
  if (angulo == servoAngulo) return;
  if (!servoAdjunto) {
    miServo.attach(PIN_SERVO);
    servoAdjunto = true;
  }
  miServo.write(angulo);
  servoAngulo = angulo;
  servoMovidoEn = millis();
}

void revisarServo() {
  if (servoAdjunto && millis() - servoMovidoEn > SERVO_DESENERGIZAR_MS) {
    miServo.detach();
    servoAdjunto = false;
  }
}

void evaluarLimitesYActuadores() {
  if (modoManual) return;

  bool tempBaja = (sensorDhtOk && temperatura > 0.1 && temperatura < umbrales.tMin);
  bool tempAlta = (sensorDhtOk && temperatura > umbrales.tMax);
  bool aireBajo = (sensorDhtOk && humedadAire > 0.1 && humedadAire < umbrales.aMin);
  bool aireAlto = (sensorDhtOk && humedadAire > umbrales.aMax);
  bool sueloBajo = (humedadSueloPorcentaje < umbrales.sMin);
  bool sueloAlto = (humedadSueloPorcentaje > umbrales.sMax);
  bool fallaSensor = !sensorDhtOk;

  if (tempBaja || tempAlta || aireBajo || aireAlto || sueloBajo || sueloAlto || fallaSensor) {
    estadoAlarma = true;
    motivoAlarma = "";
    if (tempBaja) motivoAlarma += "TEMP_BAJA ";
    if (tempAlta) motivoAlarma += "TEMP_ALTA ";
    if (aireBajo) motivoAlarma += "AIRE_BAJO ";
    if (aireAlto) motivoAlarma += "AIRE_ALTO ";
    if (sueloBajo) motivoAlarma += "TIERRA_SECA ";
    if (sueloAlto) motivoAlarma += "TIERRA_MUY_MOJADA ";
    if (fallaSensor) motivoAlarma += "FALLA_SENSOR ";
    motivoAlarma.trim();
    moverServo(90);
    controlarBuzzer(true);
  } else {
    estadoAlarma = false;
    motivoAlarma = "OK";
    moverServo(0);
    controlarBuzzer(false);
  }
}

bool modoActivo() {
  return ultimaConsultaCliente != 0 && millis() - ultimaConsultaCliente < VENTANA_ACTIVA_MS;
}

unsigned long intervaloMuestreo() {
  return (modoActivo() || estadoAlarma) ? MUESTREO_ACTIVO_MS : MUESTREO_AHORRO_MS;
}

const char* textoEnergia() {
  return (modoActivo() || estadoAlarma) ? "activo" : "ahorro";
}

void marcarCliente() {
  ultimaConsultaCliente = millis();
  if (ultimaConsultaCliente == 0) ultimaConsultaCliente = 1;
}

const char* modoWifiTexto() {
  bool sta = WiFi.status() == WL_CONNECTED;
  if (sta && apEncendido) return "STA+AP";
  if (sta) return "STA";
  if (apEncendido) return "AP";
  return "SIN_RED";
}

void encenderAp() {
  if (apEncendido) return;
  WiFi.mode(WIFI_AP_STA);
  WiFi.softAP(AP_SSID, AP_PASS);
  WiFi.setSleepMode(WIFI_NONE_SLEEP);
  apEncendido = true;
  logMsg("Wi-Fi perdido: red de respaldo " + String(AP_SSID) + " encendida (192.168.4.1)");
}

void apagarAp() {
  if (!apEncendido) return;
  if (WiFi.softAPgetStationNum() > 0) return;
  WiFi.softAPdisconnect(true);
  WiFi.mode(WIFI_STA);
  WiFi.setSleepMode(WIFI_MODEM_SLEEP);
  apEncendido = false;
  logMsg("Wi-Fi recuperado: red de respaldo apagada para ahorrar energía");
}

void gestionarWifi() {
  bool conectado = WiFi.status() == WL_CONNECTED;
  unsigned long ahora = millis();

  if (conectado && !wifiConectadoAntes) {
    logMsg("Conectado a " + String(WIFI_SSID) + " IP: " + WiFi.localIP().toString());
    wifiPerdidoDesde = 0;
  } else if (!conectado && wifiConectadoAntes) {
    logMsg("Se perdió " + String(WIFI_SSID) + ", reconectando...");
    wifiPerdidoDesde = ahora;
  }
  wifiConectadoAntes = conectado;

  if (!conectado) {
    if (wifiPerdidoDesde == 0) wifiPerdidoDesde = ahora;
    if (ahora - wifiPerdidoDesde > ESPERA_AP_RESPALDO_MS) encenderAp();
  } else if (apEncendido) {
    apagarAp();
  }
}

void guardarMuestra() {
  Muestra& m = historial[histCabeza];
  m.seq = ++histUltimoSeq;
  m.t = millis();
  m.temp10 = (int16_t)lroundf(temperatura * 10.0f);
  m.aire = (uint8_t)constrain(lroundf(humedadAire), 0, 100);
  m.suelo = (uint8_t)constrain(humedadSueloPorcentaje, 0, 100);
  m.alarma = estadoAlarma ? 1 : 0;
  histCabeza = (histCabeza + 1) % HIST_CAP;
  if (histCantidad < HIST_CAP) histCantidad++;
}

uint32_t histPrimerSeq() {
  return histCantidad == 0 ? 0 : histUltimoSeq - histCantidad + 1;
}

String jsonDatos() {
  String ip = (WiFi.status() == WL_CONNECTED) ? WiFi.localIP().toString() : WiFi.softAPIP().toString();
  String j;
  j.reserve(520);
  j += "{\"v\":2";
  j += ",\"boot\":\"" + String(bootId) + "\"";
  j += ",\"up\":" + String(millis());
  j += ",\"temperatura\":" + String(temperatura, 2);
  j += ",\"humedadAire\":" + String(humedadAire, 2);
  j += ",\"humedadTierra\":" + String(humedadSueloPorcentaje);
  j += ",\"adc\":" + String(lecturaBrutaADC);
  j += ",\"alarma\":" + String(estadoAlarma ? "true" : "false");
  j += ",\"manual\":" + String(modoManual ? "true" : "false");
  j += ",\"motivo\":\"" + motivoAlarma + "\"";
  j += ",\"sensorOk\":" + String(sensorDhtOk ? "true" : "false");
  j += ",\"tMin\":" + String(umbrales.tMin, 1);
  j += ",\"tMax\":" + String(umbrales.tMax, 1);
  j += ",\"aMin\":" + String(umbrales.aMin, 1);
  j += ",\"aMax\":" + String(umbrales.aMax, 1);
  j += ",\"sMin\":" + String(umbrales.sMin);
  j += ",\"sMax\":" + String(umbrales.sMax);
  j += ",\"ip\":\"" + ip + "\"";
  j += ",\"wifi\":\"" + String(modoWifiTexto()) + "\"";
  j += ",\"rssi\":" + String(WiFi.status() == WL_CONNECTED ? WiFi.RSSI() : 0);
  j += ",\"energia\":\"" + String(textoEnergia()) + "\"";
  j += ",\"muestreoMs\":" + String(intervaloMuestreo());
  j += ",\"txDbm\":" + String(POTENCIA_TX_DBM, 1);
  j += ",\"histSeq\":" + String(histUltimoSeq);
  j += ",\"histCant\":" + String(histCantidad);
  j += ",\"nonce\":\"" + String(nonceActual) + "\"";
  j += "}";
  return j;
}

String jsonHistorial(uint32_t desde, uint16_t maximo) {
  if (maximo == 0 || maximo > 40) maximo = 40;
  uint32_t primero = histPrimerSeq();
  uint32_t inicio = max(desde + 1, primero);
  unsigned long ahora = millis();
  String j;
  j.reserve(160 + maximo * 32);
  j += "{\"boot\":\"" + String(bootId) + "\"";
  j += ",\"primero\":" + String(primero);
  j += ",\"ultimo\":" + String(histUltimoSeq);
  j += ",\"items\":[";
  uint16_t n = 0;
  if (histCantidad > 0) {
    for (uint32_t s = inicio; s <= histUltimoSeq && n < maximo; s++, n++) {
      uint16_t idx = (histCabeza + HIST_CAP - (histUltimoSeq - s + 1)) % HIST_CAP;
      const Muestra& m = historial[idx];
      if (n) j += ",";
      j += "[" + String(m.seq) + "," + String(ahora - m.t) + "," + String(m.temp10 / 10.0f, 1) + "," +
           String(m.aire) + "," + String(m.suelo) + "," + String(m.alarma) + "]";
    }
  }
  j += "]}";
  return j;
}

String jsonError(const char* codigo) {
  String j = "{\"error\":\"";
  j += codigo;
  j += "\",\"nonce\":\"" + String(nonceActual) + "\"}";
  return j;
}

String campo(const String& payload, const char* clave) {
  String k = String(";") + clave + ":";
  int i = payload.indexOf(k);
  if (i < 0) return "";
  i += k.length();
  int f = payload.indexOf(';', i);
  return f < 0 ? payload.substring(i) : payload.substring(i, f);
}

int procesarOrden(const String& payload, const String& firma, String& respuesta) {
  unsigned long ahora = millis();
  if (bloqueadoHasta != 0 && (long)(bloqueadoHasta - ahora) > 0) {
    respuesta = firmar(jsonError("bloqueado"));
    return 429;
  }
  bloqueadoHasta = 0;

  if (payload.length() == 0 || payload.length() > 200 || !igualesTiempoConstante(hmacHex(payload), firma)) {
    if (++firmasInvalidas >= MAX_FIRMAS_INVALIDAS) {
      bloqueadoHasta = ahora + BLOQUEO_FIRMAS_MS;
      if (bloqueadoHasta == 0) bloqueadoHasta = 1;
      firmasInvalidas = 0;
      logMsg("Demasiadas firmas inválidas: órdenes bloqueadas 30 s");
    }
    respuesta = firmar(jsonError("firma"));
    return 401;
  }
  firmasInvalidas = 0;

  if (campo(payload, "n") != String(nonceActual)) {
    respuesta = firmar(jsonError("nonce"));
    return 409;
  }

  int sep = payload.indexOf(';');
  String accion = sep < 0 ? payload : payload.substring(0, sep);

  if (accion == "umbrales") {
    Umbrales u;
    u.tMin = campo(payload, "tMin").toFloat();
    u.tMax = campo(payload, "tMax").toFloat();
    u.aMin = campo(payload, "aMin").toFloat();
    u.aMax = campo(payload, "aMax").toFloat();
    u.sMin = campo(payload, "sMin").toInt();
    u.sMax = campo(payload, "sMax").toInt();
    bool valido = u.tMin < u.tMax && u.aMin < u.aMax && u.sMin < u.sMax &&
                  u.tMin >= -10 && u.tMax <= 60 && u.aMin >= 0 && u.aMax <= 100 && u.sMin >= 0 && u.sMax <= 100;
    if (!valido) {
      respuesta = firmar(jsonError("valores"));
      return 400;
    }
    umbrales = u;
    guardarUmbrales();
    modoManual = false;
    evaluarLimitesYActuadores();
  } else if (accion == "control") {
    String a = campo(payload, "accion");
    if (a == "activar") {
      modoManual = true;
      estadoAlarma = true;
      motivoAlarma = "MANUAL";
      moverServo(90);
      controlarBuzzer(true);
    } else if (a == "apagar") {
      modoManual = false;
      estadoAlarma = false;
      moverServo(0);
      controlarBuzzer(false);
      evaluarLimitesYActuadores();
    } else {
      respuesta = firmar(jsonError("accion"));
      return 400;
    }
  } else {
    respuesta = firmar(jsonError("accion"));
    return 400;
  }

  nuevoAleatorioHex(nonceActual);
  logMsg("Orden aceptada: " + accion);
  respuesta = firmar(jsonDatos());
  return 200;
}

void enviarJson(int codigo, const String& cuerpo) {
  server.sendHeader("Cache-Control", "no-store");
  server.send(codigo, "application/json", cuerpo);
}

void manejarDatos() {
  marcarCliente();
  enviarJson(200, firmar(jsonDatos()));
}

void manejarHistorial() {
  marcarCliente();
  uint32_t desde = server.hasArg("desde") ? strtoul(server.arg("desde").c_str(), nullptr, 10) : 0;
  uint16_t maximo = server.hasArg("max") ? server.arg("max").toInt() : 40;
  enviarJson(200, firmar(jsonHistorial(desde, maximo)));
}

void manejarOrden() {
  marcarCliente();
  String respuesta;
  int codigo = procesarOrden(server.arg("p"), server.arg("s"), respuesta);
  enviarJson(codigo, respuesta);
}

void manejarObsoleto() {
  enviarJson(410, "{\"error\":\"usar /cmd con firma HMAC\"}");
}

void manejarRaiz() {
  String html = "<!DOCTYPE html><html lang='es'><head><meta charset='UTF-8'>";
  html += "<meta name='viewport' content='width=device-width, initial-scale=1.0'>";
  html += "<meta http-equiv='refresh' content='5'>";
  html += "<title>TempoRaptor - WeMos D1</title>";
  html += "<style>body{font-family:sans-serif;background:#121212;color:#eee;text-align:center;padding:20px;}";
  html += ".card{background:#1e1e1e;border-radius:10px;padding:15px;margin:10px auto;max-width:360px;}";
  html += ".alerta{color:#ff5252;font-weight:bold;} .ok{color:#69f0ae;font-weight:bold;} small{color:#999}</style></head><body>";
  html += "<h2>Monitoreo WeMos D1 (TempoRaptor)</h2>";
  html += "<div class='card'><p>Temperatura: <strong>" + String(temperatura, 1) + " &deg;C</strong> (" + String(umbrales.tMin, 1) + "-" + String(umbrales.tMax, 1) + ")</p>";
  html += "<p>Humedad aire: <strong>" + String(humedadAire, 1) + " %</strong> (" + String(umbrales.aMin, 0) + "-" + String(umbrales.aMax, 0) + ")</p>";
  html += "<p>Humedad tierra: <strong>" + String(humedadSueloPorcentaje) + " %</strong> (" + String(umbrales.sMin) + "-" + String(umbrales.sMax) + ")</p>";
  html += "<p>Estado: <span class='" + String(estadoAlarma ? "alerta'>ALERTA (" + motivoAlarma + ")" : "ok'>NORMAL") + "</span></p>";
  html += "<small>Solo lectura. Los cambios requieren la app (órdenes firmadas HMAC-SHA256).<br>";
  html += "Wi-Fi: " + String(modoWifiTexto()) + " &middot; Energía: " + String(textoEnergia());
  html += " &middot; Búfer: " + String(histCantidad) + "/" + String(HIST_CAP) + "</small></div></body></html>";
  server.send(200, "text/html", html);
}

void procesarLineaSerie(String linea) {
  linea.trim();
  if (linea.length() == 0) return;
  marcarCliente();

  if (linea == "DATOS") {
    Serial.println(firmar(jsonDatos()));
  } else if (linea == "PING") {
    Serial.println(firmar("{\"pong\":true,\"boot\":\"" + String(bootId) + "\"}"));
  } else if (linea.startsWith("HIST")) {
    uint32_t desde = 0;
    uint16_t maximo = 40;
    int a = linea.indexOf(' ');
    if (a > 0) {
      int b = linea.indexOf(' ', a + 1);
      desde = strtoul(linea.substring(a + 1, b < 0 ? linea.length() : b).c_str(), nullptr, 10);
      if (b > 0) maximo = linea.substring(b + 1).toInt();
    }
    Serial.println(firmar(jsonHistorial(desde, maximo)));
  } else if (linea.startsWith("CMD ")) {
    int b = linea.lastIndexOf(' ');
    String payload = linea.substring(4, b);
    String firma = linea.substring(b + 1);
    String respuesta;
    procesarOrden(payload, firma, respuesta);
    Serial.println(respuesta);
  } else {
    Serial.println("{\"error\":\"orden_desconocida\"}");
  }
}

void leerSerie() {
  while (Serial.available()) {
    char c = (char)Serial.read();
    if (c == '\n' || c == '\r') {
      if (lineaSerie.length()) procesarLineaSerie(lineaSerie);
      lineaSerie = "";
    } else if (lineaSerie.length() < 300) {
      lineaSerie += c;
    } else {
      lineaSerie = "";
    }
  }
}

void atenderUdp() {
  int len = udp.parsePacket();
  if (!len) return;
  char buf[32];
  int n = udp.read(buf, sizeof(buf) - 1);
  buf[n > 0 ? n : 0] = 0;
  if (strncmp(buf, "TEMPORAPTOR_DISCOVER", 20) != 0) return;
  marcarCliente();
  udp.beginPacket(udp.remoteIP(), udp.remotePort());
  udp.print(firmar(jsonDatos()));
  udp.endPacket();
}

void leerSensores() {
  float h = dht.readHumidity();
  float t = dht.readTemperature();
  if (!isnan(h) && !isnan(t)) {
    humedadAire = h;
    temperatura = t;
    fallasDhtSeguidas = 0;
    sensorDhtOk = true;
  } else if (++fallasDhtSeguidas >= FALLAS_DHT_PARA_ALARMA) {
    if (sensorDhtOk) logMsg("DHT11 sin respuesta: alarma FALLA_SENSOR");
    sensorDhtOk = false;
    fallasDhtSeguidas = FALLAS_DHT_PARA_ALARMA;
  }

  lecturaBrutaADC = analogRead(PIN_SUELO);
  humedadSueloPorcentaje = constrain(map(lecturaBrutaADC, VALOR_SECO, VALOR_MOJADO, 0, 100), 0, 100);

  evaluarLimitesYActuadores();
}

void setup() {
  Serial.begin(115200);
  Serial.println();
  pinMode(PIN_BUZZER, OUTPUT);
  controlarBuzzer(false);

  cargarClave();
  nuevoAleatorioHex(bootId);
  nuevoAleatorioHex(nonceActual);

  EEPROM.begin(sizeof(BloqueEeprom));
  cargarUmbralesGuardados();

  dht.begin();
  moverServo(0);

  WiFi.persistent(false);
  WiFi.mode(WIFI_STA);
  WiFi.setAutoReconnect(true);
  WiFi.setOutputPower(POTENCIA_TX_DBM);
  WiFi.setSleepMode(WIFI_MODEM_SLEEP);
  WiFi.begin(WIFI_SSID, WIFI_PASS);
  logMsg("TempoRaptor v2 iniciado. boot=" + String(bootId) + " conectando a " + String(WIFI_SSID) + "...");

  server.on("/", manejarRaiz);
  server.on("/datos", manejarDatos);
  server.on("/historial", manejarHistorial);
  server.on("/cmd", manejarOrden);
  server.on("/umbrales", manejarObsoleto);
  server.on("/control", manejarObsoleto);
  server.onNotFound([]() { enviarJson(404, "{\"error\":\"ruta\"}"); });
  server.begin();
  udp.begin(PUERTO_UDP);

  leerSensores();
  guardarMuestra();
  ultimaLectura = ultimoHistorial = millis();
}

void loop() {
  gestionarWifi();
  server.handleClient();
  atenderUdp();
  leerSerie();
  revisarServo();

  unsigned long ahora = millis();
  if (ahora - ultimaLectura >= intervaloMuestreo()) {
    ultimaLectura = ahora;
    leerSensores();
    logMsg("T " + String(temperatura, 1) + "C | Aire " + String(humedadAire, 1) + "% | Tierra " +
        String(humedadSueloPorcentaje) + "% (ADC " + String(lecturaBrutaADC) + ") | " +
        (estadoAlarma ? "ALERTA [" + motivoAlarma + "]" : String("OK")) + " | " + modoWifiTexto() + " " +
        (WiFi.status() == WL_CONNECTED ? WiFi.localIP().toString() : String("")) +
        " | energia " + textoEnergia());
  }
  if (ahora - ultimoHistorial >= INTERVALO_HISTORIAL_MS) {
    ultimoHistorial = ahora;
    guardarMuestra();
  }

  delay(2);
}
