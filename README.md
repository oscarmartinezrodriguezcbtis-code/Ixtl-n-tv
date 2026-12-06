# Ixtlán TV — app Android TV (Kotlin)

App nativa para Android TV que se conecta solo a tu portal
`https://inspiring-gumption-75c57b.netlify.app/`.

## Abrir y compilar
1. Android Studio (Ladybug o más nuevo) → **Open** → carpeta `IxtlanTV`.
2. Si pide generar el Gradle Wrapper, acepta (el proyecto usa Gradle 8.9, AGP 8.7.3, Kotlin 2.1.0, JDK 17).
3. Elige un emulador **Android TV** o tu TV con depuración ADB y pulsa **Run**.

La URL del portal está en `app/build.gradle.kts` → `PORTAL_BASE_URL`.

## Estructura
```
mx.ixtlan.tv
├── IxtlanApp.kt              Application + contenedor de dependencias
├── MainActivity.kt           Compose + navegación por estado
├── MainViewModel.kt          Vinculación, listas, categorías, episodios, reproducción
├── data/
│   ├── local/TokenStore.kt          DataStore (access_token)
│   ├── model/                       DTOs del portal, Xtream y dominio
│   ├── network/PortalApi.kt         Retrofit: /api/device/code, /token, /playlists
│   ├── network/XtreamApi.kt         Retrofit: player_api.php
│   ├── network/XtreamClient.kt      Categorías/streams Live, VOD, Series + URLs
│   ├── network/NetworkModule.kt     OkHttp, Json, Retrofit, User-Agent
│   ├── parser/M3uParser.kt          Parser M3U/M3U8 en streaming
│   └── repository/                  AuthRepository, PlaylistRepository
├── player/PlayerFactory.kt   ExoPlayer: DefaultHttpDataSource, HLS, TS, MP4
└── ui/                       Pantallas de vinculación, navegación y reproductor
```

## Contrato que espera la app de tu portal

### POST /api/device/code
Request:
```json
{ "device_id": "<ANDROID_ID>", "device_name": "Xiaomi MiBox", "platform": "android_tv" }
```
Response 200:
```json
{ "device_code": "abc...", "user_code": "K7P-4QX", "expires_in": 600, "interval": 5,
  "verification_uri": "inspiring-gumption-75c57b.netlify.app/vincular" }
```
`verification_uri` es opcional (se muestra en pantalla si viene).

### POST /api/device/token
Request: `{ "device_code": "abc...", "device_id": "<ANDROID_ID>" }`

- Vinculado → `200 { "access_token": "..." }`
- Pendiente → cualquier código con `{ "error": "authorization_pending" }`
- Demasiado rápido → `{ "error": "slow_down" }` (la app suma 5 s al intervalo)
- Expirado → `{ "error": "expired_token" }` o HTTP 404/410 (la app pide un código nuevo)
- Rechazado → `{ "error": "access_denied" }` o HTTP 403

### GET /api/device/playlists  (Authorization: Bearer <token>)
Cualquiera de estas formas funciona:
```json
[ { "id": "1", "name": "Mi lista", "type": "m3u", "url": "https://.../lista.m3u8" },
  { "id": "2", "name": "Mi Xtream", "type": "xtream", "server": "http://host:8080",
    "username": "user", "password": "pass" } ]
```
```json
{ "playlists": [ ... ] }
{ "m3u": [ ... ], "xtream": [ ... ] }
```
También acepta `content` (texto M3U incrustado) en vez de `url`.
Si responde **401/403**, la app borra el token y vuelve a mostrar el código de vinculación.

Si tus campos se llaman distinto, solo cambia los `@SerialName` en `data/model/DeviceModels.kt`
y los `@JsonNames` en `data/model/PlaylistModels.kt`.

## Notas
- El token solo se envía a tu dominio; si una M3U está en otro host, se descarga sin él.
- Canales Xtream en vivo: intenta `.m3u8` y, si falla, `.ts` automáticamente.
- Se permite tráfico HTTP plano (`network_security_config.xml`) porque muchos servidores IPTV no usan HTTPS.
- Control remoto: OK = abrir, Atrás = cerrar controles → salir del reproductor → cerrar episodios.
