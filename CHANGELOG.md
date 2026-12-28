# Brújula 1.2.0: «Geología»

> **No probado en un teléfono real.** El motor se comprobó en el ordenador con sensores simulados. Para trabajo profesional,
> compáralo primero con una brújula geológica.

**Nuevo: medir rocas** (tarjeta «Geología», bajo la esfera; solo en teléfonos ARM)
- **Medir:** apoya la espalda del teléfono en la roca y mantén pulsado hasta que vibre. Da rumbo, buzamiento, hacia dónde buza, su
  error y si la medida es buena, regular o mala, con el motivo. Varias medidas de la misma cara se promedian.
- **Norte de confianza:** si hay hierro o roca magnética, avisa y sigue el norte con el giroscopio. Con ubicación, el norte es
  el verdadero.
- **Roca:** una foto con la cámara del teléfono da el tamaño del grano, las bandas y el contraste. Cuando guardas tres fotos con
  nombre de al menos dos rocas, dice a cuál se parece. Todo dentro del teléfono y sin permiso de cámara.
- **Registro:** todas las medidas y fotos, por tipo, con su estereograma. Toca una para cambiar tipo, nombre o notas, marcar «Estrato
  volcado», ver el buzamiento en un corte o borrarla. Se exporta a CSV, GeoJSON (para QGIS) y estereograma.
- **Preparar:** calibra la brújula con un 8 y corrige la cámara que sobresale.

**Arka** (solo lectura)
- `compass_rocks` lee el registro y `compass_rock` una medida, su polo, su buzamiento en un corte y el cruce con otra. Las
  coordenadas siguen saliendo solo si lo confirmas; las fotos no salen nunca.

El motor está escrito en Rust y va compilado dentro de la app; su código fuente no es público.

# Brújula 1.1.1: tu ubicación solo sale si la confirmas

> **No probado en un teléfono real.** Pasa las pruebas en el ordenador, con datos inventados y ataques simulados.
>
> **Reduce el riesgo, no lo elimina.** Una app con permiso de **accesibilidad** puede leer la pantalla y tocar por ti: contra
> eso esta app no puede hacer nada. Los códigos en los nombres se reconocen por patrones: puede escaparse alguno.

**Fallos corregidos**
- **La IA podía saber dónde estás en cualquier momento.** Con la conexión encendida y el permiso de ubicación dado,
  `compass_location` respondía con tu posición exacta sin avisarte, y `compass_points` daba las coordenadas de «Mis
  lugares» (tu casa, por ejemplo) y tu distancia a cada uno. `compass_route` hasta un punto también delataba dónde estabas.
- **Los nombres de tus lugares salían tal cual**, aunque llevaran una clave. Ahora los códigos salen como `••••••`.

**Lo que pide la IA**
- Espera tu «Confirmar» dentro de Brújula: leer tu ubicación. *Arka: «¿dónde estoy?».* Si aceptas, puede leer durante **10
  minutos** tu posición y las coordenadas de «Mis lugares»; después se cierra solo. Tras confirmar, vuelve a preguntárselo.
- Como mucho 3 peticiones esperando y 5 cada diez
  minutos (`TOO_MANY`); caducan en una hora. La notificación no tiene botones ni dice de qué se trata.
- Siguen inmediatos: el rumbo, el nivel, la presión, el giro, los nombres de tus lugares y la distancia entre ellos.
- El rumbo sigue diciendo la declinación magnética, que solo da una idea de la región.

**Órdenes de otras apps**
- Cualquier app puede abrir Brújula, pero solo se muestra algo: nada se confirma, se borra ni se enciende desde fuera, y las
  órdenes no se repiten al volver desde las apps recientes.

**Permiso nuevo:** notificaciones, para avisarte de lo que pide Arka. Se pide una vez, al encender la conexión.

**Conexión con Arka**
- **Solo tú la enciendes, dentro de Brújula** (Ajustes › Conexión IPC con Gateway Hub).
- **Dura 1, 7 o 30 días** (7 de fábrica). **Al actualizar queda apagada** y la app lo explica una vez.
- **Toda petición va firmada**, siempre. Las versiones de Arka que no firman dejan de funcionar.

**Lo que pierdes:** un toque cada vez que Arka necesite saber dónde estás, y encender de nuevo la conexión cada cierto tiempo.

# Brújula 1.1.0: Alineación en 3D, Giro para deporte y rumbo sin retraso

- **Alineación** sustituye al nivel de burbuja, en su página (tarjeta bajo la esfera o desliza a la izquierda) y en el
  centro de la esfera. Tu teléfono es un objeto blanco en 3D que se inclina con él, sobre la rosa de los vientos en
  perspectiva, que gira con el rumbo. Encaja cuando está plano (1,5° o menos) y, si fijaste un rumbo, a 2° o menos: el
  contorno brilla, el punto se pone verde y el teléfono vibra una vez. Deja de encajar al pasar de 3° o de 4°, para que
  no parpadee. Si falta algo, una flecha curva va por el lado más corto y se lee «Gira 23° a la derecha» y «Levanta el
  borde izquierdo 4°»; a media vuelta mantiene el lado que ya dijo y nunca pasa de 180°. El cabeceo, el alabeo (o el
  borde, de pie) y el rumbo siguen a la vista.
- **Movimiento nuevo:** el sensor se lee unas 50 veces por segundo y el filtro va por tiempo y se adapta. Medido con señales
  simuladas, en lo que se dibuja en cada fotograma, con ruido de ±1° (1.0.0 recibía unas 15 lecturas por segundo):

  | | 1.0.0 a 15 Hz | 1.0.0 a 50 Hz | 1.1.0 a 15 Hz | 1.1.0 a 50 Hz | Meta |
  |---|---|---|---|---|---|
  | Atraso girando a 180°/s | 80,3° | 24,4° | 4,6° | 4,2° | < 8° |
  | A menos de 2° tras un giro de 90° en 0,25 s | 1483 ms | 383 ms | 133 ms | 33 ms | ≤ 250 ms |
  | Temblor en reposo (de máximo a mínimo) | 0,98° | 1,05° | 0,43° | 0,19° | < 0,5° |

  Para no ir por detrás, el dibujo se adelanta un poco entre lecturas: al frenar en seco puede pasarse un instante (hasta
  4,4° a 50 Hz y 8,3° a 15 Hz en esa misma prueba, sin ruido).
- **Plano o de pie:** el rumbo pasa de la parte de arriba del teléfono a su espalda al levantarlo, poco a poco entre 40° y
  55° de inclinación. Va con la inclinación, no con un reloj: con el teléfono quieto, el rumbo queda quieto. Con el teléfono
  derecho no cambia nada (0°); ladeado, las dos direcciones no coinciden y el rumbo se mueve mientras lo levantas. Medido
  con señales simuladas, frente a fundir la diferencia por tiempo:

  | Ladeado | Se mueve ya quieto a 56° | Recorrido al levantarlo a 85° y bajarlo | Mayor paso en 20 ms |
  |---|---|---|---|
  | ±20° | 22,4° → 0° | 58,9° → 55,1° | 1,64° → 1,67° |
  | ±40° | 42,9° → 0° | 104,5° → 101,5° | 2,91° → 2,99° |

  Mirándolo desde abajo (tumbado) a unos 47° las dos direcciones son casi opuestas: ahí un temblor de ±0,5° puede mover el
  rumbo hasta 9,5° (0,1° ladeándolo hasta 40° en cualquier inclinación).
- **Giro:** cuenta los grados desde «Empezar», a derecha o izquierda, y las vueltas, con el número tan grande como la
  pantalla. Objetivo de 45, 90, 180, 360° o libre; vibra al acercarse y al llegar; sonido opcional (apagado). Con
  «Series» lleva la cuenta: sigue girando igual o vuelve al inicio. Se mide sin magnetómetro, así el metal del gimnasio
  no lo mueve; si el teléfono no tiene ese sensor, usa la brújula y lo dice. Solo cuenta lo que gira el cuerpo alrededor
  de la vertical desde la postura en que empezaste o seguiste: levantar o bajar el teléfono no suma. Con señales
  simuladas (empezando plano, de pie y ladeado ±30°): inclinar de 30° a 70° y volver, 0,0°; giros de 90 a 720° moviendo
  el brazo ±40°, a menos de 2° (720° da 719,7°); 60 s de braceo a 2,5 Hz sin girar, menos de 0,6° de deriva. Volcado del
  todo (a media vuelta de como empezó) no se puede saber y espera. La pantalla no se apaga ni gira mientras cuenta; al
  salir de la app o de la página, espera en pausa. Es una ayuda de orientación, no un instrumento médico ni deportivo
  certificado.
- **Rumbo fijado:** la esfera dice ahora «Te pasaste 8° a la derecha», para no confundirlo con «Gira 8° a la derecha».
- **Teléfonos pequeños:** la pantalla principal se desliza, así la esfera no se encoge.
- **Permiso nuevo:** VIBRATE, solo para «Giro»; Android lo concede sin preguntar. Sigue sin permiso de internet.

**Herramientas para Arka (solo lectura, con su prueba en `McpTest`):**
- `compass_level`: los campos de antes y, además, `aligned`, `heading_locked`, `missing` (`turn`, `raise_edge`,
  `lay_flat`, `heading_unavailable`), `turn_degrees`, `turn_side` (el mismo lado que dice la pantalla), `raise_edge` y
  `raise_degrees`. Arka: «¿está alineado el teléfono?», «¿qué me falta para alinearlo?», «¿cuánto tengo que girar para
  volver al rumbo?».
- `compass_turn` (nueva, sin argumentos): fase, grados, lado, vueltas, objetivo, lo que falta, series y sensor. Empezar,
  pausar y terminar solo se hace en el teléfono. Arka: «¿cuánto he girado?», «¿cuántas vueltas llevo?», «¿cuántas series
  de giros hice?», «¿cuánto me falta para el objetivo?».

Las frases son una propuesta: las intenciones de Arka aún no están hechas.

**Sin herramienta MCP (y por qué):** el movimiento nuevo (mejora lo que ya dan `compass_heading` y `compass_deviation`) y las
tarjetas (solo abren páginas).

**No probado en un teléfono real:** el movimiento, «Alineación», «Giro», sus vibraciones y el sonido solo se probaron con
señales simuladas, pruebas unitarias, Robolectric y capturas.

# Brújula 1.0.0: rumbo fijado, nivel y barómetro

> **Actualizar desde 0.8.1 necesita desinstalar una vez:** la clave de firma cambió, así que Android no deja instalar
> 1.0.0 encima. Desinstala Brújula 0.8.1 e instala esta; los ajustes, los lugares guardados y el tema se pierden
> (vuelven los de fábrica). Certificado SHA-256 de 0.8.1:
> `34b88716ba31a8ca170624c1c009c11dd23e182148731f0889c98404b34182d4`; de 1.0.0:
> `63c0404f75b75b3ad95eb731f12f119cd624eaef77bf645645d9acf09df986cd` (`apksigner verify --print-certs`).

- **Fijar el rumbo con un toque:** toca en cualquier parte de la esfera y el rumbo de ese momento queda fijado (una
  raya y un punto lo marcan en el anillo de marcas); otro toque lo suelta. Un **arco** en el color de acento recorre ese
  anillo desde la línea de arriba hasta el rumbo fijado y
  debajo se lee la desviación: «15° a la derecha», «8° a la izquierda» o «En el rumbo fijado» (verde, a 2° o menos).
  Cruza el norte por el camino corto (350° → 10° son 20°). Se recuerda al cerrar la app.
- **Nivel en la esfera:** en el centro, una cruz en un anillo y una burbuja que flota hacia el lado más alto. Verde
  cuando el teléfono está nivelado (1,5° o menos) con «Nivelado: la lectura es más exacta»; si no, «Inclinado 8°: ponlo
  plano para más exactitud». El nivel solo necesita el acelerómetro: funciona también en teléfonos sin magnetómetro.
- **Lectura grande:** los grados en grande con el punto cardinal corto en el color de acento (N, NE, ONO…) y el nombre
  completo debajo. Las coordenadas en grados, minutos y segundos siguen debajo cuando diste permiso de ubicación.
- **Nivel de burbuja (desliza a la izquierda):** segunda página con un nivel redondo (X e Y en grados) que se vuelve un
  nivel recto al poner el teléfono de canto (ángulo del borde). Dos puntos abajo dicen en qué página estás; Atrás en el
  nivel vuelve a la brújula. Sin acelerómetro, lo dice.
- **Presión atmosférica:** si el teléfono tiene barómetro, la presión en hPa y la **altitud estimada** con la fórmula
  barométrica estándar (1013,25 hPa al nivel del mar; el clima la mueve decenas de metros, y así se dice). Si no lo
  tiene: «Este teléfono no tiene barómetro». No necesita permiso.
- **«Brújula calibrada»:** cuando la calibración se cierra sola aparece el aviso 2 s y el teléfono vibra.
- **Activar ubicación:** con el permiso dado pero la ubicación del teléfono apagada, la tarjeta lo dice y «Activar
  ubicación» abre los ajustes de ubicación de Android.
- **Ajustes › «Vibrar cada 30°»** (apagado de fábrica): un toque suave al pasar por 0°, 30°, 60°…, una sola vez por
  marca aunque el pulso tiemble en el borde.
- **Pantallas anchas:** a partir de 600 dp de ancho (tabletas, plegables abiertos) se usa la disposición lado a lado,
  también en vertical.
- **Colores propios:** el verde de «bien» (nivelado, en rumbo, calibrada) es la menta de la familia (#3DD68C, más oscuro
  en el tema claro), y la flecha de «Ir a» y el sol cambian con el tema.
- Las vibraciones usan la respuesta háptica del sistema: sin permiso nuevo y respetan «vibrar al tocar» del teléfono.
- Privacidad y licencias propias de Brújula en Ajustes › Sobre Brújula (mencionan el barómetro; sin relay ni internet).
  Archivo `LICENSE` (Apache 2.0) en el repositorio.

**Herramientas para Arka (solo lectura, con su prueba en `McpTest`):**
- `compass_deviation`: el rumbo fijado (magnético y verdadero), el actual y la desviación con signo, en grados enteros
  y el lado (`left`, `right`, `on_course`); `locked=false` si no hay nada fijado. Fijar o soltar solo se hace en el
  teléfono. Arka: «¿cuánto me he desviado del rumbo?», «¿qué rumbo fijé en la brújula?».
- `compass_level`: cabeceo, alabeo, grados desde plano, si está de canto (y el ángulo del borde) y si está nivelado.
  Solo necesita el acelerómetro; `NO_SENSOR` solo si el teléfono no lo tiene. Arka: «¿está nivelado el teléfono?»,
  «¿cuánto está inclinada la mesa?».
- `compass_pressure`: presión en hPa y altitud estimada con la fórmula barométrica; `NO_SENSOR` sin barómetro.
  Arka: «¿qué presión atmosférica hay?», «¿a qué altitud estoy según el barómetro?».

**Sin herramienta MCP (y por qué):** la lectura grande (los datos ya salen en `compass_heading` y `compass_location`),
el arco y la página de nivel (son dibujo de lo que dan `compass_deviation` y `compass_level`), el **nivel en la esfera**
(la misma inclinación que ya da `compass_level`, solo dibujada sobre la brújula), «Brújula calibrada»
(`compass_heading` ya dice `calibrating`), «Activar ubicación» (abre un ajuste del sistema; Arka no cambia nada;
`compass_location` ya da `NO_FIX`), la vibración cada 30° y la disposición ancha (solo interfaz, no aportan datos).

**No probado en un teléfono real:** el barómetro, la vibración háptica, el nivel con los sensores reales y la
disposición en tableta solo se probaron con pruebas unitarias, Robolectric y capturas.

# Brújula 0.8.1: estados y errores

- **Ubicación apagada:** si la ubicación del teléfono está apagada, «Ubicación sin internet» lo dice, con «Volver» y «Reintentar», en vez de quedarse buscando.
- **Buscando satélites:** mientras llega la posición se ve la silueta de las coordenadas y los datos que vienen.
- **Mis lugares vacío:** explica para qué sirven y trae el botón «Escribir coordenadas».

# Brújula 0.8.0: diseño grafito, reglas de rumbo y altitud

- **Nuevo aspecto:** fondo grafito (#0E0F12), tarjetas #1A1C20, punteros e indicadores en naranja (#FF5A1F) y lecturas
  principales en blanco. Títulos y etiquetas con **Inter**, números y medidas con **JetBrains Mono** (las letras van
  dentro de la app; sus licencias, en `assets/licenses`). La brújula y su lógica no cambian.
- **Regla de altitud** a la derecha, graduada cada 2 m, con un triángulo naranja en tu altitud; y **regla de rumbo**
  abajo, de 0° a 360°, con la marca naranja en tu rumbo (y la del destino, si vas a un lugar).
- **Altitud grande** bajo la brújula y tarjetas de **Precisión**, **Fuente** y **Satélites** cuando hay posición.
- **Horizontal:** brújula a la izquierda, lecturas en el centro, regla de altitud a la derecha y la de rumbo abajo,
  sin solaparse.
- De fábrica: tema oscuro grafito y acento naranja (se pueden cambiar en Ajustes como antes).
- Sin herramienta MCP nueva: es solo dibujo; la altitud ya sale en los datos de ubicación.

# Brújula 0.7.0: brújula horizontal

- **Girar el teléfono:** en horizontal la brújula queda **centrada**, con el rumbo, el norte y la posición a un lado;
  el botón de Ajustes sigue arriba a la derecha. En vertical, todo igual que antes.

# Brújula 0.6.0: conexión IPC con Gateway Hub

- **Sin Modo MCP, relay ni tokens:** las herramientas de Brújula solo llegan a **Arka (Gateway Hub)** por IPC nativo de
  Android firmado (`FAMILIA.md` §3): solo el paquete oficial de Arka con la misma firma, cada petición firmada con
  HMAC-SHA256 por sesión y sin puertos ni enlace público.
- **Ajustes › «Conexión IPC con Gateway Hub»:** un interruptor (apagado de fábrica), «Ir al Hub» y las últimas llamadas
  (cuándo, qué herramienta, resultado; nunca argumentos ni respuestas). Si Arka deja de llegar a Brújula, enciéndelo.
- Se borran del teléfono el token y la clave del relay que guardaba la versión anterior.
- **Sin permiso de internet:** Brújula ya no lo necesita.

# Brújula 0.5.0

- **Nuevo: Mapa de nodos** (Ubicación › Mis lugares › «Mapa»): cada lugar guardado es un nodo numerado, unido al
  siguiente en el orden en que los guardaste, con «Tú» donde estás, el norte arriba y una barra de escala. Debajo, la
  ruta tramo a tramo (distancia y rumbo desde el norte verdadero) y el total. Sin internet.
- **Modo MCP: 2 herramientas nuevas** (siguen siendo solo de lectura):
  - `compass_points`: los puntos guardados con latitud y longitud (decimal y grados-minutos-segundos), su sitio en el
    mapa de nodos y, si se sabe la posición, la distancia y el rumbo desde aquí.
  - `compass_route`: la ruta completa, la distancia y el rumbo desde aquí hasta un punto, o entre dos puntos (por número
    o nombre).
- **Arka entiende** «qué lugares tengo guardados en la brújula», «la ruta de mis lugares», «a qué distancia está el
  coche» y «qué distancia hay de casa al coche».
- Guardar y quitar puntos sigue siendo solo en el teléfono, con un toque (el Modo MCP de Brújula no cambia nada).
- **Historial de accesos del Modo MCP:** cada petición que llega por el enlace público, o desde otra app del
  teléfono, queda anotada: cuándo, desde qué dirección, la respuesta (401 token equivocado, 429 demasiadas…) y qué
  herramienta se pidió; nunca el token ni los argumentos. Las últimas 200, solo en el teléfono y fuera de copias.
  Solo Arka (misma firma) lo lee y lo muestra en MCP › Puertos, con aviso si alguien insiste. Esta app no abre
  ningún puerto: solo el hub, con su token, llega a ella por el relay.

# Brújula 0.4.0

- **Ajustes de Stone, compartidos por toda la familia** (módulo `familia`, el mismo código en todas las apps): Ajustes
  suma **Personalización** (Temas y personalización, **Pantalla inmersiva**, Idioma), **Sistema** (Modo MCP, que abre Arka) y **Ayuda y
  acerca de Brújula** (**Opiniones y sugerencias**, **Sobre Brújula**).
- **Temas y personalización** en su propia página, como en Stone: vista previa en vivo, tema, color de acento con la
  paleta y el mezclador **«Mío»** (cualquier color), **tamaño de letra**, icono de la app y «Restablecer personalización».
- **Nueva: Pantalla inmersiva**: oculta las barras del sistema en toda la app (apagada de fábrica). Android las muestra
  un instante al deslizar desde el borde.
- **Nuevo: Idioma** dentro de la app (Español o English); se abre de nuevo en el elegido.
- **Nueva: Opiniones y sugerencias** (de Stone): reportar error (con categoría), sugerir función o enviar opinión, hasta
  4 capturas y, si quieres, versión, Android y pantalla. Nada se envía solo: eliges la app para compartirlo.
- **Nuevo: Agitar para reportar** (encendido de fábrica, se apaga en Opiniones y sugerencias): una sacudida deliberada
  abre «Reportar error» con la captura de lo que estabas viendo ya adjunta (queda en la memoria temporal de la app).
- **Nueva: Sobre Brújula**: icono, versión, Calificarnos (GitHub), Política de privacidad, Términos de servicio y Licencias
  de código abierto.

