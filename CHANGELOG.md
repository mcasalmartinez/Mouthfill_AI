# Changelog — Mouthfill AI

Formato de versión: **x.y.z.n**

- **x** cambio mayor · **y** función nueva · **z** mejora o corrección dentro de una función
- **n** número de cambio del día (1, 2, 3…), para ordenar varios cambios hechos el mismo día

Cada entrada lleva la fecha (año-mes-día) y el cambio realizado. Lo más reciente va arriba.

## 0.8.0.9 — 2026-12-12
- Sensor de pulso y oxímetro **MAX30102** conectado por I2C y comprobado (dirección 0x57, PartID 0x15).
- Los cables SDA y SCL están físicamente cruzados: el firmware usa **SDA=GPIO3 y SCL=GPIO2**.
- Nuevo entorno de PlatformIO `i2c` (`src/i2cscan.cpp`): escáner I2C que detecta el sensor, su modelo y si los cables están cruzados.
- Aún no se lee el pulso ni el SpO₂ en el firmware principal ni en la app.

## 0.7.0.8 — 2026-12-12
- Pantalla principal: durante la sesión se ven a la vez el dial, la tarjeta de fase (compacta) y la gráfica, sin desplazarse.
- **Doble toque** en el dial o en la gráfica los pone a pantalla completa; otro doble toque vuelve a la vista normal.
- Los botones Empezar / Terminar / Nuevo entrenamiento quedan fijos sobre la barra de navegación.

## 0.6.0.7 — 2026-12-12
- Nuevo modo **Visor**: sin sesión ni cuenta atrás, solo se sopla y se ve el valor en tiempo real, con el máximo alcanzado y botón Tara / Reiniciar máx.

## 0.5.1.6 — 2026-12-12
- Modo Descenso rehecho: la zona de presión es **constante** (la válvula del circuito simula la compresión).
- Aviso de **recarga del mouthfill** a una profundidad configurable (por defecto 12 m, pasos de 1 m) con cuenta atrás 3-2-1, pitido y vibración; esos segundos no puntúan y después hay gracia.
- Duración de la recarga configurable (3–15 s).

## 0.5.0.5 — 2026-12-12
- Tarjeta **Válvula de simulación (aguja SMC)** en la pantalla Calibrar: mide la caída de presión con la válvula como única fuga y dice si está demasiado abierta, demasiado cerrada o correcta.
- Cálculo basado en la ley de Boyle desde la profundidad de recarga hasta el fondo: fuga objetivo en mL/s y porcentaje de aire que debe quedar al llegar al fondo.

## 0.4.0.4 — 2026-12-12
- Nuevo modo **Descenso** (simulación de bajada a 50 m): profundidad y velocidad configurables, anillo de profundidad y zona que sigue al descenso.

## 0.3.0.3 — 2026-12-12
- Rediseño completo de la interfaz: manómetro circular con zona ideal, gráfica en vivo, tarjetas con relieve, barra de navegación flotante y fondo que refleja el estado de la presión.
- Correcciones visuales encontradas en el móvil (recortes, solapes de etiquetas, "-0,1" en reposo).

## 0.2.0.2 — 2026-12-12
- Firmware con **Bluetooth (BLE)**: la placa aparece como "PresostatoAI" y envía las lecturas por notificaciones; tara remota.
- Primera **app Android** (Kotlin + Compose): Entrenar (modos Serie y Libre), Calibrar (Delta ↔ mbar), Historial, Ajustes, modo demo, vibración y sonido al salir de zona.

## 0.1.1.1 — 2026-12-12
- Monitor web para PC (`monitor/index.html`, Web Serial): lectura en tiempo real en delta y mbar, media de N lecturas, calibración con un valor de referencia, máximo, tara, gráfica y exportación CSV.
- Calibración inicial: 25 mbar = 1,8 millones de cuentas.

## 0.1.0.1 — 2026-12-11
- Primer firmware para **ESP32-C6 SuperMini + HX710B** (PlatformIO / pioarduino): lectura de presión por GPIO4 (OUT) y GPIO5 (SCK), unas 11 lecturas por segundo, tara por puerto serie.
- Firmware de diagnóstico del HX710B (entorno `diag`).
