# Changelog — MouthfillAI

Formato de versión: **AAAA.MM.DD.n**

- **AAAA.MM.DD** es la fecha (año, mes, día).
- **n** es el número de cambio de ese día (1, 2, 3…).

Lo más reciente va arriba.

## 2026.12.12.7
- **SpO₂ ya no arranca con valores bajos (83 → 99)**: el cálculo se daba por válido a los 10 s, antes de que los filtros y el dedo se asentaran. Ahora el firmware espera 16 s con el dedo puesto antes de publicar la saturación.

## 2026.12.12.6
- **Pulso en el resumen**: la gráfica de sesión incluye una línea fina rosa con tu pulso durante la sesión (si el sensor está puesto).

## 2026.12.12.5
- **Resumen de sesión visual**: al terminar se ve la gráfica de toda la sesión (zona sombreada, línea verde/ámbar/roja según estés en zona, bajo o alto, y tramos grises discontinuos donde no puntúa: recarga y gracia) y una barra de tiempo con el reparto bajo / en zona / alto, con símbolos ▼ ● ▲ además del color.
- Arco del manómetro más grueso para leer el estado de un vistazo.

## 2026.12.12.4
- **Corregidos los micropicos de presión** (con el otovent sin usar). Con el sensor de pulso activo, el 4,5 % de las lecturas del HX710B salían corruptas (de +0,07 a +84 mbar): otra tarea interrumpía su lectura a mano. Ahora esa lectura se hace sin interrupciones (~100 µs) y se descartan las lecturas en los topes del conversor. Medido: 0 lecturas corruptas en 45 s, ruido de 0,0008 mbar y 10,6 lecturas por segundo (antes 8,4).
- **Pulso corregido**: el MAX30102 estaba configurado a 400 muestras/s en vez de 100, por lo que los filtros fallaban y el pulso salía irregular. Ahora va a 100, y el latido se detecta en la caída brusca de la señal (intervalos regulares). Verificado frente a un Garmin: 60-66 lpm frente a 65.
- El pulso y el SpO₂ solo se dan por válidos con contacto firme del dedo (IR > 50.000), latidos regulares y, para el SpO₂, 10 s de estabilización; así no salen valores absurdos con el dedo flojo.
- **Suavizado configurable** del pulso y el SpO₂ (de 1 a 20 s) en Ajustes → Pulso y SpO₂.
- Pulso y SpO₂ en las esquinas del dial con el valor arriba y el símbolo (corazón o gota) debajo.

## 2026.12.12.3
- El **corazón parpadea en cada latido** detectado: la placa avisa de cada pulso (contador de latidos en la característica BLE) y la app anima el corazón.
- **Pulso y SpO₂ dentro del dial**: el corazón con su valor a la izquierda del 20 y la gota con el SpO₂ a la derecha del 30, en lugar de la fila que ocupaba sitio aparte. Se adaptan al tamaño del dial (compacto en sesión, grande a pantalla completa).
- El modo demo simula también los latidos.

## 2026.12.12.2
- La app pasa a llamarse **MouthfillAI** (nombre del icono y de la cabecera) y muestra su **versión** en la cabecera de Entrenar y en Ajustes.
- **Pulso y SpO₂ en la pantalla principal**: fila con los dos valores, visible en reposo y durante la sesión; avisa "pon el dedo" cuando no hay dedo.
- Firmware: lectura del **MAX30102** en una tarea aparte (100 muestras/s): detección de dedo, pulso por picos con mediana de intervalos y ratio R para el SpO₂. Los datos viajan por una característica BLE nueva (`8f1d0004`, cada 0,5 s).
- La app calcula el SpO₂ a partir de R y lo promedia unos 4 s. En **Ajustes → Pulso y SpO₂** hay calibración contra un oxímetro de referencia (ajuste en puntos de %) y botón para restablecerla.
- Firmware: orden serie `v` que vuelca la señal del MAX30102 (para diagnóstico del pulso).
- El modo demo simula pulso y SpO₂.
- Pendiente: probar y ajustar la detección del pulso con un dedo real.

## 2026.12.12.1
Primera subida a GitHub. Reúne el trabajo del día:
- **Sensor MAX30102** (pulso y oxímetro) conectado por I2C y comprobado (dirección 0x57, PartID 0x15). Los cables SDA y SCL están físicamente cruzados: el firmware usa SDA=GPIO3 y SCL=GPIO2. Entorno `i2c` (`src/i2cscan.cpp`) para escanear el bus.
- **Pantalla principal:** durante la sesión se ven a la vez el dial, la tarjeta de fase (compacta) y la gráfica, sin desplazarse. **Doble toque** en el dial o en la gráfica los pone a pantalla completa; otro doble toque vuelve. Botones Empezar / Terminar / Nuevo entrenamiento fijos sobre la barra de navegación.
- Nuevo modo **Visor**: sin sesión ni cuenta atrás, solo se sopla y se ve el valor, con el máximo alcanzado y botón Tara / Reiniciar máx.
- Modo **Descenso** con zona constante (la válvula del circuito simula la compresión) y aviso de **recarga del mouthfill** a una profundidad configurable (por defecto 12 m): cuenta atrás 3-2-1, pitido y vibración; esos segundos no puntúan.
- Pantalla Calibrar: tarjeta **Válvula de simulación (aguja SMC)**, que mide la fuga con la válvula como única fuga y dice si está demasiado abierta, demasiado cerrada o correcta (ley de Boyle desde la profundidad de recarga hasta el fondo).
- Rediseño completo de la interfaz: manómetro circular con zona ideal, gráfica en vivo, tarjetas con relieve, barra de navegación flotante y fondo que refleja el estado de la presión.
- Firmware con **Bluetooth (BLE)**: la placa aparece como "PresostatoAI" y envía las lecturas por notificaciones; tara remota.
- Primera **app Android** (Kotlin + Compose): Entrenar (modos Serie y Libre), Calibrar (Delta ↔ mbar), Historial, Ajustes, modo demo, vibración y sonido al salir de zona.
- Monitor web para PC (`monitor/index.html`, Web Serial): lectura en tiempo real en delta y mbar, media de N lecturas, calibración con un valor de referencia, máximo, tara, gráfica y exportación CSV. Calibración inicial: 25 mbar = 1,8 millones de cuentas.

## 2026.12.11.1
- Primer firmware para **ESP32-C6 SuperMini + HX710B** (PlatformIO / pioarduino): lectura de presión por GPIO4 (OUT) y GPIO5 (SCK), unas 11 lecturas por segundo, tara por puerto serie.
- Firmware de diagnóstico del HX710B (entorno `diag`).
