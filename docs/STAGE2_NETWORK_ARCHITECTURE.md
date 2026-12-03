# Dragon King — Stage 2: Real-Time Network Foundation Architecture

## 1. Server Separation & Infrastructure Boundaries

Dragon King separates persistent account/social services from real-time authoritative gameplay simulation:

| Layer | Responsibility | Status |
|---|---|---|
| **Supabase Auth** | Player identity, HEAVEN Email OTP, Google Sign-In, Guest auth & JWT refresh | Active (`lchinvushgmccsvuvggo.supabase.co`) |
| **Supabase PostgreSQL + Edge Functions** | Persistent player profiles, inventory, progression, friends, teams, World Requests | Active (Stage 1 complete) |
| **Supabase Realtime** | Optional future lobby/social notifications (friends/team/world-request updates) | Appropriate for lobby only; **never** used as an authoritative game server |
| **Dedicated Authoritative Game Server** | Real-time 2D platformer co-op/PvP tick simulation, authoritative combat/positions, low-latency WebSocket/UDP heartbeat (`PING`/`PONG`) | **Not yet deployed (Missing Infrastructure)** |

> **Important:** Supabase Edge Functions are stateless HTTP request/response handlers and are not used for continuous gameplay latency measurement. Real-time ping (`Live Ping Indicator`) measures actual Round-Trip Time (RTT) against the dedicated multiplayer game server endpoint using a persistent WebSocket transport and monotonic client timestamps.

---

## 2. Client Networking Architecture (`com.dragonking.android.network`)

```
[GameViewModel / Gameplay Lifecycle]
        │  exposes StateFlow<NetworkStateSnapshot>
        ▼
[NetworkConnectionManager]
   ├── Connection lifecycle: DISCONNECTED -> CONNECTING -> CONNECTED -> RECONNECTING -> FAILED
   ├── App lifecycle: onGameplaySessionStarted/Ended, onAppBackground/Foreground, release()
   ├── Connectivity reaction: OS ConnectivityManager updates -> immediate disconnect / reconnect
   ├── Heartbeat loop (every 2000 ms, timeout 3000 ms, stale cutoff 8000 ms)
   └── Event streams: StateFlow<NetworkStateSnapshot>, SharedFlow<NetworkEvent>
        │
        ├──► [NetworkLatencyTracker]
        │       ├── MonotonicClock (SystemClock.elapsedRealtimeNanos / nanoTime fallback)
        │       ├── In-flight ping tracking by sequence ID (seq)
        │       ├── RTT calculation, timeout/loss tracking, stale invalidation
        │       └── Quality mapping:
        │             • GOOD (Green): 1..80 ms
        │             • MODERATE (Yellow): 81..150 ms
        │             • POOR (Red): > 150 ms (capped display "999+ ms") or degraded/timeout
        │             • UNAVAILABLE / CONNECTING: "-- ms" (never fabricated)
        │
        └──► [MultiplayerTransport] (interface)
                └── [OkHttpWebSocketTransport]
                      • Async non-blocking WebSocket I/O (Dispatchers.IO)
                      • Monotonic receive timestamping on frame arrival
                      • Safe socket teardown (close / cancel)
```

- **Thread safety & Rendering Isolation:** `PixelRenderer` and `GameEngine` have zero dependencies on `com.dragonking.android.network`. Network I/O runs asynchronously off the Android main thread, and `StateFlow<NetworkStateSnapshot>` updates UI safely without allocating in the 60/90 FPS canvas draw path.

---

## 3. Dedicated Game Server Wire Protocol Specification

When the dedicated authoritative game server is deployed, it must expose a WebSocket endpoint (`wss://<game-server-host>/v1/session`) accepting standard JWT Bearer authentication (`Authorization: Bearer <supabase_access_token>`).

### 3.1 Heartbeat / RTT Measurement (`PING` / `PONG`)

Client sends every `2000 ms` while connected:
```json
{
  "type": "PING",
  "seq": 42,
  "client_monotonic_ns": 18492019481203
}
```

Server immediately responds (echoing `seq` and `client_monotonic_ns` without modification):
```json
{
  "type": "PONG",
  "seq": 42,
  "client_monotonic_ns": 18492019481203,
  "server_time_ms": 1796280000123
}
```

Client computes RTT using its local monotonic clock at frame arrival (`received_monotonic_ns - client_monotonic_ns`) so wall-clock adjustments (NTP/timezone) never corrupt latency calculations.

### 3.2 Future Stage Interfaces Prepared in `MultiplayerProtocolContracts.kt`

- **Stage 3 (Co-op / PvP Sync):**
  - `PlayerStateSyncChannel` / `PlayerStateSyncMessage` (position, velocity, facing, animation state, unreliable/sequenced)
  - `MatchStateSyncChannel` / `MatchStateSyncMessage` (authoritative match phase, entities, gate/boss state, reliable)
  - `AuthoritativeCommandDispatcher` / `AuthoritativeCommand` (player actions validated server-side, reliable)
- **Stage 4 (Reconnection & Restoration):**
  - `SessionReconnectContract` / `ReconnectHandshakeRequest` & `ReconnectHandshakeResult` (match ID, reconnect token, last acknowledged server tick)

---

## 4. Missing Infrastructure Required for Live End-to-End Multiplayer Ping

1. **Dedicated Authoritative Game Server Deployment:** A stateful WebSocket/UDP game server (e.g., containerized Rust/Go/Node/Kotlin game server) deployed with a public `wss://` endpoint.
2. **Endpoint Configuration:** Supply the deployed `wss://` URL to `MultiplayerEndpointConfig` once the server is live. Until then, `MultiplayerEndpointConfig.current()` returns `null`, `NetworkConnectionManager` remains honestly `DISCONNECTED`, and the HUD Live Ping Indicator displays `-- ms` without fabricating latency values.
