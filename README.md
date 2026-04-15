# SMS Budget India

`SMS Budget India` is a Kotlin + Jetpack Compose Android app that imports transaction-like SMS backups and turns them into an account-aware monthly budget view for Indian users.

## What it does

- Imports SMS backup XML files locally on-device instead of requesting inbox access.
- Looks for Indian transaction patterns such as `debited`, `credited`, `UPI`, `IMPS`, `NEFT`, card spend, and rupee amounts.
- Separates multiple accounts such as `SBI • 7788` and `HDFC Bank • 1234` from SMS sender and account hints.
- Tracks overall monthly expenses and income across all accounts, plus per-account summaries and recent monthly cashflow history.
- Uses an on-device Android LLM-first extraction flow for bank/account/amount parsing, with heuristic fallback only when the local model is missing or inference fails.
- Includes a settings menu for live-SMS permissions and model downloads.
- Supports horizontal month cards so past monthly cashflows can be browsed with a sideways drag.
- Deduplicates repeated SMS so the same salary or credit alert is not counted twice.

## Flavors

- `importSafe`: import-only build with no SMS permissions.
- `realtimeSms`: internal-testing build with `BroadcastReceiver`, `RECEIVE_SMS`, and `READ_SMS`.
  The receiver only enqueues new SMS quickly; WorkManager first does a fast heuristic ingest, then runs optional LLM refinement in the background to avoid broadcast ANRs.

## Project structure

- [`app/src/main/java/com/example/smsbudgetindia/MainActivity.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/main/java/com/example/smsbudgetindia/MainActivity.kt)
- [`app/src/main/java/com/example/smsbudgetindia/BudgetViewModel.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/main/java/com/example/smsbudgetindia/BudgetViewModel.kt)
- [`app/src/main/java/com/example/smsbudgetindia/data/IndianSmsParser.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/main/java/com/example/smsbudgetindia/data/IndianSmsParser.kt)
- [`app/src/main/java/com/example/smsbudgetindia/data/SmsBackupXmlParser.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/main/java/com/example/smsbudgetindia/data/SmsBackupXmlParser.kt)
- [`app/src/main/java/com/example/smsbudgetindia/data/BudgetAnalyzer.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/main/java/com/example/smsbudgetindia/data/BudgetAnalyzer.kt)
- [`app/src/main/java/com/example/smsbudgetindia/data/SmsBudgetRepository.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/main/java/com/example/smsbudgetindia/data/SmsBudgetRepository.kt)
- [`app/src/main/java/com/example/smsbudgetindia/llm/LiteRtModelDownloadManager.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/main/java/com/example/smsbudgetindia/llm/LiteRtModelDownloadManager.kt)
- [`app/src/main/java/com/example/smsbudgetindia/llm/LiteRtOnDeviceSmsExtractor.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/main/java/com/example/smsbudgetindia/llm/LiteRtOnDeviceSmsExtractor.kt)
- [`app/src/main/java/com/example/smsbudgetindia/ui/BudgetScreen.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/main/java/com/example/smsbudgetindia/ui/BudgetScreen.kt)
- [`app/src/realtimeSms/java/com/example/smsbudgetindia/realtime/IncomingSmsReceiver.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/realtimeSms/java/com/example/smsbudgetindia/realtime/IncomingSmsReceiver.kt)
- [`app/src/realtimeSms/java/com/example/smsbudgetindia/realtime/IncomingSmsProcessingWorker.kt`](/Users/amar/Documents/New%20project/android-sms-budget-india/app/src/realtimeSms/java/com/example/smsbudgetindia/realtime/IncomingSmsProcessingWorker.kt)

## Build notes

The project has been compiled in this environment with the Android Studio bundled JDK and local Android SDK.

To run it locally:

1. Open `/Users/amar/Documents/New project/android-sms-budget-india` in Android Studio.
2. Let Android Studio sync dependencies and install the app on a device or emulator.
3. Use `./gradlew assembleImportSafeDebug`, `./gradlew assembleRealtimeSmsDebug`, `./gradlew testImportSafeDebugUnitTest`, or `./gradlew testRealtimeSmsDebugUnitTest` from the project folder if you prefer the terminal.

## On-device Android LLM setup

This app now targets LiteRT-LM on Android instead of a remote endpoint.

Recommended starter model:

- `litert-community/Qwen3-0.6B`

Android runtime dependency used by the app:

- `com.google.ai.edge.litertlm:litertlm-android:0.10.0`

Expected default model location inside the app:

- `Android/data/com.example.smsbudgetindia/files/models/qwen3-0.6b.litertlm`

Optional `local.properties` overrides for development:

- `litert.modelPath=/absolute/path/to/qwen3-0.6b.litertlm`
- `litert.modelUrl=https://huggingface.co/.../Qwen3-0.6B.litertlm?download=true`
- `litert.backend=CPU`

If the model file is not present, the app falls back to heuristic parsing.
The settings menu also lets users opt into metered-network model downloads.

When account digits are missing from an SMS, the app now keeps a more conservative account identity by combining the detected bank with the message instrument type and sender channel, instead of collapsing everything under a single bank bucket.

## Privacy and policy note

- The default implementation keeps parsing on-device and does not send imported SMS data anywhere.
- With LiteRT-LM configured, SMS parsing stays on-device and does not require a cloud endpoint.
- The import-based flow avoids `READ_SMS`, which helps sidestep Play Protect and Play policy issues for direct inbox access.
- The `realtimeSms` flavor is intended for internal testing only. On-device restrictions and installer policy still apply to SMS permissions.

## Next ideas

- Add charts and recurring-expense detection.
- Let users exclude senders or mask account details before display.
- Add a settings screen for account aliases and LLM credentials instead of using `local.properties`.
