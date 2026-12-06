# Native payment return

Implemented 6 December 2026 for Customer, Partner and Admin, Android and iOS.

The official `@capacitor/app` 8.1.2 plugin handles retained `appUrlOpen` events and cold-start `getLaunchUrl`. Each app registers its existing app ID as a distinct custom URL scheme. The bundled handler only accepts its own scheme, the `payment-return` host and a valid SSLCommerz reference. It uses the existing HTTPS app URL and Laravel session; no cookies, passwords, bearer tokens or payment-success flags are transferred. A recent payment return takes precedence over an old launch URL.

## Deploy the Laravel files together

Backend checkout is `D:/laragon/www/personal/lino_life`.

- `app/Services/NativePaymentReturn.php`
- `app/Services/SslCommerzService.php`
- `app/Http/Controllers/SslCommerzController.php`
- `routes/web.php`
- `resources/views/payments/native-handoff.blade.php`
- `resources/views/payments/native-result.blade.php`
- `public/js/native-payment-handoff.js`
- `public/js/registration.js` (follow-up browser Back synchronization fix)
- `public/css/native-payment-return.css`
- `app/Http/Controllers/Api/DocumentationController.php`
- `API.md`

After deploying, run `php artisan optimize:clear`. There is no database migration. The originating surface is stored in the existing payment JSON metadata. Rebuild/install the native apps as well. Old installed versions have no origin marker or URL handler; this feature applies to checkout initiated from the updated apps.

Ordinary browser checkout keeps its existing redirects. Native-origin success, failed verification, failure and cancellation offer an automatic app-opening attempt plus an explicit **Open LinoLife app** button and browser fallback. Browser gesture policies can block the automatic attempt. The resume route requires the current account, eligibility and the recorded app surface and reads the current server state. Existing 2FA, gateway verification, receipt deduplication, IPN and account permissions remain active. API clients keep their existing response contract and authenticated payment-status endpoint. Bearer-only API authentication is not converted into a WebView login.

## Native files changed in each repository

`package.json`, `package-lock.json`, `capacitor.config.ts`, `capacitor.config.json`, `www/native-payment-return.js`, Android manifest and startup-plugin injection, iOS Info.plist URL schemes and view-controller injection, and generated Capacitor Gradle/SPM/plugin assets. The existing Android back-button behavior is preserved by disabling the App plugin's optional back-button handler.

No additional Apple Developer capability is needed for these custom schemes. Open each iOS project on macOS, resolve the generated SPM dependencies and archive/build with its existing signing team. Existing app IDs stay unchanged.

## Validation and device checks

- Isolated Laravel callback/session suite passed 26 tests / 474 assertions, including every outcome across all three app surfaces, owner/eligibility checks, metadata preservation and standard browser flow.
- A full isolated API wallet checkout with a fake gateway passed. Repeated verified callbacks credited the wallet once and preserved the native return marker.
- Chrome cross-site callback tests passed success, unverified success, failure and cancellation without replacing the original browser session. No live writes or real payments were made.
- Native handler/bridge suites include valid warm/cold returns, duplicate and stale launch events, wrong schemes, invalid URLs and bundled platform wiring.

On a phone with an updated app and the deployed backend:

1. Sign in and start a sandbox checkout from the app. Complete payment and confirm it returns to the original app. If browser policy prompts, tap **Open LinoLife app**.
2. Repeat after closing the app while checkout is open. Check the cold-start destination and current server status.
3. Test fail and cancel. The app must never declare success from a URL, and must check status before offering another payment.
4. Sign out or switch accounts before returning. Sign-in/ownership checks must prevent disclosure to the wrong account.
5. Repeat callback/IPN delivery and verify one wallet credit or booking confirmation.
6. Start checkout from a normal browser and confirm it stays in browser.

For direct native link testing, use a real test payment reference belonging to the signed-in account:

```powershell
adb shell am start -W -a android.intent.action.VIEW -d "co.linolife.app://payment-return/SSL-ABCDEFGHIJKLMNOPQRST" co.linolife.app
```

Use `co.linolife.papp` or `co.linolife.aapp` for the other apps. For an iOS simulator, use `xcrun simctl openurl booted` with the corresponding scheme. Unknown, wrong-owner or wrong-surface references should be rejected.

Android debug APK compilation and local source/browser tests do not establish physical-device handoff or iOS runtime behavior. iOS compilation requires macOS/Xcode; device sandbox payment testing remains to be done. Nothing has been deployed to the live server by this change.

References: https://capacitorjs.com/docs/v8/apis/app and https://capacitorjs.com/docs/v8/config

Final checks: all three debug APKs built and their packaged origin markers, App plugin and payment handlers were verified. Native suites passed 78 tests in total. Payment handoff JavaScript passed three tests. Laravel payment tests passed 27 tests / 491 assertions. Follow-up JS suite repair: all 175 web JavaScript tests now pass, with zero failures or skipped tests. Dialog fixtures recognize both current close selectors; photo fixtures implement the file-input DOM contract and validate the configurable 25 MB default; picker fixtures use current viewport/outside-click behavior. The real picker also resynchronizes its display from restored native select values on pageshow. Existing assertion coverage remains active. This UI-only change does not alter API fields, server validation, authentication or payment behavior.
