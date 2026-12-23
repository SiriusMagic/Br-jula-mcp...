# Arquitectura de la Brújula

Carpeta = package (`android/app/src/main/java/com/zirakusa/brujula/`):

| Carpeta | Qué hay |
|---|---|
| `data/` | `Compass.kt`, reglas puras sin Android (con pruebas): `Accuracy` (precisión del sensor y si pide calibrar), `Heading` y `Fix` (modelos), `Angles` (vuelta al círculo y diferencia más corta), `Directions` (nombres de 8 o 16 rumbos) y `Dms` (grados, minutos y segundos). `Geo.kt`: `Geo` (distancia, rumbo, coordenadas escritas a mano, norte verdadero), `Sun` (dónde está el sol, fórmulas de la NOAA) y `Places` (lugares guardados en texto). `Calibration.kt`: progreso del 8 (26 direcciones del campo) y si el campo es el de la Tierra.; `Nodes.kt`: `NodeMap` (los lugares guardados como nodos en metros al este y al norte del centro, la ruta tramo a tramo, la escala y `find` por número o nombre sin tildes). `Instruments.kt`: `Deviation` (desviación con signo respecto al rumbo fijado, cruzando el norte por el camino corto), `Tilt` (inclinación: cabeceo, alabeo, de canto), `Barometer` (altitud con la fórmula barométrica estándar), `TickDetector` (un tic cada 30° sin repetir en el borde) y `ScreenShape` (disposición ancha). `Motion.kt`: el movimiento, siempre por tiempo y no por lectura: `HeadingFilter` (firme en reposo, sin retraso al girar; da también la velocidad), `HeadingGlide` y `TiltGlide` (lo que se dibuja en cada fotograma), `HeadingAxis` (rumbo plano o de pie, mezclados según la inclinación entre 40° y 55°), `BodyTurn` (para «Giro»: lo girado alrededor de la vertical desde la primera postura, sin contar inclinaciones) y `VectorFilter`. `Alignment.kt`: `Alignment` y `AlignmentTracker` (cuánto girar por el lado corto, qué borde levantar, encajar con histéresis). `Scene.kt`: el 3D de «Alineación» en matemáticas puras (`Vec3`, `Pose` del teléfono, `Eye` con la perspectiva y `Scene` con el anillo y el objeto). `Turn.kt`: `TurnCounter` (giro sin límite, objetivo, series, pausa) y `TurnState`. |
| `sensors/` | `CompassSensor` (vector de rotación, o acelerómetro + magnetómetro si no hay; a unas 50 lecturas por segundo; gira con la pantalla; la precisión sale del magnetómetro; también da la inclinación `Tilt`: la del vector de rotación, o solo la del acelerómetro si no lo hay, así funciona sin magnetómetro), `TurnSensor` (vector de rotación SIN magnetómetro, para «Giro»; solo escucha mientras se cuenta un giro), `Buzzer` (vibración y pitido de «Giro»), `BarometerSensor` (sensor de presión, si lo hay; sin permiso) y `LocationWatcher` (`LocationManager` de Android, sin Google Play services; GPS primero, que no necesita internet; satélites con `GnssStatus`; altitud). Solo escuchan mientras alguien los usa. |
| `ui/` | `CompassState` (único dueño de lo que se ve: rumbo, rumbo fijado, inclinación, alineación, giro, presión, precisión, posición, página y Ajustes; `drawnHeading` y `drawnTilt` cambian en cada fotograma y solo se leen dentro de un Canvas, así girar no recompone la pantalla; abre y cierra «Calibrar» solo y pide las vibraciones `Feedback`) y `BrujulaApp` (una página a la vez). |
| `ui/screens/` | `CompassPager` (barra de arriba y dos páginas al deslizar: brújula y «Alineación»; aviso «Brújula calibrada»; `FrameLoop`, que mueve el dibujo y se duerme cuando nada cambia), `CompassScreen` (lectura grande, esfera, norte usado, «Ir a», presión y coordenadas; disposición alta o ancha), `DialParts` (lectura grande, esfera que se fija al tocar, el objeto blanco en el centro, pie con la desviación, línea de presión), `ToolCards` (tarjetas que abren «Alineación» y «Giro»), `AlignmentScreen` (qué falta, grados de inclinación, fijar el rumbo; Atrás vuelve a la brújula), `AlignmentScene` (anillo, contorno y flecha de giro), `SceneDraw` (el objeto blanco en 3D y su sombra), `TurnScreen` y `TurnRun` («Giro»: elegir, y el número enorme mientras se cuenta), `LocationScreen` («Ubicación sin internet»: posición, satélites, norte verdadero y sol) `PlacesCard` (Mis lugares, «Ir», escribir coordenadas, «Mapa») y `NodeMapScreen` (el mapa de nodos con Canvas y la ruta tramo a tramo), `Dial` (la esfera dibujada con Canvas, con el arco de desviación), `CalibrationScreen` (el 8 verde animado), `SettingsScreen` (Ajustes) («Conexión IPC con Gateway Hub», copia de la de Notas) y `Chrome` (botones redondos, título, selector y filas). Solo pintan y avisan. |
| `ui/theme/` | `Theme` (`ThemeMode` Sistema/Claro/Oscuro, negro puro AMOLED, `Accent` y `CompassColors`, que todas las pantallas leen). |
| `mcp/` | Herramientas para Arka por IPC firmado (`HubLinkProvider` sobre `familia` › hub, `FAMILIA.md` §3; `McpMode` las responde): `Tokens` (el de Arka, siempre solo lectura, cifrados con), `CompassTools` (`compass_heading`, `compass_location`, `compass_points`, `compass_route`, `compass_deviation`, `compass_level`, `compass_pressure` y `compass_turn`; leen de la interfaz `CompassData`, así las pruebas usan una falsa), `McpHandler` (JSON-RPC, tokens, límites), `McpMode` (estado e interruptores; `LiveCompass` da los sensores reales) y `HubLinkProvider` (enlace para Gateway Hub con firma). |
| `BrujulaApplication.kt` | Un solo sensor de rumbo, un barómetro, una sola ubicación y una sola cuenta de «Giro» para la pantalla y las herramientas de Arka. |
| `MainActivity.kt` | Conecta los sensores con `CompassState` mientras la pantalla se ve, pide la ubicación solo si el usuario toca «Mostrar mi ubicación», hace vibrar con la respuesta háptica del sistema (sin permiso; «Giro» vibra más fuerte con VIBRATE, que Android concede sin preguntar), pone «Giro» en pausa y apaga su sensor al salir de la vista, abre los ajustes de ubicación con «Activar ubicación» y prepara las herramientas para Arka (`McpMode`). |

Reglas:
- Texto visible en `res/values/strings.xml` (español) y `values-en`. Los nombres en español que salen por MCP están en
  `Directions`.
- Colores siempre de `CompassColors` (nunca fijos en una pantalla), para que el tema llegue a todo.
- Archivos de pantalla de unas 150 líneas como mucho; si crece, se divide.
- La pantalla muestra el norte verdadero cuando hay posición (declinación de `GeomagneticField`, el modelo magnético del
  propio Android, sin internet); si no, el magnético. `compass_heading` da los dos.
- Sin permiso de internet: las herramientas llegan a Arka por IPC firmado (`familia` › hub).
- El rumbo fijado se guarda en grados magnéticos (`ajustes` › `locked`): la desviación es la misma desde cualquier norte y `compass_deviation` lo lee de ahí.
- `assets/familia/` sustituye la privacidad y las licencias genéricas de la familia por las de Brújula.

## Quién hace cada cosa (1.1.1)
- **La IA propone, la persona hace.** La herramienta guarda una petición congelada (`data/Requests.kt`) y `AskNotes` avisa sin
  botones ni datos; `AskDesk` la enseña entera y la hace una vez, solo si sigue siendo la que se conoce. La respuesta lleva
  `needs_confirmation: true, done: false`.
- **`MainActivity.handle`** es la única entrada de órdenes: solo muestra algo e ignora las repetidas desde recientes.
- **Ubicación:** `data/Values.kt` › `LocationPass` guarda cuándo dijiste que sí; vale 10 minutos y atrasar el reloj no lo alarga.
  Sin él, `compass_location` y `compass_route` desde aquí piden permiso, y `compass_points` da nombres y distancias entre puntos
  sin coordenadas (`location_hidden: true`).
- **Nombres:** pasan por `Secrets` al salir, y se buscan ya tapados para que no se puedan adivinar.

## Ajustes compartidos (módulo `familia/`)
`android/familia` trae los Ajustes que toda la familia copia de Stone: Temas y personalización (`LookPage`: vista previa,
tema, acento con «Mío», tamaño de letra, icono), Pantalla inmersiva, Idioma, Conexión IPC con Gateway Hub, Opiniones y sugerencias (con
«Agitar para reportar» y captura) y «Sobre Brújula». El tema de la app lo envuelve con `FamiliaHost` y le pasa sus colores;
Ajustes pinta `FamiliaSettingsRows` y abre `FamiliaPageScreen`. **No se edita aquí**: el original vive en Inicio
(`laucher-mcp/android/familia`) y se copia con `python3 tools/sync_familia.py`. Sus pruebas corren con
`:app:testDebugUnitTest`.
