#include <WiFi.h>
#include <WebServer.h>
#include <Wire.h>
#include "DHT.h"

// network parameters
const char* WIFI_SSID = "Breathalyzer-ESP32";
const char* WIFI_PASS = "breath1234";

// pin map for ESP32
const int MQ3_PIN = 34;
const int DHT_PIN = 4;
#define DHTTYPE DHT11

// resistor values for voltage divider
const float R_TOP = 8000.0;
const float R_BOTTOM = 20500.0;
const float DIVIDER_GAIN = (R_TOP + R_BOTTOM) / R_BOTTOM;

const float STANDARD_TEMP = 20.0;    // standard temperature in C
const float STANDARD_HUMID = 65.0;   // standard relative humidity in %

//calibration
const float SOBER_BREATH_VOLTAGE = 0.85; 
const float BAC_DEADBAND = 0.075;        

const unsigned long READ_INTERVAL_MS = 200;       
const unsigned long DHT_MIN_INTERVAL_MS = 1500;   

// state
WebServer server(80);
DHT dht(DHT_PIN, DHTTYPE);

char latestLine[96] = "";
unsigned long lastTick = 0;
unsigned long lastDhtReadMs = 0;

float lastValidTemp = STANDARD_TEMP;
float lastValidHumid = STANDARD_HUMID;
bool hasValidDht = false;

void handleData() {
  server.sendHeader("Cache-Control", "no-store");
  if (latestLine[0] == '\0') {
    server.send(503, "text/plain", "no reading yet");
  } else {
    server.send(200, "text/plain", latestLine);
  }
}

void setLine(const char* text) {
  snprintf(latestLine, sizeof(latestLine), "%s", text);
  Serial.println(latestLine);
}

// average of 16 samples using ESP32 factory ADC calibration
float readMq3Volts() {
  uint32_t sum = 0;
  for (int i = 0; i < 16; i++) {
    sum += analogReadMilliVolts(MQ3_PIN);
    delay(2);
  }
  float pinVolts = (sum / 16.0) / 1000.0;
  return pinVolts * DIVIDER_GAIN; //scale due to ESP32 taking max 3.3V so voltage divider is applied
}

void updateDhtCached(unsigned long now) {
  if (!hasValidDht || (now - lastDhtReadMs >= DHT_MIN_INTERVAL_MS)) {
    lastDhtReadMs = now;
    float h = dht.readHumidity();
    float t = dht.readTemperature();

    if (!isnan(h) && !isnan(t)) {
      lastValidHumid = h;
      lastValidTemp = t;
      hasValidDht = true;
    }
  }
}

void takeReading() {
  unsigned long now = millis();
  updateDhtCached(now);

  if (!hasValidDht) {
    setLine("Failed to read from DHT sensor!");
    return;
  }

  float humidity = lastValidHumid;
  float temperature = lastValidTemp;

  float mq3Voltage = readMq3Volts();
  if (mq3Voltage <= 0.0f) mq3Voltage = 0.001f;
  int mq3Raw = (int)((mq3Voltage / 5.0f) * 1023.0f); // 10-bit scale for ADC

  float tempFactor = 1.0f + (0.015f * (temperature - STANDARD_TEMP));
  float humidFactor = 1.0f + (0.008f * (humidity - STANDARD_HUMID));
  float denom = tempFactor * humidFactor;
  if (denom < 0.1f) denom = 0.1f;

  // Substract baseline offset before calculating compensated BAC
  float effectiveVoltage = mq3Voltage - SOBER_BREATH_VOLTAGE;
  if (effectiveVoltage < 0.001f) effectiveVoltage = 0.001f;

  float compensatedVoltage = effectiveVoltage / denom;
  float mgL = 0.67f * compensatedVoltage;
  float estimatedBAC = mgL * 0.1f;

  float rawBAC = 0.67f * mq3Voltage * 0.1f;
  if (rawBAC < BAC_DEADBAND) {
    rawBAC = 0.0f;
    estimatedBAC = 0.0f;
  }

  char line[96];
  snprintf(line, sizeof(line), "%d,%.2f,%.4f,%.4f,%.1f,%.1f",
           mq3Raw, mq3Voltage, rawBAC, estimatedBAC, temperature, humidity);
  setLine(line);
}

void setup() {
  Serial.begin(115200);
  analogSetAttenuation(ADC_11db); // full input range for ESP32 ADC
  dht.begin();

  // create WiFi on ESP32
  WiFi.mode(WIFI_AP);
  if (!WiFi.softAP(WIFI_SSID, WIFI_PASS)) {
    Serial.println("Failed to start the WiFi access point");
  }

  Serial.print("WiFi network: ");
  Serial.println(WIFI_SSID);
  Serial.print("Open http://");
  Serial.println(WiFi.softAPIP());

  server.on("/data", handleData);
  server.begin();
}

void loop() {
  server.handleClient(); // answers the Android app requests

  unsigned long now = millis();
  if (now - lastTick >= READ_INTERVAL_MS) {
    lastTick = now;
    takeReading();
  }

  delay(2);
}