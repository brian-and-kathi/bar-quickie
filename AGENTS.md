# Shopping List — Agent Instructions

Pure Android app (Kotlin, Jetpack Compose, Material 3) bootstrapped from `_template`.

## Purpose

Watch the Speakeasy production bar shopping list. When it has anything on it, post a persistent notification. Check items off from that notification while filling the cart, then mark the checked lines purchased.

Production origin only: `https://speakeasy.brianandkathi.com`. Do not change the website. Do not point at any other host.

## Package

`com.brian.shoppinglist`

```
com.brian.shoppinglist/
├── ShoppingListApp.kt
├── MainActivity.kt
├── data/           # AppStorage, BarApi (HttpURLConnection), shopping JSON, cookies
├── navigation/
├── notify/         # Notification policy, ongoing notification, action receiver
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
- On 401 from the shopping API, clear `mx_admin` only, cancel the shopping notification, and post one non-ongoing notification: the list needs a sign-in.

## Notification

- Show the ongoing notification when `items` is not empty. Cancel it when the list is empty. Channel id `shopping_list`, importance default, name Shopping List.
- Collapsed: `N to buy` plus a short comma list of labels still to buy, or `Ready to mark purchased` when every remaining line is done.
- Same notification id and `setOnlyAlertOnce(true)` while the list stays non-empty. A later empty-then-filled list is a new post and may alert. `setOngoing(true)` while it is showing.
- Expanded `DecoratedCustomViewStyle`: not-done first, then done, at most 6 rows, then a remainder row that opens the app. Checkbox toggles `done` via an explicit, not-exported broadcast. **Purchased** sends `{ "clear": "done" }` and is hidden when nothing is done.
- HTTP for actions is off the main thread. A failed request leaves the previous notification alone.
- Do not use a foreground service.

## Polling

WorkManager unique periodic work every 15 minutes, network connected, `ExistingPeriodicWorkPolicy.UPDATE`. Also refresh once after a successful sign-in, when the app resumes, and after each notification action (that POST is the refresh). Reschedule on `BOOT_COMPLETED`. Do not poll faster than 15 minutes.

Permissions: `INTERNET`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_INSTALL_PACKAGES`. Ask for notification permission on Android 13+. If the user denies it, the screen and the worker still run; they just cannot post.

## Theme

Dark-only. Accent is paper / amber (`#E0B15A`), not the template purple.

## Do not add

Hilt, Room, Retrofit, or Firebase. HTTP stays `HttpURLConnection`. New dependencies go in `gradle/libs.versions.toml`. JSON parsing uses `org.json` so JVM unit tests are not stuck on Android's stubs.

## Updates

On each activity start, check `GET https://api.github.com/repos/brian-and-kathi/shopping-list/releases/latest` at most once every 24 hours (`User-Agent: ShoppingList`). If that check is not due, use the stored offer. A newer dotted version with an https `.apk` asset is offered. Later dismisses that version. Install downloads the apk into the cache and opens the package installer through the FileProvider (`${applicationId}.fileprovider`). A failed or missing release does not show a dialog on that automatic check. There is no manual check button.
