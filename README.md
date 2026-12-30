# YapeVoz

Aplicación Android nativa (Kotlin + Jetpack Compose) que anuncia en voz alta cada pago recibido por **Yape**, indicando quién envió el dinero y el monto exacto, además de llevar un historial local con el total recaudado del día.

## Características
- **Aviso por voz automático (TTS en español):** Escucha únicamente notificaciones de la app oficial de Yape (`com.bcp.innovacxion.yapeapp`) y lee el nombre y monto (ej. *"Juan Pérez te yapeó 25 soles"*).
- **Historial y total del día:** Guarda los yapeos recibidos en SQLite local con filtro **Hoy / Todos** y botón para repetir el audio de cualquier pago.
- **Control rápido:** Interruptor para activar/pausar la voz y botón **Probar voz** integrado.
- **Privacidad total:** Funciona 100% en el dispositivo, sin internet ni servidores externos.

## Compilar localmente
```bash
./gradlew testDebugUnitTest assembleDebug
```
El APK generado se guarda en `app/build/outputs/apk/debug/app-debug.apk`.
