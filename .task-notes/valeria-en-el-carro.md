# Valeria en DonPinol Car (Iris, 21 dic 2026)

## Qué se hizo
- Pinol eligió (21 dic): 4 mejoras + A (video solo parado), B (Valeria sabe dónde anda y qué hay cerca), C («llevame a casa»).
- Roxy fuera del launcher: código archivado en la etiqueta `roxy-archivada` (commit f15df0b). Servidor `backend/roxy` sin tocar.
  Lo útil de Roxy pasó al paquete `datos/` (GpsContext, PlaceLookup, WeatherClient, Greeting, LocalTts, AudioDucker).
- Panel Valeria (layout `valeriaPanel`, `ValeriaFotoView`, `OndaView`), `ValeriaLink`, `RutaReceptor`, `CarVoice`.
- Sin permiso de micrófono ni okhttp (ya no hacen falta). Versión 1.0.48 (DP_VERSION=48).
- Valeria 1.0.64 (repo ValeriaPantalla): `Carro.kt` (modo carro automático en la radio, datos del carro, acciones `ruta` y `cerca`),
  llamada a lo ancho (`cara.html`, clase `carro`), en marcha la videollamada se ve como voz, mente copiada del A53 (solo leer).

## Cómo se compiló
- Local (GitHub Actions sin minutos hasta el 1 ene 2027): SDK 34, `DP_VERSION=48 UNSIGNED=1 gradle :app:testRadioReleaseUnitTest :app:assembleRadioRelease`.
- Firma DonPinol: release v1.0.48 con `DonPinolCar-unsigned.apk` + fila en DonPinol-Firma/apks-aprobadas.txt + firmar.yml.

## Sin probar (pendiente en la radio)
- Que Valeria abra desde el panel, la llamada a lo ancho, el micrófono de la radio, rutas pedidas por voz, búsqueda «qué hay cerca».
- Para que la mente venga del A53, la radio tiene que estar vinculada al buzón vale_iris (código de 6 números en la pantalla
  «Charla de Valeria con Iris» de la radio). Sin vincular, Valeria funciona pero sin la mente del A53.
