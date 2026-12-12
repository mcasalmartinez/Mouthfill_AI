#include <Arduino.h>
#include <BLE.h>

// PresostatoAI · HX710B + ESP32-C6 SuperMini
// - USB serie: "Crudo: X | Delta: Y" (monitor web del PC, comando 't' = tara)
// - BLE: notificación con la lectura cruda para la app Android
const int PIN_OUT = 4; // OUT (DOUT) del sensor
const int PIN_SCK = 5; // SCK del sensor

// UUIDs BLE (deben coincidir con la app)
static const BLEUUID UUID_SERVICIO("8f1d0001-6c2b-4d3e-9a51-6a0f2e7b1c01");
static const BLEUUID UUID_LECTURA("8f1d0002-6c2b-4d3e-9a51-6a0f2e7b1c01"); // notify: int32 crudo + uint16 secuencia
static const BLEUUID UUID_COMANDO("8f1d0003-6c2b-4d3e-9a51-6a0f2e7b1c01"); // write: 't' = tara del USB

long tara = 0;
bool timeoutError = false;

BLECharacteristic chLectura;
BLECharacteristic chComando;
volatile bool taraPendiente = false;
uint16_t secuencia = 0;

long leerHX710B() {
  timeoutError = false;
  // Esperar a que OUT baje a LOW (dato listo)
  unsigned long t0 = millis();
  while (digitalRead(PIN_OUT) == HIGH) {
    if (millis() - t0 > 500) {
      timeoutError = true; // mal contacto / sin alimentación
      return 0;
    }
  }

  long valor = 0;
  for (int i = 0; i < 24; i++) {
    digitalWrite(PIN_SCK, HIGH);
    delayMicroseconds(1);
    valor = (valor << 1) | digitalRead(PIN_OUT);
    digitalWrite(PIN_SCK, LOW);
    delayMicroseconds(1);
  }

  // Pulso 25: entrada diferencial
  digitalWrite(PIN_SCK, HIGH);
  delayMicroseconds(1);
  digitalWrite(PIN_SCK, LOW);
  delayMicroseconds(1);

  // Extensión de signo de 24 a 32 bits
  if (valor & 0x800000) {
    valor |= 0xFF000000;
  }
  return valor;
}

// Tara: promedio de 10 muestras sin presión
void hacerTara() {
  long suma = 0;
  int n = 0;
  for (int i = 0; i < 10; i++) {
    long v = leerHX710B();
    if (!timeoutError) { suma += v; n++; }
    delay(30);
  }
  if (n > 0) tara = suma / n;
  Serial.println("TARA OK");
}

void iniciarBLE() {
  if (!BLE.begin("PresostatoAI")) {
    Serial.println("BLE: fallo al iniciar");
    return;
  }
  BLEServer servidor = BLE.createServer();
  servidor.onDisconnect([](BLEServer, const BLEConnInfo &, uint8_t) {
    BLE.startAdvertising(); // volver a ser visible para el móvil
  });

  BLEService servicio = servidor.createService(UUID_SERVICIO);
  chLectura = servicio.createCharacteristic(UUID_LECTURA, BLEProperty::Read | BLEProperty::Notify,
                                            BLEPermission::ReadOpen);
  chComando = servicio.createCharacteristic(UUID_COMANDO, BLEProperty::Write | BLEProperty::WriteNR,
                                            BLEPermission::WriteOpen);
  chComando.onWrite([](BLECharacteristic c, const BLEConnInfo &) {
    String v = c.getStringValue();
    if (v.length() && v[0] == 't') taraPendiente = true; // se hace en loop(), no en la tarea BLE
  });

  servidor.start();
  BLEAdvertising adv = BLE.getAdvertising();
  adv.addServiceUUID(UUID_SERVICIO);
  adv.start();
}

void setup() {
  Serial.begin(115200);
  pinMode(PIN_OUT, INPUT);
  pinMode(PIN_SCK, OUTPUT);
  digitalWrite(PIN_SCK, LOW);

  iniciarBLE();
  delay(1000);
  hacerTara();
}

void loop() {
  // Comando 't' por el puerto serie: rehacer la tara
  while (Serial.available()) {
    if (Serial.read() == 't') hacerTara();
  }
  if (taraPendiente) { taraPendiente = false; hacerTara(); }

  long lectura = leerHX710B();
  if (timeoutError) {
    Serial.println("TIMEOUT: OUT no baja. Revisa cableado OUT/SCK y 3V3/GND.");
    return;
  }

  Serial.print("Crudo: ");
  Serial.print(lectura);
  Serial.print(" | Delta: ");
  Serial.println(lectura - tara);

  if (chLectura && chLectura.getSubscribedCount() > 0) {
    uint8_t paquete[6];
    int32_t v = (int32_t)lectura;
    memcpy(paquete, &v, 4);          // little-endian
    memcpy(paquete + 4, &secuencia, 2);
    secuencia++;
    chLectura.setValue(paquete, sizeof(paquete));
    chLectura.notify();
  }

  delay(40); // ~20 lecturas por segundo
}
