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

