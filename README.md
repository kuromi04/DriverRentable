<p align="center">
  <img src="docs/logo.svg" alt="DriverRentable Logo" width="96" />
</p>

<h1 align="center">DriverRentable Colombia</h1>

<p align="center">
  <strong>Semáforo flotante de rentabilidad en tiempo real para conductores de DiDi, Uber e inDrive en Colombia (COP).</strong><br>
  <em>Calcula tu ganancia neta por kilómetro y por hora al instante, descontando gasolina automáticamente.</em>
</p>

<p align="center">
  <a href="https://github.com/kuromi04/DriverRentable/releases/latest"><img src="https://img.shields.io/badge/Version-v1.0.3-10b981?style=for-the-badge&logo=android" alt="Version v1.0.3" /></a>
  <a href="https://kuromi04.github.io/DriverRentable/"><img src="https://img.shields.io/badge/Website-GitHub%20Pages-06b6d4?style=for-the-badge&logo=googlechrome" alt="Website" /></a>
  <a href="https://github.com/kuromi04/DriverRentable"><img src="https://img.shields.io/badge/Platform-Android%207%2B-3b82f6?style=for-the-badge&logo=android" alt="Android 7+" /></a>
  <a href="https://github.com/kuromi04"><img src="https://img.shields.io/badge/Author-kuromi04-f59e0b?style=for-the-badge&logo=github" alt="Author kuromi04" /></a>
</p>

<p align="center">
  <a href="https://kuromi04.github.io/DriverRentable/">🌐 Página Oficial</a> ·
  <a href="https://github.com/kuromi04/DriverRentable/releases/latest">⬇️ Descargar APK</a> ·
  <a href="#-novedades-v103">✨ Novedades v1.0.3</a> ·
  <a href="#-cuándo-es-rentable-un-viaje">🧮 Fórmulas</a>
</p>

---

## 📌 ¿Qué es DriverRentable?

**DriverRentable Colombia** es una herramienta Android pensada para conductores de **DiDi**, **Uber** e **inDrive** que necesitan decidir en segundos si un viaje realmente deja ganancia.

Mediante el servicio de accesibilidad (con respaldo de **Google ML Kit OCR** en Android 11+), detecta la tarifa, la distancia de recogida, el recorrido total y el tiempo estimado, descuenta el costo de gasolina según el rendimiento de tu vehículo y muestra una tarjeta flotante clara:

- 🟢 **ACEPTAR** — El viaje cumple tus metas de `$/km`, `$/hora`, recogida máxima y zona.
- 🔴 **RECHAZAR** — El viaje no es rentable o está fuera de tus parámetros.

---

## ✨ Novedades `v1.0.3` (Verificación Formal TLA+)

- **Cero semáforos fantasma al detener lectura:** Los callbacks asíncronos de Google ML Kit (`TripAccessibilityService` y `ScreenCaptureService`) ahora revalidan el estado activo antes de dibujar el overlay.
- **Reevaluación inmediata al cambiar de perfil o tras auto-ocultarse:** La caché `lastSignature` ahora incluye tus metas activas y el estado de visibilidad (`overlay.isVisible`), actualizando `ACEPTAR/RECHAZAR` al instante cuando cambias entre *Económico*, *Estándar* o *Exigente*.
- **Aislamiento exacto de tarjetas en listas de inDrive:** Evita que una oferta tome por error las distancias del encabezado de la siguiente tarjeta en listas múltiples.
- **Protección de recogida máxima en tarjetas de 1 distancia:** Detecta indicadores explícitos de recogida (`"a X km de ti"`, `"recogida"`, `"punto de encuentro"`) para no aprobar recogidas lejanas.

### Novedades anteriores (`v1.0.2`)

- **Solo servicios visibles:** `AccessibilityService` ahora filtra con `isVisibleToUser`, evitando leer tarjetas ocultas o en caché de listas (como DiDi).
- **Cálculo de distancia corregido:** Se suman únicamente las 2 primeras distancias (recogida + viaje) en lugar de acumular distancias extra del texto.
- **Duración acotada:** Limita la lectura de minutos por oferta para evitar inflar o distorsionar `$/hora`.
- **Bloqueo reforzado de premios:** Ignora tarjetas promocionales (`+$...`, `"zona válida"`, `"por renta"`).

---

## 🧮 ¿Cuándo es rentable un viaje?

```text
Costo Gasolina = (Distancia Total km / km por galón) × Precio del galón
Tarifa Neta    = max(0, Tarifa - Costo Gasolina)
Neto por km    = Tarifa Neta / Distancia Total km
Neto por hora  = Tarifa Neta / (Duración Total min / 60)
```

Con los valores por defecto en **COP**:
| Parámetro | Valor por defecto |
|---|---|
| Mínimo neto por km | **$1.500 / km** |
| Mínimo neto por hora | **$25.000 / h** |
| Recogida máxima | **3,0 km** |
| Rendimiento | **45 km / galón** |
| Precio gasolina | **$15.800 / galón** |

Un viaje solo aparece en **🟢 ACEPTAR** cuando cumple **todas** las condiciones al mismo tiempo (zona permitida + `$/km` + `$/h` + recogida máxima).

---

## 🛠️ Stack Técnico

- **Lenguaje:** Kotlin
- **Interfaz:** Material 3 (Dark Midnight & Emerald)
- **Lectura de pantalla:** `AccessibilityService` + Google ML Kit Text Recognition
- **Superposición:** `SYSTEM_ALERT_WINDOW`
- **Actualizaciones:** Verificador integrado con `docs/version.json`

---

## 👤 Créditos

Desarrollado con ❤️ por **[kuromi04](https://github.com/kuromi04)**.

- **Repositorio:** [github.com/kuromi04/DriverRentable](https://github.com/kuromi04/DriverRentable)
- **Landing Page:** [kuromi04.github.io/DriverRentable](https://kuromi04.github.io/DriverRentable/)
