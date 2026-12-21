# 21 dic 2026 — Arranque limpio, sin esperar internet y hora por GPS (Iris)

Pedidos de Pinol (canal donpinol-car):
1. «Me cargaba la que traía y cargaba la que hicimos… parecía que corrían al mismo tiempo».
2. «No quiero que espere a que tenga señal de datos o WiFi para que funcione».
3. «La hora siempre se dilata en cargar; si no encuentra datos no se actualiza».

## Causa y arreglo
1. Arranque doble: desde la 1.0.36 DonPinol Car NO era la pantalla de inicio predeterminada; el servicio
   HomeKeeperService la "traía al frente" unos segundos después de que la radio abría su launcher.
   - `HomeKeeper.isDefaultHome()` y `askDefaultHomeOnce()`: al abrir la app, si no es la predeterminada,
     abre UNA vez la ventana de Android para elegirla (RoleManager ROLE_HOME en Android 10+; si no, Ajustes de inicio).
   - `HomeKeeperLogic.shouldBringToFront` ya no hace nada si es la predeterminada (Android la abre directo).
   - Si no es la predeterminada, el primer intento de traerla al frente es a los 300 ms (antes 800).
   - Si la radio vuelve a poner su launcher al reiniciar (ROM que lo fuerza), queda el método viejo.
2. Sin internet: el saludo ya no espera el clima si no hay red; el clima se pide cuando llega la señal
   (CONNECTIVITY_ACTION) y el mapa se repinta. Todo lo demás (velocidad, flecha, km, hora, música, accesos,
   mapa de zonas ya vistas) nunca necesitó internet.
   - Mapa de León sin señal: NO se descarga por adelantado; la política de los mapas de OpenStreetMap
     (tile.openstreetmap.org) prohíbe bajar zonas enteras. Lo que se ve con datos queda guardado (250 MB) y se ve sin señal.
3. Hora: el reloj (TextClock) se cambió por TextView que usa `ClockLogic`: si la hora del sistema está corrida
   más de 1 minuto respecto a la hora del GPS (que viene en cada lectura, sin internet), se muestra la del GPS.
   Zona fija America/Managua. La app NO puede cambiar la hora del sistema de la radio (permiso SET_TIME es de sistema).

## Pruebas
- 137 pruebas unitarias pasan (nuevas: ClockLogicTest, casos en HomeKeeperLogicTest).
- Compilado en la sesión (sin Actions privadas). NO probado en la radio ni en emulador.

## Firma
- Las versiones publicadas van firmadas con la llave DonPinol (repo DonPinol-Firma, firmar.yml).
  La APK sin firmar la arma el CI público de este repo (sin-firmar.yml) al hacer push a main.
