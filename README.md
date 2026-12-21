# DonPinol Car

Launcher (pantalla principal) para la radio Android del carro de Pinol
(plataforma TS7, Android 11, ARMv7 32 bits, 2 GB RAM, pantalla 1024×600).
También funciona en un teléfono Android 8 o superior.

## Qué muestra (solo datos que la radio sí tiene)
- Velocidad, rumbo y kilómetros del viaje: GPS de la radio.
- Hora, fecha, wifi y Bluetooth: sistema.
- Navegación: mapa real de OpenStreetMap con tu posición GPS (si lo mueves con el dedo, vuelve a seguirte a los 15 s; necesita internet, y lo ya visto se guarda para verlo sin conexión), botones Casa y Trabajo (dirección guardada; mantener presionado para cambiarla) y Abrir mapa (Google Maps u otra app, para ir a un destino).
- Música: canción, portada y controles de cualquier reproductor (requiere activar "Acceso a notificaciones").
- Accesos: Mapas, Música, Radio FM, Teléfono, Apps, Ajustes (abren las apps que ya trae la radio).
- **Valeria** (21 dic 2026; reemplaza a Roxy): panel con su foto oficial, **Hablar** (llamada de voz) y **Video**
  (videollamada, solo con el carro parado: a más de 5 km/h abre la de voz). Valeria es una app aparte
  (`com.donpinol.valeriapantalla`, repo ValeriaPantalla, se instala desde Drive › Valeria Avatar); el launcher la abre y le pasa
  calle, barrio, ciudad, velocidad, rumbo, la ruta activa y los lugares guardados (broadcast `com.donpinol.valeria.CARRO`, cada 15 s con
  ella abierta y cada 60 s si no). «Valeria, llévame a casa» llega por `com.donpinol.car.RUTA` (`RutaReceptor`) y la ruta se dibuja en este mapa.
  Con Valeria abierta encima, el GPS y las vueltas habladas siguen.
- Voz de los avisos de manejo (vueltas, «recalculando», «llegaste», velocidad a 80 y 100 km/h): la del sistema Android (`CarVoice`), sin internet.

Roxy (voz con OpenAI y servidor propio) quedó archivada el 21 dic 2026: su código queda en el historial de GitHub (commit f15df0b, el último con Roxy)
y el servidor en `backend/roxy` (sin tocar).

No incluye gasolina, temperatura, RPM ni puertas: la radio no recibe datos CAN del carro.

## Descargar
Cada cambio en `main` compila el APK con GitHub Actions y lo publica en **Releases** como `DonPinolCar.apk`.

## Instalar en la radio
1. Copiar `DonPinolCar.apk` a una memoria USB y abrirlo con el administrador de archivos de la radio.
2. Permitir "orígenes desconocidos" si lo pide.
3. Pulsar Inicio y elegir **DonPinol Car** → "Siempre".
4. Aceptar el permiso de ubicación y, para la música, activar DonPinol Car en "Acceso a notificaciones".
