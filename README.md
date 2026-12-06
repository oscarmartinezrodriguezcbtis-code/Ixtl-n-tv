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

## Cómo se conecta a tu portal (Supabase)
La app usa el mismo esquema que el canal de Roku, directo contra Supabase con la llave pública `anon`:

1. **Sesión anónima**: `POST /auth/v1/signup` → la TV obtiene un usuario anónimo; su `auth.uid()` es `devices.id`.
2. **Código**: upsert en `rest/v1/devices` de `{id, name, pairing_code, code_expires_at}` (6 caracteres, vence en 10 min y se renueva solo).
3. **Vinculación**: el usuario lo escribe en el portal → `rpc/claim_device` asigna `owner_id`.
4. **Espera**: la TV consulta `rpc/device_status` cada 5 s → `{ linked, access, access_until }`.
5. **Listas**: `GET rest/v1/playlists` con el JWT de la TV; la RLS devuelve las del dueño si tiene acceso activo.
   `kind = m3u` (incluye archivos subidos, guardados como .m3u en Storage) o `xtream` (`url` = servidor).

Requisito en Supabase: **Authentication → Sign In / Providers → Allow anonymous sign-ins** activado.

## Auto-actualización
Cada push a `main` compila en GitHub Actions y publica el release `build-N` (versionCode = N).
La app revisa `releases/latest` al abrir; si hay versión nueva muestra **"Actualizar ahora"**: un clic descarga e instala.
Todas las versiones se firman con `app/ixtlan-tv.keystore` para que se instalen encima de la anterior.

## Notas
- Canales Xtream en vivo: intenta `.m3u8` y, si falla, `.ts` automáticamente.
- Se permite tráfico HTTP plano (`network_security_config.xml`) porque muchos servidores IPTV no usan HTTPS.
- Control remoto: OK = abrir, Atrás = cerrar controles → salir del reproductor → cerrar episodios.
