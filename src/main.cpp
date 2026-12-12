#include <Arduino.h>
#include <BLE.h>
#include <Wire.h>

// PresostatoAI · HX710B + ESP32-C6 SuperMini
// - USB serie: "Crudo: X | Delta: Y" (monitor web del PC, comando 't' = tara)
// - BLE: notificación con la lectura cruda para la app Android
// - MAX30102 (pulso + SpO2) por I2C, leído en una tarea aparte; resultado por BLE
const int PIN_OUT = 4; // OUT (DOUT) del sensor
const int PIN_SCK = 5; // SCK del sensor
const int PIN_SDA = 3; // MAX30102: cables físicamente cruzados (SDA del sensor en GPIO3)
const int PIN_SCL = 2; // MAX30102: SCL del sensor en GPIO2

// UUIDs BLE (deben coincidir con la app)
static const BLEUUID UUID_SERVICIO("8f1d0001-6c2b-4d3e-9a51-6a0f2e7b1c01");
static const BLEUUID UUID_LECTURA("8f1d0002-6c2b-4d3e-9a51-6a0f2e7b1c01"); // notify: int32 crudo + uint16 secuencia
static const BLEUUID UUID_COMANDO("8f1d0003-6c2b-4d3e-9a51-6a0f2e7b1c01"); // write: 't' = tara del USB
// notify cada 0,5 s y en cada latido: uint16 pulso (lpm) + uint16 R*1000 + uint8 flags (bit0 dedo, bit1 pulso válido, bit2 R válido) + uint8 contador de latidos
static const BLEUUID UUID_VITALES("8f1d0004-6c2b-4d3e-9a51-6a0f2e7b1c01");

long tara = 0;
bool timeoutError = false;
bool lecturaInvalida = false;   // valor en un tope del conversor (lectura corrupta)
static portMUX_TYPE muxHX = portMUX_INITIALIZER_UNLOCKED;

BLECharacteristic chLectura;
BLECharacteristic chComando;
BLECharacteristic chVitales;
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
  // Sección crítica: si otra tarea (sensor de pulso) o una interrupción corta la lectura con SCK en alto
  // más de 60 us, el HX710B se descoloca y devuelve valores corruptos. Dura ~100 us.
  portENTER_CRITICAL(&muxHX);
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
  portEXIT_CRITICAL(&muxHX);

  // Extensión de signo de 24 a 32 bits
  if (valor & 0x800000) {
    valor |= 0xFF000000;
  }
  // 0, -1 y los extremos del rango no son lecturas reales de un sensor conectado
  lecturaInvalida = (valor == 0 || valor == -1 || valor == 0x7FFFFF || valor == -8388608);
  return valor;
}

// Tara: promedio de 10 muestras sin presión
void hacerTara() {
  long suma = 0;
  int n = 0;
  for (int i = 0; i < 10; i++) {
    long v = leerHX710B();
    if (!timeoutError && !lecturaInvalida) { suma += v; n++; }
    delay(30);
  }
  if (n > 0) tara = suma / n;
  Serial.println("TARA OK");
}

// ---------------- MAX30102: pulso y SpO2 ----------------
static const uint8_t MAX_ADDR = 0x57;
struct Vitales {
  volatile bool ok = false;        // sensor detectado
  volatile bool dedo = false;
  volatile bool hrValido = false;
  volatile bool rValido = false;
  volatile uint16_t hr = 0;        // lpm
  volatile uint16_t r1000 = 0;     // R = (AC/DC rojo)/(AC/DC IR) * 1000
  volatile uint32_t ir = 0, rojo = 0;
  volatile uint8_t latidos = 0;    // contador de latidos detectados (la app parpadea el corazón al cambiar)
} vit;
volatile bool vitVerboso = false;   // orden serie "v": vuelca la señal del MAX30102 para diagnóstico

static void maxEscribir(uint8_t reg, uint8_t v) {
  Wire.beginTransmission(MAX_ADDR);
  Wire.write(reg);
  Wire.write(v);
  Wire.endTransmission();
}

static int maxLeer(uint8_t reg) {
  Wire.beginTransmission(MAX_ADDR);
  Wire.write(reg);
  if (Wire.endTransmission(false) != 0) return -1;
  if (Wire.requestFrom((int)MAX_ADDR, 1) != 1) return -1;
  return Wire.read();
}

static bool maxIniciar() {
  Wire.begin(PIN_SDA, PIN_SCL, 400000);
  if (maxLeer(0xFF) != 0x15) return false;   // Part ID del MAX30102
  maxEscribir(0x09, 0x40);                   // reset
  delay(100);
  maxEscribir(0x02, 0x00);                   // sin interrupciones
  maxEscribir(0x03, 0x00);
  maxEscribir(0x04, 0x00);                   // punteros FIFO a cero
  maxEscribir(0x05, 0x00);
  maxEscribir(0x06, 0x00);
  maxEscribir(0x08, 0x10);                   // sin promediado, rollover activado
  maxEscribir(0x09, 0x03);                   // modo SpO2 (rojo + infrarrojo)
  maxEscribir(0x0A, 0x27);                   // rango 4096 nA, 100 muestras/s (SR=001), 411 us (18 bits)
  maxEscribir(0x0C, 0x24);                   // corriente LED rojo (~7 mA)
  maxEscribir(0x0D, 0x24);                   // corriente LED infrarrojo (~7 mA)
  return true;
}

// Procesa una muestra (100 Hz): detección de dedo, pulso y R para SpO2.
// La señal reflejada es una caída brusca (sístole) seguida de una subida lenta: el latido se detecta
// en la caída más rápida, que da intervalos mucho más regulares que buscar el máximo.
static void maxProcesar(uint32_t rojo, uint32_t ir) {
  static float dcR = 0, dcI = 0, acR = 0, acI = 0, rmsR2 = 0, rmsI2 = 0, envD = 0;
  static float hist[4] = {0, 0, 0, 0};          // últimas señales IR filtradas (para la pendiente)
  static float d1 = 0, d2 = 0;
  static uint32_t tm = 0;                       // tiempo por conteo de muestras: 10 ms por muestra a 100 Hz
  static uint32_t tUltPico = 0, tDedo = 0;
  static bool dedoPrev = false;
  static uint16_t inter[7];
  static int nInter = 0, idx = 0;

  tm += 10;
  vit.ir = ir;
  vit.rojo = rojo;
  if (vitVerboso) Serial.printf("W,%lu,%lu,%lu\n", (unsigned long)millis(), (unsigned long)ir, (unsigned long)rojo);
  bool dedo = ir > 50000;         // contacto firme: con el dedo bien puesto el IR ronda 100000; sin dedo < 5000
  if (!dedo) {
    dedoPrev = false;
    vit.dedo = false; vit.hrValido = false; vit.rValido = false;
    vit.hr = 0; vit.r1000 = 0;
    nInter = 0; idx = 0; tUltPico = 0; envD = 0;
    return;
  }
  if (!dedoPrev) {                // dedo recién puesto: reiniciar filtros
    dcI = ir; dcR = rojo; acI = acR = 0; rmsI2 = rmsR2 = 0; envD = 0; d1 = d2 = 0;
    for (int i = 0; i < 4; i++) hist[i] = 0;
    tDedo = tm; nInter = 0; idx = 0; tUltPico = 0;
    dedoPrev = true;
  }
  vit.dedo = true;

  dcI += 0.01f * (ir - dcI);
  dcR += 0.01f * (rojo - dcR);
  acI += 0.25f * ((ir - dcI) - acI);      // paso banda: resta de continua + suavizado
  acR += 0.25f * ((rojo - dcR) - acR);
  rmsI2 += 0.005f * (acI * acI - rmsI2);
  rmsR2 += 0.005f * (acR * acR - rmsR2);

  // Pendiente de la señal en 3 muestras; el latido es el mínimo local de la pendiente (caída más rápida)
  hist[0] = hist[1]; hist[1] = hist[2]; hist[2] = hist[3]; hist[3] = acI;
  float d = hist[3] - hist[0];
  envD = max(-d, envD * 0.997f);
  uint32_t minInt = 350;
  if (nInter >= 3) {                       // periodo refractario adaptativo: 60 % del intervalo habitual
    uint16_t c[7];
    memcpy(c, inter, sizeof(c));
    for (int i = 1; i < nInter; i++) for (int j = i; j > 0 && c[j] < c[j - 1]; j--) { uint16_t x = c[j]; c[j] = c[j - 1]; c[j - 1] = x; }
    minInt = max<uint32_t>(350, (uint32_t)(0.6f * c[nInter / 2]));
  }
  bool pico = d1 < d2 && d1 <= d && -d1 > 0.5f * envD && envD > 0.0008f * dcI && (tUltPico == 0 || (tm - tUltPico) > minInt);
  d2 = d1; d1 = d;
  if (pico) {
    if (tUltPico != 0) {
      uint32_t dt = tm - tUltPico;
      if (dt >= 300 && dt <= 2000) {
        inter[idx] = dt; idx = (idx + 1) % 7; if (nInter < 7) nInter++;
      }
    }
    tUltPico = tm;
    vit.latidos = vit.latidos + 1;
  }
  if (nInter >= 3) {                       // pulso = mediana de los últimos intervalos
    uint16_t c[7];
    memcpy(c, inter, sizeof(c));
    for (int i = 1; i < nInter; i++) for (int j = i; j > 0 && c[j] < c[j - 1]; j--) { uint16_t x = c[j]; c[j] = c[j - 1]; c[j - 1] = x; }
    float hr = 60000.0f / c[nInter / 2];
    // Calidad: los latidos deben ser regulares (al menos 70 % de los intervalos a ±25 % de la mediana)
    int buenos = 0;
    for (int i = 0; i < nInter; i++) if (fabsf((float)c[i] - c[nInter / 2]) < 0.25f * c[nInter / 2]) buenos++;
    bool regular = nInter >= 4 && buenos * 10 >= nInter * 7;
    vit.hr = (uint16_t)hr;
    vit.hrValido = regular && hr >= 30 && hr <= 220 && (tm - tUltPico) < 3000;
  } else {
    vit.hrValido = false;
  }

  // R para SpO2 (válida tras 16 s con dedo (los filtros de RMS y el asentamiento del dedo tardan en estabilizarse) y con perfusión suficiente)
  float perf = sqrtf(rmsI2) / dcI;
  if ((tm - tDedo) > 16000 && perf > 0.0005f && dcR > 0 && vit.hrValido) {   // solo con señal periódica fiable
    float r = (sqrtf(rmsR2) / dcR) / perf;
    vit.r1000 = (uint16_t)constrain(r * 1000.0f, 0.0f, 5000.0f);
    vit.rValido = true;
  } else {
    vit.rValido = false;
  }
}

static void maxTarea(void *) {
  for (;;) {
    int wr = maxLeer(0x04), rd = maxLeer(0x06);
    if (wr >= 0 && rd >= 0) {
      int n = (wr - rd) & 0x1F;
      while (n > 0) {
        int k = min(n, 5);
        Wire.beginTransmission(MAX_ADDR);
        Wire.write(0x07);
        if (Wire.endTransmission(false) != 0) break;
        if (Wire.requestFrom((int)MAX_ADDR, k * 6) != k * 6) break;
        for (int i = 0; i < k; i++) {
          uint8_t b[6];                   // el orden de lectura importa: byte a byte
          for (int j = 0; j < 6; j++) b[j] = Wire.read();
          uint32_t rojo = ((uint32_t)b[0] << 16) | ((uint32_t)b[1] << 8) | b[2];
          uint32_t ir = ((uint32_t)b[3] << 16) | ((uint32_t)b[4] << 8) | b[5];
          maxProcesar(rojo & 0x3FFFF, ir & 0x3FFFF);
        }
        n -= k;
      }
    }
    vTaskDelay(pdMS_TO_TICKS(20));
  }
}

static void enviarVitales() {
  static uint32_t ultimo = 0;
  static uint8_t latidosEnviados = 0;
  uint32_t ahora = millis();
  uint8_t lat = vit.latidos;
  bool latido = lat != latidosEnviados;       // latido nuevo: avisar enseguida
  if (!latido && ahora - ultimo < 500) return;
  ultimo = ahora;
  latidosEnviados = lat;
  if (!vit.ok) return;
  if (chVitales && chVitales.getSubscribedCount() > 0) {
    uint16_t hr = vit.hrValido ? vit.hr : 0;
    uint16_t r = vit.rValido ? vit.r1000 : 0;
    uint8_t flags = (vit.dedo ? 1 : 0) | (vit.hrValido ? 2 : 0) | (vit.rValido ? 4 : 0);
    uint8_t p[6];
    memcpy(p, &hr, 2);
    memcpy(p + 2, &r, 2);
    p[4] = flags;
    p[5] = lat;
    chVitales.setValue(p, sizeof(p));
    chVitales.notify();
  }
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
  chVitales = servicio.createCharacteristic(UUID_VITALES, BLEProperty::Read | BLEProperty::Notify,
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

  vit.ok = maxIniciar();
  Serial.println(vit.ok ? "MAX30102 OK (SDA=GPIO3, SCL=GPIO2)" : "MAX30102 no detectado");
  if (vit.ok) xTaskCreate(maxTarea, "max30102", 6144, nullptr, 1, nullptr);

  iniciarBLE();
  delay(1000);
  hacerTara();
}

void loop() {
  // Comando 't' por el puerto serie: rehacer la tara
  while (Serial.available()) {
    char c = Serial.read();
    if (c == 't') hacerTara();
    else if (c == 'v') vitVerboso = !vitVerboso;
  }
  if (taraPendiente) { taraPendiente = false; hacerTara(); }

  enviarVitales();
  if (vit.ok) {
    static uint32_t ultimoPrint = 0;
    if (millis() - ultimoPrint > 1000) {
      ultimoPrint = millis();
      Serial.printf("PULSO: IR=%lu ROJO=%lu dedo=%d hr=%u(%d) R=%.3f(%d)\n", (unsigned long)vit.ir, (unsigned long)vit.rojo,
                    vit.dedo, vit.hr, vit.hrValido, vit.r1000 / 1000.0f, vit.rValido);
    }
  }

  long lectura = leerHX710B();
  if (timeoutError) {
    Serial.println("TIMEOUT: OUT no baja. Revisa cableado OUT/SCK y 3V3/GND.");
    return;
  }

  if (lecturaInvalida) return;   // lectura corrupta: se descarta sin enviarla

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

  delay(5); // el ritmo lo marca el HX710B (10 muestras/s); este respiro deja trabajar a las otras tareas
}
