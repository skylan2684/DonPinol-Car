# Contrato de Roxy para el frontend (Sol)

Código: `app/src/main/java/com/donpinol/car/roxy/`. El botón actual de Roxy en `MainActivity` (`roxyChip`) es
**provisional**: el avatar lo reemplaza escuchando `RoxyListener.onState`.

## Estados (`RoxyState`)
| Estado | Cuándo | Qué mostrar |
|---|---|---|
| `REST` | Sin conversación | Avatar en reposo |
| `LISTENING` | Ventana de escucha abierta | Escuchando (indicación visual) |
| `THINKING` | Voz enviada, esperando respuesta | Procesando |
| `SPEAKING` | Roxy habla (saludo o respuesta) | Hablando |
| `OFFLINE` | Falló el servidor o no hay internet (4 s) | Sin conexión |
| `MIC_ERROR` | Micrófono no disponible o sin permiso (4 s) | Sin micrófono |

## Eventos (`RoxyListener`, siempre en el hilo principal)
- `onState(state)`, `onUserText(text)` (lo que entendió de Pinol), `onRoxyText(text)` (lo que dice Roxy).

## Controles (`RoxyController`)
- `greet(text, listenAfter)`: saludo; si `listenAfter`, abre la escucha después.
- `startConversation()`, `interrupt()` (corta a Roxy y vuelve a escuchar), `stop()` (termina), `isBusy`.
- Toque en el avatar: en `SPEAKING` interrumpe; en `LISTENING`/`THINKING` termina; en `REST` empieza. Pulsación larga: enciende/apaga Roxy.

## Acciones que Roxy puede pedir (`RoxyActions`, lista blanca)
`navigate(home|work)`, `music(play|pause|next|prev)`, `open(radio|phone|maps|music)`. Se ejecutan **después** de que Roxy termina de hablar.

## Comportamiento
- Saludo una vez por sesión: solo si pasaron 90 min desde el último o la radio se reinició (`SessionGate`). Volver de otra app no repite.
- Hora y clima reales (Open-Meteo, gratis). Sin internet: saludo sin clima, nunca inventado.
- Conversación continua: tras cada respuesta vuelve a escuchar; termina con «Roxy, descansa», 2 ventanas seguidas en silencio, o el botón.
- Música atenuada con audio focus mientras dura la sesión.
- Audio solo mientras la ventana de escucha está abierta; si no hay voz, no se envía nada.

## Pendiente / no incluido todavía
- Palabra de activación «Hey Roxy» local: no viable sin librería de pago; por ahora toque o saludo de arranque.
- Interrumpir **hablando** (por voz): por ahora solo con toque, por el eco del altavoz.
- Probar micrófono de la radio, eco, ruido de motor y latencia reales.
- Avatar animado y diseño aprobado: lo hace Sol.
