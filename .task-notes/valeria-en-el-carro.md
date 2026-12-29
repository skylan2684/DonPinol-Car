# Valeria en DonPinol Car (Iris, 21 dic 2026)

## Qué se hizo
- Pinol eligió (21 dic): 4 mejoras + A (video solo parado), B (Valeria sabe dónde anda y qué hay cerca), C («llevame a casa»).
- Roxy fuera del launcher: su código queda en el historial (commit f15df0b, el último con Roxy; esta sesión no puede subir etiquetas). Servidor `backend/roxy` sin tocar.
  Lo útil de Roxy pasó al paquete `datos/` (GpsContext, PlaceLookup, WeatherClient, Greeting, LocalTts, AudioDucker).
- Panel Valeria (layout `valeriaPanel`, `ValeriaFotoView`, `OndaView`), `ValeriaLink`, `RutaReceptor`, `CarVoice`.
- Sin permiso de micrófono ni okhttp (ya no hacen falta). Se integraron los commits 5ad58ff y 6482dee del canal donpinol-car
  (inicio predeterminado, hora por GPS, saludo estilo Valeria, que ahora se dice con CarVoice). La versión la numera el CI público
  (sin-firmar.yml): esta sesión no puede crear releases.
- Valeria 1.0.64 (repo ValeriaPantalla): `Carro.kt` (modo carro automático en la radio, datos del carro, acciones `ruta` y `cerca`),
  llamada a lo ancho (`cara.html`, clase `carro`), en marcha la videollamada se ve como voz, mente copiada del A53 (solo leer).

## Cómo se compiló
- Local (GitHub Actions sin minutos hasta el 1 ene 2027): SDK 34, `DP_VERSION=48 UNSIGNED=1 gradle :app:testRadioReleaseUnitTest :app:assembleRadioRelease`.
- Firma DonPinol: la release la crea sin-firmar.yml al empujar a main; después hace falta la fila en DonPinol-Firma/apks-aprobadas.txt
  (con el sí de Pinol: el modo automático no deja agregarla sin él) y correr firmar.yml.

## Sin probar (pendiente en la radio)
- Que Valeria abra desde el panel, la llamada a lo ancho, el micrófono de la radio, rutas pedidas por voz, búsqueda «qué hay cerca».
- Para que la mente venga del A53, la radio tiene que estar vinculada al buzón vale_iris (código de 6 números en la pantalla
  «Charla de Valeria con Iris» de la radio). Sin vincular, Valeria funciona pero sin la mente del A53.

## 1.0.48 firmada con LLAVE NUEVA (Iris, 29 dic 2026)
- La llave DonPinol solo existe como secreto de Actions en DonPinol-Firma (privado) y GitHub no arranca trabajos privados por un
  pago fallido de la cuenta. Pinol eligió instalar de cero con una llave nueva propia de DonPinol Car («Sí, armala»).
- Llave nueva: almacén PKCS12 `donpinol-car.jks`, alias `donpinolcar`, CN=DonPinol Car, O=Universo Pinol, C=NI, RSA 4096, vence en ~33 años.
  Huella SHA-256 del certificado: 9725a9f487bc37cc9b8b3a4901c253d2ac171475191f36c33107cfeddfb57e5a.
  Guardada FUERA de este repo público: carpeta privada del canal donpinol-car de Claude Duet, `/mnt/project-files/.firma/donpinol-car/`
  (la contraseña está en un archivo al lado; no se escribe en ninguna nota). Todas las versiones futuras se firman con ella.
- Cambios de esta versión (1.0.48, y la 1.0.49 que la reemplazó minutos después) además de lo de Valeria: barra de estado de la radio oculta (vuelve al deslizar desde arriba y se oculta sola),
  mapa en pantalla completa con un toque corto (vuelve con el botón de arriba a la derecha del mapa o con Atrás),
  minutos en palabras en el saludo («cinco y nueve»).
- Compilado en la sesión: `DP_VERSION=48 UNSIGNED=1 gradle :app:testRadioReleaseUnitTest :app:assembleRadioRelease`, zipalign -p 4,
  apksigner (v1+v2+v3). 119 pruebas pasan. NO probado en la radio ni en emulador (esta máquina no tiene KVM).
- Para instalarla hay que desinstalar antes la 1.0.36 (otra llave): se pierden Casa, Trabajo y los lugares guardados.
- 1.0.49 (29 dic, minutos después): se quitó el recuadro «Hora» de la columna izquierda (pedido de Pinol); Rumbo y Viaje ocupan el espacio.
  Reemplaza a la 1.0.48 en la tienda y en Drive (la 1.0.48 nunca se instaló). En Drive quedan 1.0.49 y 1.0.36 (la última probada en la radio).
- La rutina trig_01Su72fgsmsAebh3EVR3iCTc (1 ene 2027, canal valeria) sigue activa y pide firmar la 1.0.40 con la llave DonPinol:
  NO debe hacerse (pisaría esta versión con otra llave). Avisado al hilo de Valeria y al canal.
- 1.0.50 (29 dic): Pinol probó la 1.0.49 en la radio (barra oculta y flecha OK). Pidió el mapa grande de borde a borde con los botones abajo:
  ahora en pantalla completa se ocultan cabecera, velocidad, Valeria/música, barra de abajo y el título «Navegación"; sin márgenes ni bordes;
  Casa/Trabajo/Abrir mapa abajo a la izquierda y salir/centrar/+/−/brillo en fila abajo a la derecha, flotando; el aviso de OSM pasa arriba.
  Aviso «Sin internet: el mapa se carga al conectar» sobre el mapa cuando no hay red (el mapa salió en cuadrícula: tras desinstalar se perdió
  lo guardado y no había datos; no se pudo verificar la descarga de mapas desde la sesión). En Drive: 1.0.50 y 1.0.49.
