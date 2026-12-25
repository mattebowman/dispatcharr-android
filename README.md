# dispatcharr-android

An open-source Android client for [Dispatcharr](https://github.com/dispatcharr/dispatcharr),
the self-hosted IPTV/stream manager. Browse your channel lineup, check the EPG
guide, and play streams in your player of choice — no ads, no accounts, no
telemetry. Your server, your data.

## Features

- **Multi-server profiles** — connect to more than one Dispatcharr server and
  switch between them. Credentials never leave the device beyond the API calls
  themselves.
- **Two auth modes** — API key (`X-API-Key` header, recommended; generate one
  in Dispatcharr under *User Settings → API Keys*) or username/password
  (exchanged for a JWT via `/api/accounts/token/` and auto-refreshed).
- **Channels by category** — browse your lineup grouped by channel groups
  (categories), with channel numbers and logos-ready rows.
- **EPG guide** — day-by-day program listings grouped per channel, with
  now-airing highlighting.
- **Search** — server-side channel search (the Dispatcharr API's effective-name
  filter), debounced.
- **Favorites** — star channels to keep them on deck. Stored locally on the
  device, per server.
- **External player hand-off** — open any channel's stream in the player you
  already use (VLC, MX Player, …) via a standard Android intent. No built-in
  player in the core app.

## Building

Requirements: JDK 17, Android SDK (platform 35, build-tools 35).

```bash
# Point the build at your SDK (or set ANDROID_HOME)
echo "sdk.dir=$HOME/android-sdk" > local.properties

./gradlew assembleDebug        # debug APK
./gradlew test                 # unit tests
./gradlew installDebug         # install on a connected device
```

The APK lands in `app/build/outputs/apk/debug/`.

minSdk is 26 (Android 8.0); targetSdk is 35.

## Architecture

Single-module app, Kotlin + Jetpack Compose (Material 3), manual dependency
injection via a tiny `AppContainer` — deliberately no Hilt/kapt at this scale.

- `data/model` — kotlinx-serialization wire models, verified against
  Dispatcharr v0.35.x serializers.
- `data/remote` — thin OkHttp client (`DispatcharrClient`) covering the
  endpoints the app uses; token handling for JWT profiles.
- `data/local` — DataStore-backed storage for server profiles and favorites.
- `ui/*` — one folder per feature (channels, guide, search, favorites,
  settings/servers), each a Compose route + ViewModel.

### API endpoints used

| Purpose | Endpoint |
| --- | --- |
| Connectivity / auth check | `GET /api/core/version/` |
| Channel groups | `GET /api/channels/groups/` |
| Channels (filter/paginate) | `GET /api/channels/channels/` |
| Channel streams | `GET /api/channels/channels/{id}/streams/` |
| EPG grid | `GET /api/epg/grid/?start=…&end=…` |
| EPG assignments | `GET /api/epg/epgdata/` |
| JWT login / refresh | `POST /api/accounts/token/`, `POST /api/accounts/token/refresh/` |

## Roadmap

- In-app player (media3/ExoPlayer) as an option alongside hand-off
- Program details and EPG search
- Sync favorites to the server via the user app-data API
- Catch-up / timeshift support

## License

MIT
