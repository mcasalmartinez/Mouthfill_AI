// Prueba de comunicación I2C del sensor de pulso (MAX30102): SDA=GPIO3, SCL=GPIO2
#include <Arduino.h>
#include <Wire.h>

static const int PIN_SDA = 3;   // cables físicamente cruzados: el SDA del sensor va al GPIO3
static const int PIN_SCL = 2;   // y el SCL al GPIO2

static int leerReg(uint8_t dir, uint8_t reg) {
  Wire.beginTransmission(dir);
  Wire.write(reg);
  if (Wire.endTransmission(false) != 0) return -1;
  if (Wire.requestFrom((int)dir, 1) != 1) return -1;
  return Wire.read();
}

void setup() {
  Serial.begin(115200);
  delay(1500);
  Wire.begin(PIN_SDA, PIN_SCL);
  Wire.setClock(100000);
  Serial.printf("\n=== Escaner I2C  SDA=GPIO%d  SCL=GPIO%d ===\n", PIN_SDA, PIN_SCL);
}

void loop() {
  int n = 0;
  for (uint8_t a = 1; a < 127; a++) {
    Wire.beginTransmission(a);
    if (Wire.endTransmission() == 0) {
      n++;
      Serial.printf("Dispositivo en 0x%02X", a);
      if (a == 0x57) {
        int id = leerReg(a, 0xFF);   // Part ID: MAX30102 = 0x15, MAX30100 = 0x11
        int rev = leerReg(a, 0xFE);
        Serial.printf("  (PartID=0x%02X, Rev=0x%02X) ", id, rev);
        if (id == 0x15) Serial.print("-> MAX30102/MAX30105");
        else if (id == 0x11) Serial.print("-> MAX30100");
        else Serial.print("-> sensor tipo MAX3010x desconocido");
      }
      Serial.println();
    }
  }
  if (n == 0) {
    // 1) Estado de los pines SIN pull-up interno: 1 = el modulo los sube (conectado y alimentado), 0 = flotando/sin conectar
    Wire.end();
    pinMode(PIN_SDA, INPUT);
    pinMode(PIN_SCL, INPUT);
    delay(20);
    int sda = digitalRead(PIN_SDA), scl = digitalRead(PIN_SCL);
    // 2) Con pull-down interno: si siguen en 1, hay un pull-up externo fuerte (del modulo)
    pinMode(PIN_SDA, INPUT_PULLDOWN);
    pinMode(PIN_SCL, INPUT_PULLDOWN);
    delay(20);
    int sdaPd = digitalRead(PIN_SDA), sclPd = digitalRead(PIN_SCL);
    Serial.printf("Ningun dispositivo. Sin pull: SDA=%d SCL=%d | con pull-down: SDA=%d SCL=%d  (1/1 y 1/1 = modulo alimentado y conectado)\n",
                  sda, scl, sdaPd, sclPd);
    // 3) Escaneo con SDA y SCL intercambiados
    Wire.begin(PIN_SCL, PIN_SDA);
    for (uint8_t a = 1; a < 127; a++) {
      Wire.beginTransmission(a);
      if (Wire.endTransmission() == 0) {
        Serial.printf("  >> Responde 0x%02X con SDA/SCL INTERCAMBIADOS (cables cruzados)", a);
        if (a == 0x57) {
          int id = leerReg(a, 0xFF);
          Serial.printf("  PartID=0x%02X ", id);
          Serial.print(id == 0x15 ? "-> MAX30102/MAX30105" : id == 0x11 ? "-> MAX30100" : "-> MAX3010x desconocido");
        }
        Serial.println();
      }
    }
    Wire.end();
    Wire.begin(PIN_SDA, PIN_SCL);
    Wire.setClock(100000);
  }
  delay(2000);
}
