// Pet tracker: LilyGO T-A7670E R2, 20 m geofence, buzzer, Telegram, SMS, MQTT.
// Needs LilyGO's TinyGSM fork (copy lib/ from Xinyuan-LilyGO/LilyGo-Modem-Series).
// Board: "ESP32 Dev Module", PSRAM enabled.
#define TINY_GSM_MODEM_A7670
#define TINY_GSM_RX_BUFFER 1024
#include <TinyGsmClient.h>
#include <Preferences.h>
#include "ca_cert.h"

// ===== FILL THESE IN =====
const char *APN        = "your.apn";
const char *MQTT_HOST  = "192.168.1.8";
const uint16_t MQTT_PORT = 1883;            // 8883 = HiveMQ Cloud (TLS); 1883 = local HiveMQ 4 (plain)
const bool MQTT_TLS      = false;           // false for plain MQTT on 1883
const char *MQTT_USER  = "";
const char *MQTT_PASS  = "";
const char *TG_TOKEN   = "123456:ABC";      // from @BotFather
const char *TG_CHAT_ID = "123456789";       // your chat id
const char *SMS_NUMBER = "+10000000000";    // backup alert
#define DEVICE_ID "pet01"

// ===== SETTINGS =====
const float FENCE_M = 20, RETURN_M = 17;
const int   CONFIRM = 3;                    // fixes in a row
const uint32_t GPS_EVERY = 5000, PUB_EVERY = 15000, REALERT = 300000;

// ===== PINS (T-A7670 ESP32) =====
#define PIN_TX 26
#define PIN_RX 27
#define PIN_PWRKEY 4
#define PIN_POWERON 12
#define PIN_RESET 5
#define PIN_DTR 25
#define PIN_BAT 35
#define PIN_BUZZER 32                       // active buzzer via transistor

const char *T_DATA = "pet/" DEVICE_ID "/data";
const char *T_CMD  = "pet/" DEVICE_ID "/cmd";

TinyGsm modem(Serial1);
Preferences prefs;
double homeLat = 0, homeLon = 0, sumLat = 0, sumLon = 0;
float lat = 0, lon = 0, dist = 0;
bool hasHome = false, outside = false, pending = false;
int outCount = 0, inCount = 0, homeSamples = 0;
uint32_t tGps = 0, tPub = 0, tAlert = 0, tNet = 0, buzzUntil = 0;
String pendingMsg;

double metres(double a1, double o1, double a2, double o2) {
  double dA = radians(a2 - a1), dO = radians(o2 - o1);
  double h = sq(sin(dA / 2)) + cos(radians(a1)) * cos(radians(a2)) * sq(sin(dO / 2));
  return 6371000.0 * 2 * atan2(sqrt(h), sqrt(1 - h));
}

float batteryVolts() { return analogReadMilliVolts(PIN_BAT) * 2 / 1000.0; }

String urlEncode(const String &s) {
  String out;
  char b[4];
  for (size_t i = 0; i < s.length(); i++) {
    uint8_t c = s[i];
    if (isalnum(c)) out += (char)c;
    else { snprintf(b, sizeof(b), "%%%02X", c); out += b; }
  }
  return out;
}

bool telegram(const String &msg) {
  if (!modem.https_begin()) return false;
  String url = String("https://api.telegram.org/bot") + TG_TOKEN +
               "/sendMessage?chat_id=" + TG_CHAT_ID + "&text=" + urlEncode(msg);
  bool ok = modem.https_set_url(url) && modem.https_get() == 200;
  modem.https_end();
  return ok;
}

void notify(const String &msg) {
  Serial.println(msg);
  bool tg = telegram(msg);
  bool sms = modem.sendSMS(SMS_NUMBER, msg);
  pending = !tg && !sms;                    // retry only if both failed
  pendingMsg = msg;
}

String mapLink() { return "https://maps.google.com/?q=" + String(lat, 6) + "," + String(lon, 6); }

void publish(const char *event) {
  if (!modem.mqtt_connected()) return;
  char j[220];
  snprintf(j, sizeof(j),
    "{\"event\":\"%s\",\"lat\":%.6f,\"lon\":%.6f,\"dist\":%.1f,\"outside\":%s,\"batt\":%.2f}",
    event, lat, lon, dist, outside ? "true" : "false", batteryVolts());
  modem.mqtt_publish(0, T_DATA, j);
}

void setHome(double a, double o) {
  homeLat = a; homeLon = o; hasHome = true;
  outside = false; outCount = inCount = 0;
  prefs.putDouble("lat", a);
  prefs.putDouble("lon", o);
  Serial.printf("Home set: %.6f, %.6f\n", a, o);
}

// App commands: "sethome" (resample), "buzz", "stop"
void onMessage(const char *topic, const uint8_t *data, uint32_t len) {
  String c;
  for (uint32_t i = 0; i < len; i++) c += (char)data[i];
  if (c == "sethome") { hasHome = false; outside = false; homeSamples = 0; sumLat = sumLon = 0; }
  else if (c == "buzz") buzzUntil = millis() + 30000;
  else if (c == "stop") buzzUntil = 0;
}

void connectMqtt() {
  bool ok = strlen(MQTT_USER) > 0
    ? modem.mqtt_connect(0, MQTT_HOST, MQTT_PORT, DEVICE_ID, MQTT_USER, MQTT_PASS)
    : modem.mqtt_connect(0, MQTT_HOST, MQTT_PORT, DEVICE_ID);
  if (ok) {
    modem.mqtt_set_callback(onMessage);
    modem.mqtt_subscribe(0, T_CMD);
  }
}

void pulseKey() {
  digitalWrite(PIN_PWRKEY, LOW);  delay(100);
  digitalWrite(PIN_PWRKEY, HIGH); delay(100);
  digitalWrite(PIN_PWRKEY, LOW);
}

void startModem() {
  pinMode(PIN_POWERON, OUTPUT); digitalWrite(PIN_POWERON, HIGH);
  pinMode(PIN_RESET, OUTPUT);
  digitalWrite(PIN_RESET, LOW);  delay(100);
  digitalWrite(PIN_RESET, HIGH); delay(2600);
  digitalWrite(PIN_RESET, LOW);
  pinMode(PIN_DTR, OUTPUT); digitalWrite(PIN_DTR, LOW);
  pinMode(PIN_PWRKEY, OUTPUT);
  Serial1.begin(115200, SERIAL_8N1, PIN_RX, PIN_TX);
  pulseKey();
  for (int i = 0; !modem.testAT(1000); i++) {
    if (i == 30) ESP.restart();
  }
}

void setup() {
  Serial.begin(115200);
  pinMode(PIN_BUZZER, OUTPUT);
  prefs.begin("tracker");
  if (prefs.isKey("lat")) {
    homeLat = prefs.getDouble("lat");
    homeLon = prefs.getDouble("lon");
    hasHome = true;
  }
  startModem();
  modem.setNetworkAPN(APN);
  if (!modem.waitForNetwork(120000L) || !modem.setNetworkActive(APN, false)) ESP.restart();
  modem.mqtt_begin(MQTT_TLS, MQTT_TLS);
  if (MQTT_TLS) modem.mqtt_set_certificate(HivemqRootCA);
  connectMqtt();
  for (int i = 0; !modem.enableGPS(-1, -1); i++) {
    if (i == 20) ESP.restart();
    delay(1000);
  }
}

void checkFence() {
  uint8_t fix = 0;
  float a = 0, o = 0;
  if (!modem.getGPS(&fix, &a, &o) || (a == 0 && o == 0)) return;
  lat = a; lon = o;

  if (!hasHome) {                           // average 10 fixes as home
    sumLat += a; sumLon += o;
    if (++homeSamples >= 10) {
      setHome(sumLat / 10, sumLon / 10);
      buzzUntil = millis() + 500;
    }
    return;
  }

  dist = metres(homeLat, homeLon, lat, lon);
  outCount = dist > FENCE_M  ? outCount + 1 : 0;
  inCount  = dist < RETURN_M ? inCount + 1 : 0;

  if (!outside && outCount >= CONFIRM) {
    outside = true; tAlert = millis();
    buzzUntil = millis() + 60000;
    publish("exit");
    notify("ALERT: Pet left the safe zone (" + String(dist, 0) + " m). " + mapLink());
  } else if (outside && inCount >= CONFIRM) {
    outside = false; buzzUntil = 0;
    publish("return");
    notify("Pet is back in the safe zone.");
  } else if (outside && millis() - tAlert > REALERT) {
    tAlert = millis();
    notify("Pet still outside (" + String(dist, 0) + " m). " + mapLink());
  }
}

void loop() {
  uint32_t now = millis();
  // beep pattern, non-blocking (pauses while a message is sending)
  digitalWrite(PIN_BUZZER, (int32_t)(buzzUntil - now) > 0 && (now / 300) % 2);

  if (now - tGps >= GPS_EVERY) { tGps = now; checkFence(); }
  if (now - tPub >= PUB_EVERY && lat != 0) { tPub = now; publish("update"); }

  if (now - tNet >= 30000) {
    tNet = now;
    if (!modem.mqtt_connected()) connectMqtt();
    if (pending) notify(pendingMsg);
    static bool lowSent = false;
    float v = batteryVolts();               // about 0 V on USB only
    if (!lowSent && v > 2.5 && v < 3.5) { lowSent = true; notify("Tracker battery is low."); }
  }
  modem.mqtt_handle();
}
