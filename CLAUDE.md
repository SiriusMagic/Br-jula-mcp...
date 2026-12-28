# Brújula MCP: reglas para agentes

- Lee `ARQUITECTURA.md` y abre solo los archivos que necesites.
- Pruebas: `cd android && ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease` (debe pasar todo).
  Nunca desactives ni saltes una prueba. Lint sin avisos nuevos.
- Cada versión: sube `versionCode` y `versionName`, copia el APK a `android/Brujula-<versión>.apk` (borra el anterior)
  y anótalo en `CHANGELOG.md`.
- Privacidad: el rumbo y la ubicación se leen solo en el teléfono; la ubicación solo con permiso del usuario (opcional) y
  sin servicios de Google. Nada sale salvo a Arka por IPC firmado (`familia` › hub, `FAMILIA.md` §3) con el interruptor que la persona enciende; sin permiso de internet.
- Las herramientas para Arka son solo de lectura: ninguna herramienta cambia nada. Cada herramienta MCP nueva lleva su prueba en
  `McpTest`: lista de herramientas, llamada correcta, argumentos malos y «no encontrado».
- El motor de «Geología» llega compilado (`android/app/libs/geologia.aar`): no se edita aquí. Su código es privado: no lo copies a este
  repositorio público. Lo que se exporta sale solo por la mano de la persona.
- Prohibido: `eval`, motores de scripts o reflexión.
- Firma: la de depuración del entorno, igual que el resto de la familia.
- Cada función nueva llega con **su herramienta MCP y su intención en Arka** (o el motivo de no tenerla), y se anota en el mapa: `laucher-mcp/MCP-MAPA.md` (`FAMILIA.md` §13; `python3 tools/mcp_map.py`).
