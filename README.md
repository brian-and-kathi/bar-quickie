# Shopping List

Android app that watches the Speakeasy bar shopping list at `https://speakeasy.brianandkathi.com`.

When the list has anything on it, the app posts an ongoing notification. Check lines off from the notification while filling the cart, then tap **Purchased** to clear the checked lines. The in-app screen can also add and remove lines.

Sign-in is a 4-digit admin PIN. The PIN is not stored. Session cookies (`mx_admin`, `mx_device`) live in DataStore.

The list is refreshed when the app opens, after sign-in, after a notification action, about every 15 minutes while the device is online, and when a shopping-list push arrives.

A bar open or close push posts a Bar status notification. Opening the bar schedules a local close at the push's `openUntil` time, which is how the 2:00 AM ET self-close is applied on the phone. The FCM token is registered with the bar after sign-in and is not logged.

## Stack

- Kotlin, Jetpack Compose, Material 3
- Navigation Compose, ViewModel, StateFlow
- DataStore via `AppStorage`
- WorkManager for the 15-minute poll and the bar auto-close
- Firebase Cloud Messaging for bar open/close and shopping-list pushes
- `HttpURLConnection` (no Retrofit, Hilt, or Room)
- Dark theme only

Package: `com.brian.shoppinglist`

## Build

`app/google-services.json` is required to build. It is the Firebase config for project `speakeasy-bar-push` and package `com.brian.shoppinglist`. The file is gitignored. Do not commit it.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Unit tests cover shopping JSON (including `doubleCheck` and error bodies), notification copy and row order, cookie header formatting, FCM payload parsing, the open-until auto-close delay, push-token registration dedupe, and push-token request formatting.
