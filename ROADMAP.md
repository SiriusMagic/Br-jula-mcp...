# Hoja de ruta

Hecho hasta 1.2.0: «Geología», norte verdadero en pantalla, «Alineación» en 3D (sustituye al nivel de burbuja), «Giro» para deporte,
rumbo estable con el teléfono plano o de pie, rumbo fijado con
desviación, lugares guardados con flecha y distancia, herramientas MCP de solo lectura, barómetro y vibración cada 30°.

## Pendiente
- **Probar «Geología» en teléfonos reales** y compararla con una brújula geológica: el error que dice se ha comprobado solo con
  sensores simulados. Falta también compartir las fotos junto con el CSV y comprobar el norte con el sol.
- **Probar en un teléfono real:** confirmar la ubicación que pide Arka y la conexión tras actualizar.
- Nombre de la ciudad bajo las coordenadas: el `Geocoder` de Android suele necesitar red y Brújula no tiene permiso de
  internet. Solo se haría con una lista de ciudades dentro de la app (sin conexión); hasta entonces, solo coordenadas.
- Ajustar la presión al nivel del mar a mano (o con la altitud del GPS) para que la altitud barométrica no dependa del clima.
- Probar en teléfonos reales el movimiento, «Alineación» y «Giro» (hoy solo con señales simuladas y capturas) y ajustar
  los tiempos del filtro si hace falta.
- Más idiomas (hoy español e inglés).
- Widget con el rumbo y las coordenadas.
- Compartir las coordenadas (hoy se copian).
