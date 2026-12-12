// Diagnóstico HX710B: comprueba si el sensor genera "dato listo" y si responde al reloj.
#include <Arduino.h>

const int PIN_OUT = 4;
const int PIN_SCK = 5;

long leer(int us) {
  unsigned long t0 = millis();
  while (digitalRead(PIN_OUT) == HIGH) {
    if (millis() - t0 > 500) return LONG_MIN;
  }
  long v = 0;
  for (int i = 0; i < 24; i++) {
    digitalWrite(PIN_SCK, HIGH);
    delayMicroseconds(us);
    v = (v << 1) | digitalRead(PIN_OUT);
    digitalWrite(PIN_SCK, LOW);
    delayMicroseconds(us);
  }
  digitalWrite(PIN_SCK, HIGH);
  delayMicroseconds(us);
  digitalWrite(PIN_SCK, LOW);
  delayMicroseconds(us);
  if (v & 0x800000) v |= 0xFF000000;
  return v;
}

void setup() {
  Serial.begin(115200);
  pinMode(PIN_OUT, INPUT);
  pinMode(PIN_SCK, OUTPUT);
  digitalWrite(PIN_SCK, LOW);
  delay(500);
}

void loop() {
  // 1) Observar OUT sin dar reloj durante 1 s
  digitalWrite(PIN_SCK, LOW);
  unsigned long n = 0, highs = 0, falls = 0;
  int prev = digitalRead(PIN_OUT);
  unsigned long t0 = millis();
  while (millis() - t0 < 1000) {
    int s = digitalRead(PIN_OUT);
    n++;
    if (s) highs++;
    if (prev == HIGH && s == LOW) falls++;
    prev = s;
  }
  Serial.printf("OUT idle: %lu%% HIGH, flancos bajada/s: %lu, estado final: %d\n",
                highs * 100 / n, falls, prev);

  // 2) Con OUT en LOW (dato listo y sin leer), da un pulso y mira si OUT cambia
  //    El sensor debe estar en LOW tras 1 s sin reloj.
  Serial.printf("OUT antes de reloj: %d\n", digitalRead(PIN_OUT));

  // 3) Lecturas con distintos tiempos de reloj
  int tiempos[] = {1, 5, 20};
  for (int us : tiempos) {
    Serial.printf("  clk %2d us:", us);
    for (int k = 0; k < 4; k++) {
      long v = leer(us);
      if (v == LONG_MIN) Serial.print(" TIMEOUT");
      else Serial.printf(" %ld", v);
    }
    Serial.println();
  }
  // 4) ¿OUT sigue a SCK? (cortocircuito, cables cruzados o OUT al aire)
  for (int pull = 0; pull < 2; pull++) {
    pinMode(PIN_OUT, pull ? INPUT_PULLUP : INPUT);
    delay(5);
    digitalWrite(PIN_SCK, HIGH); delayMicroseconds(20);
    int conH = digitalRead(PIN_OUT);
    digitalWrite(PIN_SCK, LOW); delayMicroseconds(20);
    int conL = digitalRead(PIN_OUT);
    unsigned long hi = 0, n = 0; unsigned long t1 = millis();
    while (millis() - t1 < 300) { hi += digitalRead(PIN_OUT); n++; }
    Serial.printf("  %s: OUT con SCK=1 -> %d, con SCK=0 -> %d, idle %lu%% HIGH\n",
                  pull ? "pullup" : "sin pull", conH, conL, hi * 100 / n);
  }
  pinMode(PIN_OUT, INPUT);
  Serial.println("----");
  delay(500);
}
