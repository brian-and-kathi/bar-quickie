# Shopping List

Android app that watches the Speakeasy bar shopping list at `https://speakeasy.brianandkathi.com`.

When the list has anything on it, the app posts an ongoing notification. Check lines off from the notification while filling the cart, then tap **Purchased** to clear the checked lines. The in-app screen can also add and remove lines.

Sign-in is a 4-digit admin PIN. The PIN is not stored. Session cookies (`mx_admin`, `mx_device`) live in DataStore.

The list is refreshed when the app opens, after sign-in, after a notification action, and about every 15 minutes while the device is online.

## Stack

- Kotlin, Jetpack Compose, Material 3
- Navigation Compose, ViewModel, StateFlow
- DataStore via `AppStorage`
- WorkManager for the 15-minute poll
- `HttpURLConnection` (no Retrofit, Hilt, Room, or Firebase)
- Dark theme only

Package: `com.brian.shoppinglist`

## Build

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Unit tests cover shopping JSON (including `doubleCheck` and error bodies), notification copy and row order, and cookie header formatting.
