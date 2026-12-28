# Brújula MCP

Brújula Android con el diseño grafito de la familia (esfera que gira, grados grandes, alineación en 3D, giro para deporte, barómetro y
coordenadas). La meta del proyecto es que una IA (Claude, ChatGPT…) pueda **leer el rumbo y la ubicación** del teléfono
por MCP, igual que Stone, Luma, Calculadora y Notas.

## Estado (1.2.0)

> **Desde 0.8.1 hay que desinstalar una vez:** la clave de firma cambió; los ajustes y lugares guardados se pierden.

- Lectura grande: grados, punto cardinal corto (N, NE, ONO…) y nombre completo (8 o 16 puntos).
- Esfera dibujada a mano: marcas cada 2°, números cada 30°, N (con triángulo de color), E, S, O y la línea fija arriba.
- **Toca la esfera para fijar el rumbo:** un arco de color y «Te pasaste 15° a la derecha» muestran cuánto te desvías; otro toque lo suelta.
- **Alineación** (tarjeta o desliza): tu teléfono como un objeto blanco en 3D sobre la rosa de los vientos; encájalo en el
  contorno, plano y en el rumbo fijado. Dice cuánto girar, hacia dónde y qué borde levantar. También se ve en la esfera.
- **Giro**, para deporte: número enorme con los grados girados, vueltas, objetivo (45/90/180/360/libre), series, vibración y
  sonido opcional. Se mide sin magnetómetro si el teléfono puede. Es una ayuda, no un instrumento certificado.
- **Geología:** apoya la espalda del teléfono en la roca y mantén pulsado; da rumbo, buzamiento y hacia dónde buza, con su error
  y sus avisos (hierro cerca, se movió, sin norte…). Promedia varias medidas de la misma cara, lleva el norte con el giroscopio
  cuando la roca desvía la brújula, mira la textura de una foto y guarda un registro que se exporta a CSV, GeoJSON y estereograma.
  Solo en teléfonos ARM. Su motor, escrito en Rust, va **compilado** (`android/app/libs/geologia.aar`); su código fuente es privado.
- **Rumbo sin retraso al girar** y firme en reposo, con el teléfono plano o de pie.
- **Presión atmosférica** en hPa y altitud estimada con la fórmula barométrica estándar; si no hay barómetro, lo dice.
- Latitud y longitud en grados, minutos y segundos, si permites la ubicación (opcional; GPS de Android, sin servicios de
  Google). Si la ubicación del teléfono está apagada, «Activar ubicación» abre sus ajustes. Solo coordenadas: el nombre
  de la ciudad necesitaría internet (ver ROADMAP).
- Norte verdadero con el modelo magnético del teléfono, «Ubicación sin internet», Mis lugares y mapa de nodos.
- «Calibrar la Brújula» aparece sola cuando la precisión baja; al terminar, aviso «Brújula calibrada» y vibración.
- Ajustes: Rumbos, «Vibrar cada 30°» (apagado), Calibrar y los de la familia (Temas, Idioma, Conexión IPC con Gateway Hub…).
- Disposición lado a lado en horizontal y en pantallas de 600 dp o más.
- **Conexión IPC con Gateway Hub** (solo lectura; tu ubicación y las coordenadas de tus lugares y medidas salen solo si lo confirmas dentro de Brújula, 10 minutos cada vez): `compass_heading`, `compass_location`, `compass_points`,
  `compass_route`, `compass_deviation`, `compass_level`, `compass_pressure`, `compass_turn`, `compass_rocks` y `compass_rock`.
- Sin permiso de internet; sin anuncios, telemetría ni copias en la nube. Licencia Apache 2.0 (`LICENSE`).

APK: [`android/Brujula-1.2.0.apk`](android/Brujula-1.2.0.apk) (`com.zirakusa.brujula`, firmado como Stone y Gateway Hub).

## Compilar y probar

```bash
cd android
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

## Siguiente

Ver [`ROADMAP.md`](ROADMAP.md).
