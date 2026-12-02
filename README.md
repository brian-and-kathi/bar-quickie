# Bar Quickie

Android app for the Speakeasy bar at `https://speakeasy.brianandkathi.com`. The project folder is `bar-quickie` and the application id stays `com.brian.shoppinglist`.

While the bar is open, the app posts an ongoing **Bar Quickie** notification. Expand it for links: guest menu, stock, recipes, specs, the bar, featured, decanters, and the shopping list. Each row opens that page in the browser. The shopping notification (including the sign-in nudge) stays hidden while this one is up.

When the bar is closed and the shopping list has anything on it, the app posts an ongoing shopping notification. Check lines off from the notification while filling the cart, then tap **Purchased** to clear the checked lines. The in-app screen can also add and remove lines.

A status the server cannot give (HTTP 503 or a failed read) does not count as closed. The last successful open or closed answer is kept. Until one succeeds, the bar notification stays down.

Sign-in is a 4-digit admin PIN. The PIN is not stored. Session cookies (`mx_admin`, `mx_device`) live in DataStore. Bar open/closed needs no PIN. The FCM token is registered with the bar after sign-in and is not logged.

The bar sends a data push when it opens or closes, and when the shopping list changes. An open push posts the Bar Quickie links and schedules a local close at `openUntil`. That local close is how the 2:00 AM ET self-close switches back to the shopping notification, because that self-close does not send a push. A close push cancels the timer and shows the shopping notification again. A shopping push refreshes the list immediately.

The list and the bar status also refresh when the app opens, after sign-in, after a notification action, and about every 15 minutes while the device is online.

## Stack

- Kotlin, Jetpack Compose, Material 3
- Navigation Compose, ViewModel, StateFlow
- DataStore via `AppStorage`
- WorkManager for the 15-minute backstop poll and the `openUntil` auto-close
- Firebase Cloud Messaging for bar open/close and shopping-list pushes
- `HttpURLConnection` (no Retrofit, Hilt, or Room)
- Dark theme only

Package: `com.brian.shoppinglist`

## Build

`app/google-services.json` is required to build. It is the Firebase config for project `speakeasy-bar-push` and package `com.brian.shoppinglist`. The file is gitignored. Do not commit it.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Unit tests cover shopping JSON (including `doubleCheck` and error bodies), bar open/closed notification decisions (including 503, the eight links, and an FCM open/close driving that same policy), shopping notification copy and row order, cookie header formatting, FCM payload parsing, the open-until auto-close delay, push-token registration dedupe, and push-token request formatting.
