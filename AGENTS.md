# Bar Quickie — Agent Instructions

Pure Android app (Kotlin, Jetpack Compose, Material 3) bootstrapped from `_template`.

The launcher name is **Bar Quickie**. The project folder is `bar-quickie`. The GitHub release repo is `brian-and-kathi/bar-quickie`. The application id `com.brian.shoppinglist`, FileProvider authority, and User-Agent stay as they are.

## Purpose

While the Speakeasy bar is open, post one ongoing Bar Quickie notification whose rows open the bar links. That notification replaces the shopping list notification until the bar is closed.

When the bar is closed, watch the production shopping list. When it has anything on it, post a persistent notification. Check items off from that notification while filling the cart, then mark the checked lines purchased.

Production origin: `https://speakeasy.brianandkathi.com`. The only other host is the public bar-status relay `wss://mixology-relay.brian-952.workers.dev`. Do not change the website. Do not send a relay secret or call POST /publish.

## Package

`com.brian.shoppinglist`

```
com.brian.shoppinglist/
├── ShoppingListApp.kt
├── MainActivity.kt
├── data/           # AppStorage, BarApi (HttpURLConnection), shopping JSON, cookies
├── navigation/
├── notify/         # Notification policy, ongoing notification, action receiver
├── relay/          # Bar-status WebSocket and the foreground watcher
├── ui/screens/
├── ui/theme/       # Dark-only. Warm paper / amber accent
├── viewmodel/
├── work/           # 15-minute poll + boot reschedule
└── util/
```

## Bar API

- `POST /api/admin/login` with `{ "pin": "1234" }` (exactly 4 digits).
- 200 `{ "ok": true }` and `Set-Cookie`. Persist `mx_admin` and `mx_device` (path `/`). Send `Cookie: mx_admin=<value>; mx_device=<value>` on later calls.
- 401 `{ "error": "wrong" }`. 429 `{ "error": "locked", "retryAfter": <seconds> }`. 503 `{ "error": "config" }` or `{ "error": "unavailable" }`.
- Never store the PIN. Never log the PIN or cookie values. Do not auto-retry a wrong PIN. A lockout shows the server's `retryAfter`, not a guess.
- `GET` and `POST /api/admin/shopping`. POST is `Content-Type: application/json`. `Accept: application/json`. User-Agent `ShoppingList/1.0.0`.
- Success body: `{ "items": [ { "id", "label", "done", "doubleCheck" } ] }`, oldest first. `done` is checked off in the cart. `doubleCheck` means a bottle with that name is already on the shelf.
- POST `{ "id", "done" }` toggles a line. `{ "clear": "done" }` deletes every done line. `{ "label" }` adds (screen only, max 120, blank rejected). `{ "id", "remove": true }` removes one line (screen only).
- On 401 from the shopping API, clear `mx_admin` only. If the bar notification is up, cancel the sign-in nudge and remember that it is still needed. Otherwise cancel the shopping notification and post one non-ongoing notification: the list needs a sign-in.
- `GET /api/bar/status` needs no auth and no cookie. 200 `{ "open": boolean, "openUntil": string|null, "now": string }`. Trust `open` only. Do not compare `openUntil` to the device clock.
- 503, any other non-2xx, a body that is not a readable `open` boolean, or a network failure is unavailable, not closed. Keep the last successful `open` value in DataStore (`bar_open`). If that value was never stored, do not post the bar notification.

## Notification

Shopping list (only while the bar notification is not showing):

- Show the ongoing notification when `items` is not empty. Cancel it when the list is empty. Channel id `shopping_list`, importance default, name Shopping List. Content title stays Shopping List. Cart icon unchanged.
- Collapsed: `N to buy` plus a short comma list of labels still to buy, or `Ready to mark purchased` when every remaining line is done.
- Same notification id and `setOnlyAlertOnce(true)` while the list stays non-empty. A later empty-then-filled list is a new post and may alert. `setOngoing(true)` while it is showing.
- Expanded `DecoratedCustomViewStyle`: not-done first, then done, at most 6 rows, then a remainder row that opens the app. Checkbox toggles `done` via an explicit, not-exported broadcast. **Purchased** sends `{ "clear": "done" }` and is hidden when nothing is done.
- HTTP for actions is off the main thread. A failed shopping request leaves the previous shopping notification alone, unless this refresh is what takes the bar notification down and a list from earlier in this process can be shown again.

Bar Quickie (separate channel):

- Channel id `bar_quickie`, importance default, name Bar Quickie. One ongoing notification while the bar is open. Same id and `setOnlyAlertOnce(true)` for as long as it stays open. Cancel it on a successful `open: false`, with no replacement notification. The next close-then-open may alert again.
- Small icon is a white martini silhouette tinted with `#E53935`. Large icon is the same glass in that red, drawn from `ic_martini_large`.
- Collapsed text says the bar is open and that the links are here. The notification body opens the app. Expanded rows, in order, are browser `ACTION_VIEW` links, not app intents: Guest menu `/menu`, Stock `/admin`, Recipes `/admin/recipes`, Specs `/admin/ingredients`, Bar `/admin/establishment`, Featured `/admin/featured`, Decanters `/admin/decanters`, Shopping list `/admin/shop`.
- While this notification is posted, cancel the shopping notification and the sign-in nudge. A 503 (or other unavailable read) with a stored `open: true` keeps the bar notification and the shopping notification suppressed. A stored `open: false`, or no stored status, leaves the shopping rules in place. The sign-in nudge is posted again once when the bar closes if a 401 is still unresolved.

## Bar watch

`BarWatchService` is one `specialUse` foreground service so a bar opened on the PC posts Bar Quickie while the app is backgrounded. It is not exported, `START_STICKY`, and `stopWithTask="false"`. Start it from `MainActivity` while the app is in the foreground, from `BootReceiver` (the boot exemption is the receiver, not `Application.onCreate`), and from the 15-minute poll worker. Catch `ForegroundServiceStartNotAllowedException` and do not crash.

Call `startForeground` immediately, before the socket connects. If stored `bar_open` is true, that call uses the Bar Quickie links notification. Otherwise call `startForeground` and then `ServiceCompat.stopForeground(service, STOP_FOREGROUND_REMOVE)` in that same `onStartCommand`, and cancel the temporary notification before `onStartCommand` returns. Never post a "Bar is closed" or "Bar status" notification, and do not leave one up while the first refresh is in flight. While the bar is closed, or the status was never stored, the shade has no bar notification. The service and its WebSocket keep running with no visible notification. When a later refresh says the bar is open, call `startForeground` again with the links notification (same id, links, icons, and `bar_quickie` channel) and that transition alerts. If that promote throws `ForegroundServiceStartNotAllowedException`, still post the links notification with `NotificationManager`. When a later refresh says closed, or unavailable with no stored open, `stopForeground(STOP_FOREGROUND_REMOVE)` and cancel the links notification. An unavailable read that keeps stored `open: true` still shows the links notification. Do not stop the service or the socket when the bar closes.

The socket is `wss://mixology-relay.brian-952.workers.dev/ws?topic=bar:status` via OkHttp (client frames are masked). No cookie. Send the text frame `ping` at least every 30 seconds. If `pong` does not arrive within 10 seconds, the socket is dead. Reconnect with backoff from 1 second to 15 seconds, with jitter.

Relay messages are not the source of truth. A `notice` always calls `ShoppingRepository.refresh()`. A `hello` calls `refresh()` only when its `version` has not already been applied by this watcher (the first hello after the watcher starts always refetches). Ignore malformed messages. `GET /api/bar/status` still decides open or closed. While the socket is up, do not add a fast poll. While it is down, refresh about every 30 seconds.

## Polling

WorkManager unique periodic work every 15 minutes stays the backstop, network connected, `ExistingPeriodicWorkPolicy.UPDATE`. Do not make that job more frequent. Also refresh once after a successful sign-in, when the app resumes (signed in), and after each notification action (that POST is the refresh). Each of those loads the shopping list and reads bar status. Reschedule the worker on `BOOT_COMPLETED`. The watcher, not the 15-minute job, is what posts the bar notification when the PC opens the bar.

Permissions: `INTERNET`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_INSTALL_PACKAGES`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`. Ask for notification permission on Android 13+. If the user denies it, the screen and the worker still run; they just cannot post.

## Theme

Dark-only. Accent is paper / amber (`#E0B15A`), not the template purple.

## Do not add

Hilt, Room, Retrofit, or Firebase. HTTP stays `HttpURLConnection`, except the bar-status WebSocket, which uses OkHttp. New dependencies go in `gradle/libs.versions.toml`. JSON parsing uses `org.json` so JVM unit tests are not stuck on Android's stubs.

## Updates

On each activity start, check `GET https://api.github.com/repos/brian-and-kathi/bar-quickie/releases/latest` at most once every 24 hours (`User-Agent: ShoppingList`). If that check is not due, use the stored offer. A newer dotted version with an https `.apk` asset is offered. Later dismisses that version. Install downloads the apk into the cache and opens the package installer through the FileProvider (`${applicationId}.fileprovider`). A failed or missing release does not show a dialog on that automatic check. There is no manual check button.
