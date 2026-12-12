# MouthfillAI

Sistema de medición de presión para entrenar el **mouthfill a presión constante** (apnea): sensor de presión en una ESP32-C6, app Android por Bluetooth y monitor web para PC.

## Hardware
| Módulo | ESP32-C6 SuperMini |
|---|---|
| HX710B (presión) OUT | GPIO4 |
| HX710B (presión) SCK | GPIO5 |
| MAX30102 (pulso/SpO₂) SDA | GPIO3 (cables cruzados en este montaje) |
| MAX30102 (pulso/SpO₂) SCL | GPIO2 |
| Alimentación de los módulos | 3V3 (nunca 5 V) |

## Contenido
- `src/` — firmware (PlatformIO, plataforma pioarduino). Entornos: `esp32-c6` (producción), `diag` (HX710B), `i2c` (escáner I2C).
- `monitor/index.html` — monitor web (Web Serial, Edge/Chrome).
- `android/` — app Android (Kotlin + Compose, BLE). Compilar con `gradlew assembleDebug`.
- `CHANGELOG.md` — historial de cambios (versión AAAA.MM.DD.n).

## Firmware
```
pio run -e esp32-c6 -t upload
```
