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
