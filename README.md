# Bar Quickie

Android app for the Speakeasy bar at `https://speakeasy.brianandkathi.com`. The project folder is `bar-quickie` and the application id stays `com.brian.shoppinglist`.

While the bar is open, the app posts an ongoing **Bar Quickie** notification. Expand it for links: guest menu, stock, recipes, specs, the bar, featured, decanters, and the shopping list. Each row opens that page in the browser. The shopping notification (including the sign-in nudge) stays hidden while this one is up.

When the bar is closed and the shopping list has anything on it, the app posts an ongoing shopping notification. Check lines off from the notification while filling the cart, then tap **Purchased** to clear the checked lines. The in-app screen can also add and remove lines.

A status the server cannot give (HTTP 503 or a failed read) does not count as closed. The last successful open or closed answer is kept. Until one succeeds, the bar notification stays down.

Sign-in is a 4-digit admin PIN. The PIN is not stored. Session cookies (`mx_admin`, `mx_device`) live in DataStore. Bar open/closed needs no PIN.

A foreground service watches the public bar-status relay at `wss://mixology-relay.brian-952.workers.dev/ws?topic=bar:status`. A notice, and a hello whose version this watcher has not applied yet, refetches bar status immediately, so opening the bar on the PC posts Bar Quickie without waiting for the 15-minute poll. If the relay is down, it refetches about every 30 seconds. The 15-minute poll remains the backstop. While the bar is closed, or the status is not known yet, the watcher keeps running and posts nothing. When the bar is open, the service foreground notification is the Bar Quickie links.

The list and the bar status also refresh when the app opens (signed in), after sign-in, after a notification action, and about every 15 minutes while the device is online.

## Stack

- Kotlin, Jetpack Compose, Material 3
- Navigation Compose, ViewModel, StateFlow
- DataStore via `AppStorage`
- WorkManager for the 15-minute backstop poll
- `HttpURLConnection` for the bar API; OkHttp only for the bar-status WebSocket (no Retrofit, Hilt, Room, or Firebase)
- Dark theme only

Package: `com.brian.shoppinglist`

## Build

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Unit tests cover shopping JSON (including `doubleCheck` and error bodies), bar open/closed notification decisions (including 503, the eight links, and no foreground notice when the bar is closed or unknown), shopping notification copy and row order, cookie header formatting, and which relay messages refetch (notice always, hello only for a new version, junk ignored, 30-second retry while the socket is down).
