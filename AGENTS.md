# Bar Quickie — Agent Instructions

Pure Android app (Kotlin, Jetpack Compose, Material 3) bootstrapped from `_template`.

The launcher name is **Bar Quickie**. The project folder is `bar-quickie`. The GitHub release repo is `brian-and-kathi/bar-quickie`. The application id `com.brian.shoppinglist`, FileProvider authority, and User-Agent stay as they are.

## Purpose

While the Speakeasy bar is open, post one ongoing Bar Quickie notification whose rows open the bar links. That notification replaces the shopping list notification until the bar is closed.

When the bar is closed, watch the production shopping list. When it has anything on it, post a persistent notification. Check items off from that notification while filling the cart, then mark the checked lines purchased.

Bar open/close and shopping-list changes arrive as FCM data messages. A 15-minute poll remains the backstop. Production origin: `https://speakeasy.brianandkathi.com`. Do not change the website.

## Package

`com.brian.shoppinglist`

```
com.brian.shoppinglist/
├── ShoppingListApp.kt
├── MainActivity.kt
├── data/           # AppStorage, BarApi (HttpURLConnection), shopping JSON, cookies, push-token sync
├── navigation/
├── notify/         # Bar Quickie and shopping notification policy, ongoing notification, action receiver
├── push/           # FCM payload, token policy, messaging service, auto-close plan
├── ui/screens/
├── ui/theme/       # Dark-only. Warm paper / amber accent
├── viewmodel/
├── work/           # 15-minute poll, openUntil auto-close, boot reschedule
└── util/
```

## Bar API

- `POST /api/admin/login` with `{ "pin": "1234" }` (exactly 4 digits).
- 200 `{ "ok": true }` and `Set-Cookie`. Persist `mx_admin` and `mx_device` (path `/`). Send `Cookie: mx_admin=<value>; mx_device=<value>` on later calls.
- 401 `{ "error": "wrong" }`. 429 `{ "error": "locked", "retryAfter": <seconds> }`. 503 `{ "error": "config" }` or `{ "error": "unavailable" }`.
- Never store the PIN. Never log the PIN, cookie values, or FCM tokens. Do not auto-retry a wrong PIN. A lockout shows the server's `retryAfter`, not a guess.
- `GET` and `POST /api/admin/shopping`. POST is `Content-Type: application/json`. `Accept: application/json`. User-Agent `ShoppingList/1.0.0`.
- Success body: `{ "items": [ { "id", "label", "done", "doubleCheck" } ] }`, oldest first. `done` is checked off in the cart. `doubleCheck` means a bottle with that name is already on the shelf.
- POST `{ "id", "done" }` toggles a line. `{ "clear": "done" }` deletes every done line. `{ "label" }` adds (screen only, max 120, blank rejected). `{ "id", "remove": true }` removes one line (screen only).
- On 401 from the shopping API, clear `mx_admin` only. If the bar notification is up, cancel the sign-in nudge and remember that it is still needed. Otherwise cancel the shopping notification and post one non-ongoing notification: the list needs a sign-in.
- `POST /api/admin/push-tokens` with `{ "token": "<fcm-token>", "platform": "android" }` registers the device. `DELETE /api/admin/push-tokens` with `{ "token": "<fcm-token>" }` removes it, best-effort, on explicit sign-out while the admin cookie is still valid.
- Register the current token after a successful PIN sign-in, from `FirebaseMessagingService.onNewToken`, and on app start or resume. Store the latest token locally so a token that arrives before sign-in is registered after sign-in. Skip the POST when the signed-in token already matches the one the server last accepted. A transient registration failure leaves shopping-list behavior alone. A 401 from push-token registration uses the same sign-in recovery as the shopping API. Clear the last-registered marker on 401 and on sign-out so the next sign-in registers again.
- `GET /api/bar/status` needs no auth and no cookie. 200 `{ "open": boolean, "openUntil": string|null, "now": string }`. Trust `open` only. A past `openUntil` on this response stays open. 503, any other non-2xx, a body that is not a readable `open` boolean, or a network failure is unavailable, not closed. Keep the last successful `open` value in DataStore (`bar_open`). Store `openUntil` when that instant is still in the future so the local auto-close can run. If `open` was never stored, do not post the bar notification.

## Notification

Shopping list (only while the bar notification is not showing):

- Show the ongoing notification when `items` is not empty. Cancel it when the list is empty. Channel id `shopping_list`, importance default, name Shopping List. Content title stays Shopping List. Cart icon unchanged.
- Collapsed: `N to buy` plus a short comma list of labels still to buy, or `Ready to mark purchased` when every remaining line is done.
- Same notification id and `setOnlyAlertOnce(true)` while the list stays non-empty. A later empty-then-filled list is a new post and may alert. `setOngoing(true)` while it is showing.
- Expanded `DecoratedCustomViewStyle`: server order (oldest first), including lines already checked, at most 6 rows, then a remainder row that opens the app. Checkbox toggles `done` via an explicit, not-exported broadcast. **Purchased** sends `{ "clear": "done" }` and is hidden when nothing is done.
- HTTP for actions is off the main thread. A failed shopping request leaves the previous shopping notification alone, unless this refresh is what takes the bar notification down and a list from earlier in this process can be shown again.

Bar Quickie (separate channel):

- Channel id `bar_quickie`, importance default, name Bar Quickie. One ongoing notification while the bar is open. Same id and `setOnlyAlertOnce(true)` for as long as it stays open. Cancel it on a successful close, with no replacement "bar is closed" notification. The next close-then-open may alert again.
- Small icon is a white martini silhouette tinted with `#E53935`. Large icon is the same glass in that red, drawn from `ic_martini_large`.
- Collapsed text says the bar is open and that the links are here. The notification body opens the app. Expanded rows, in order, are browser `ACTION_VIEW` links, not app intents: Guest menu `/menu`, Stock `/admin`, Recipes `/admin/recipes`, Specs `/admin/ingredients`, Bar `/admin/establishment`, Featured `/admin/featured`, Decanters `/admin/decanters`, Shopping list `/admin/shop`.
- While this notification is posted, cancel the shopping notification and the sign-in nudge. A 503 (or other unavailable read) with a stored `open: true` keeps the bar notification and the shopping notification suppressed. A stored `open: false`, or no stored status, leaves the shopping rules in place. The sign-in nudge is posted again once when the bar closes if a 401 is still unresolved.

FCM data messages are handled by `BarMessagingService` (`android:exported="false"`). There is no foreground service.

- `type=bar_status` and `status=open` applies the Bar Quickie open policy immediately. When `openUntil` is still in the future, schedule unique one-time work `bar_auto_close` (`ExistingWorkPolicy.REPLACE`) delayed until that instant. A parsed `openUntil` that has already passed closes locally and applies the closed/shopping policy instead.
- `type=bar_status` and `status=closed` cancels `bar_auto_close` and applies the closed/shopping policy immediately.
- `type=shopping_updated` refreshes the shopping list through the existing refresh path.
- Any other payload is ignored.

Speakeasy's 2:00 AM ET self-close does not send a push. The auto-close worker stores closed and applies the closed/shopping policy when the stored `openUntil` still matches the one the worker was scheduled with. On `BOOT_COMPLETED` and process start, reschedule that job when the stored `openUntil` is still in the future, and close locally when that time has passed. A stored open bar keeps the links notification posted across that restore.

`app/google-services.json` for Firebase project `speakeasy-bar-push` (package `com.brian.shoppinglist`) is required to build. It is gitignored. Never commit it.

## Polling

WorkManager unique periodic work every 15 minutes stays the backstop, network connected, `ExistingPeriodicWorkPolicy.UPDATE`. Do not make that job more frequent. Also refresh once after a successful sign-in, when the app resumes (signed in), and after each notification action (that POST is the refresh). A `shopping_updated` push refreshes immediately through that same path. Each of those loads the shopping list and reads bar status. On start, resume, and sign-in, read `GET /api/bar/status` so a missed push still corrects open/closed. Reschedule the worker on `BOOT_COMPLETED`.

Permissions: `INTERNET`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `REQUEST_INSTALL_PACKAGES`. Ask for notification permission on Android 13+. If the user denies it, the screen and the worker still run; they just cannot post.

## Theme

Dark-only. Accent is paper / amber (`#E0B15A`), not the template purple.

## Do not add

Hilt, Room, or Retrofit. HTTP stays `HttpURLConnection`. New dependencies go in `gradle/libs.versions.toml`. JSON parsing uses `org.json` so JVM unit tests are not stuck on Android's stubs.

Firebase Cloud Messaging is the exception: `firebase-messaging` via the Firebase BoM, plus the Google Services Gradle plugin (`com.google.gms.google-services`), for bar open/close pushes and shopping-list refresh pushes. Do not add other Firebase products.

## Updates

On each activity start, check `GET https://api.github.com/repos/brian-and-kathi/bar-quickie/releases/latest` at most once every 24 hours (`User-Agent: ShoppingList`). If that check is not due, use the stored offer. A newer dotted version with an https `.apk` asset is offered. Later dismisses that version. Install downloads the apk into the cache and opens the package installer through the FileProvider (`${applicationId}.fileprovider`). A failed or missing release does not show a dialog on that automatic check. There is no manual check button.
