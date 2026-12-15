# SenseShield

An Android app that helps people with autism recognise, avoid and manage sensory overload. It learns from the moments a person logs, estimates their current overload risk with an on-device AI model, and offers calming tools when risk is high. A caregiver mode lets a parent or teacher follow along.

All sensory data stays on the device. Backups are disabled (see [Privacy](#privacy)).

## Features

- **Onboarding (6 steps):** choose person or caregiver mode, name and colour, display theme, sensitivity to six trigger types, and preferred calming tools.
- **AI risk score:** a small TFLite network scores overload risk from 0 to 100% (Low, Moderate, High, Critical) using the time of day, recent events, event severity and the person's sensitivities. If the model cannot load, an equivalent rule-based formula is used instead.
- **Log a moment:** record a trigger (loud sounds, bright lights, crowds, touch, smell, sudden change), how bad it felt, where, and when.
- **Emergency Calm:** one tap opens a calming session with breathing, grounding, sound therapy (rain, ocean, forest, white noise, gentle music) and a countdown. It works from the lock screen.
- **Safe Space Quick Settings tile:** one tap from the notification shade to Emergency Calm. The tile lights up and shows "High risk" when the predicted risk is High or Critical.
- **History and export:** browse past events and export them as CSV.
- **Proactive alerts:** an hourly check can post a gentle heads-up when the current time slot is usually risky.
- **Caregiver mode:** PIN-protected dashboard to add patients and review their history and patterns. The 4-digit PIN is stored as a salted PBKDF2 hash, and 5 wrong tries lock the dashboard for 30 seconds, doubling each time up to 15 minutes. The lock survives closing the app.
- **AI insights (optional):** "Explain my patterns" and "What to do now" use the Groq API and need an API key.

## Requirements

- Android Studio (Narwhal or newer) with Android SDK 34, or a JDK 17+ and the Android SDK on the command line
- Android 5.0 (API 21) or newer to run. Android 14+ is recommended for testing; the tile has been verified there.

## Setup

1. Clone or open the project in Android Studio.
2. Make sure `local.properties` in the project root has your SDK path (Android Studio creates this):

   ```properties
   sdk.dir=C\:\\Users\\you\\AppData\\Local\\Android\\Sdk
   ```

3. (Optional) Enable AI insights by adding a free Groq API key from [console.groq.com](https://console.groq.com):

   ```properties
   groq.api.key=gsk_your_key_here
   ```

   `local.properties` is git-ignored, so the key is never committed. The key is compiled into the APK through `BuildConfig`, so anyone who gets your APK can extract it. For a public release, call Groq through your own backend instead. Without a key the app works normally and shows a "key needed" message when you tap the AI insight buttons.

## Build and run

From Android Studio, press Run. From the command line:

```powershell
.\gradlew.bat assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it on a connected device or emulator with `adb install -r`.

If `JAVA_HOME` is not set, point it at Android Studio's bundled JDK (`<Android Studio>\jbr`).

### Adding the Safe Space tile

Swipe down twice to open Quick Settings, tap the pencil (edit) icon, and drag **Safe Space** into the active tiles.

## Tests

```powershell
.\gradlew.bat testDebugUnitTest
```

Unit tests in `app/src/test` cover the rule-based scoring model, risk band thresholds and the tile's glow logic. They run on the JVM and need no device.

`app/src/androidTest` holds an instrumented smoke test, which needs a device or emulator:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

The TFLite inference path itself is not covered by automated tests yet.

## The AI model

`train_model.py` generates a synthetic dataset from published sensory-processing research, trains a small network (12 inputs, 32, 16, 8, then 1 sigmoid output) and exports it to TFLite.

```powershell
pip install tensorflow scikit-learn numpy pandas
python train_model.py
```

Copy the two output files into `app/src/main/assets/`:

- `sensory_overload_model.tflite`
- `model_metadata.json`

The 12 input features, all scaled 0 to 1, are listed in `model_metadata.json`. `SensoryRiskPredictor.java` builds the same vector on the device, so changing the features means changing both the script and that class.

**Important limitation:** the model is trained on synthetic data, not on clinical or real-user data. Treat its score as a gentle prompt, not a diagnosis or medical advice.

## Project layout

```
app/src/main/java/com/senseshield/
  ai/          risk predictor (TFLite + fallback), pattern analyser, Groq client
  database/    SQLite helper
  models/      User, SensoryProfile, SensoryEvent
  services/    Quick Settings tile, hourly alerts, noise monitor
  ui/          onboarding, home, calm, history, profile, help, caregiver screens
  utils/       constants, PIN hashing, accessibility helpers
train_model.py          model training and export
sensory_overload_model.tflite, model_metadata.json    latest trained model (copies live in app/src/main/assets)
```

## Privacy

- Profile and event data are stored in a local SQLite database and never leave the device, with one exception: when you use the optional AI insight buttons, a summary of recent events is sent to the Groq API.
- Android backup and device-transfer are disabled and every data domain is excluded, so no data is copied to Google Drive or a new phone automatically.
- The microphone permission is used only for the optional noise monitor.

## Status

Working prototype. Not yet done: a signed release build (minification is off), validation of the model on real data, and automated tests for the UI and database layers.
