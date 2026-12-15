<div align="center">

# 🛡️ SenseShield

**An Android app that uses on-device AI to help people with autism recognise, avoid and manage sensory overload.**

[![CI](https://github.com/bhavyabaweja/SenseShield/actions/workflows/ci.yml/badge.svg)](https://github.com/bhavyabaweja/SenseShield/actions/workflows/ci.yml)
![Platform](https://img.shields.io/badge/Android-5.0%2B-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Java-JDK%2017%2B-ED8B00?logo=openjdk&logoColor=white)
![TensorFlow Lite](https://img.shields.io/badge/TensorFlow%20Lite-on--device%20AI-FF6F00?logo=tensorflow&logoColor=white)

<img src="docs/hero.png" alt="SenseShield screenshots: AI risk score, logging a moment, Emergency Calm and the caregiver view" width="100%">

</div>

---

## Why this exists

Sensory overload is one of the hardest parts of daily life for many autistic people. Noise, bright lights, crowds or a sudden change of plan can build up until a meltdown or shutdown, and the build-up is often invisible to everyone until it is too late.

SenseShield helps by **learning each person's own patterns**. It records the moments that were hard, estimates the current risk of overload, nudges the person *before* it peaks, and puts calming tools one tap away, including from the lock screen. Parents and teachers get a PIN-protected view of what is happening and what helps.

## Highlights

| | |
|---|---|
| 🧠 **On-device AI risk score** | A small TensorFlow Lite network turns the time of day, recent events and the person's sensitivities into a 0–100% overload risk (Low / Moderate / High / Critical). It runs entirely on the phone, with no network needed. |
| 🆘 **Emergency Calm** | One tap opens a guided breathing exercise, with sound therapy (rain, ocean, forest, white noise, gentle music), visual grounding and a countdown. Works over the lock screen. |
| ⚡ **"Safe Space" Quick Settings tile** | One swipe from anywhere to Emergency Calm. The tile lights up and shows **High risk** when the model predicts trouble. |
| 📝 **Log a moment** | Record the trigger, how bad it felt, where, when and any notes, in a few big, emoji-led taps. |
| 🔔 **Proactive alerts** | A learned 24×7 pattern grid spots the times that are usually hard and sends a gentle heads-up beforehand. |
| 👪 **Caregiver mode** | A PIN-protected dashboard with weekly stats, a 7-day chart, recent moments, notes, and what calming tool works best. |
| ✨ **Optional AI insights** | "Explain my patterns" and "What to do now" use an LLM (Groq) to turn the data into plain-language suggestions. |
| 🎨 **Built to be calm** | Four themes (warm, cool, high-contrast, standard), soft colours and a data-stays-on-device promise. |

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/08-onboarding-welcome.png" width="200"><br><sub><b>Welcome</b></sub></td>
    <td align="center"><img src="docs/screenshots/10-onboarding-sensitivity.png" width="200"><br><sub><b>Personal sensitivities</b></sub></td>
    <td align="center"><img src="docs/screenshots/11-onboarding-tools.png" width="200"><br><sub><b>Preferred calming tools</b></sub></td>
    <td align="center"><img src="docs/screenshots/01-home.png" width="200"><br><sub><b>Home and AI risk score</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/02-log-moment.png" width="200"><br><sub><b>Log a moment</b></sub></td>
    <td align="center"><img src="docs/screenshots/03-history.png" width="200"><br><sub><b>History and CSV export</b></sub></td>
    <td align="center"><img src="docs/screenshots/04-emergency-calm.png" width="200"><br><sub><b>Emergency Calm</b></sub></td>
    <td align="center"><img src="docs/screenshots/05-caregiver-dashboard.png" width="200"><br><sub><b>Caregiver view</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/06-profile.png" width="200"><br><sub><b>Profile and themes</b></sub></td>
    <td align="center"><img src="docs/screenshots/07-quick-settings-tile.png" width="200"><br><sub><b>"Safe Space" tile, lit at High risk</b></sub></td>
    <td align="center"><img src="docs/screenshots/09-onboarding-mode.png" width="200"><br><sub><b>Person or caregiver mode</b></sub></td>
    <td align="center"><img src="docs/screenshots/05b-caregiver-notes.png" width="200"><br><sub><b>Notes for carers</b></sub></td>
  </tr>
</table>

<sub>Screenshots use fictional demo data for a made-up user.</sub>

## How the AI works

```mermaid
flowchart LR
    A["📝 Logged moments<br/>(trigger, severity, time)"] --> DB[("SQLite<br/>on-device")]
    P["🎚️ Sensitivity profile"] --> F
    DB --> F["12-feature vector<br/>(all scaled 0–1)"]
    F --> M{{"TensorFlow Lite<br/>12 → 32 → 16 → 8 → 1"}}
    M -- "risk 0–1" --> R["Risk band<br/>Low · Moderate · High · Critical"]
    M -. "if model unavailable" .-> RB["Rule-based fallback"] -.-> R
    R --> H["Home risk score"]
    R --> T["⚡ Safe Space tile glows"]
    DB --> PA["Pattern analyser<br/>24×7 frequency grid"] --> AL["🔔 Hourly proactive alert"]
    DB -. "optional, needs API key" .-> LLM["✨ Groq LLM insights"]
```

**The risk model.** `SensoryRiskPredictor` builds a 12-feature vector and runs a small neural network (`ml/train_model.py`, exported to TFLite and bundled in the app):

| # | Feature | # | Feature |
|---|---|---|---|
| 0 | time of day | 6 | smell exposure |
| 1 | is weekend | 7 | sudden-change exposure |
| 2 | noise exposure | 8 | events in last 1 h |
| 3 | light exposure | 9 | events in last 3 h |
| 4 | crowd exposure | 10 | average severity |
| 5 | texture exposure | 11 | overall sensitivity |

*Exposure* = the person's sensitivity to a trigger × how many recent events of that type. The model is trained on a **research-informed synthetic dataset** (60,000 samples) that encodes published findings on sensory processing in autism: time-of-day arousal curves, multi-trigger synergy and sensitivity subtypes (see [References](#references)). If the model cannot load, an equivalent rule-based formula takes over, so the app never goes without a score.

**Pattern analysis.** Separately from the neural network, `PatternAnalyzer` keeps a 24×7 grid of when events happen over the last 30 days. When a time slot is historically rough, a proactive notification is sent before it arrives.

## Security and privacy

- **Data stays on the device.** All profile and event data is in a local SQLite database. Android backup and device-to-device transfer are disabled and every data domain is excluded.
- **The only thing that can leave the phone** is a short text summary of recent events, sent to the Groq API *only* when the person taps one of the optional AI insight buttons.
- **Caregiver PIN:** stored as a **salted PBKDF2** hash (120,000 iterations, random 16-byte salt) and compared in constant time. PINs saved by older versions are upgraded automatically on the next unlock.
- **Brute-force protection:** 5 wrong PINs lock the dashboard for 30 s, doubling each time up to 15 min. The lock survives app restarts and uses the monotonic clock, so changing the phone's date does not bypass it.
- **No secrets in the repo.** The Groq key is read from the git-ignored `local.properties` at build time.

## Tech stack

| Area | Tools |
|---|---|
| App | Java, Android SDK 34 (min SDK 21), Material Components, ViewBinding, Activities and Fragments |
| On-device AI | TensorFlow Lite 2.16 (quantised 12→32→16→8→1 network), rule-based fallback |
| Model training | Python, TensorFlow / Keras, scikit-learn, NumPy, pandas |
| Storage | SQLite (`SQLiteOpenHelper`), SharedPreferences, FileProvider for CSV export |
| System features | `TileService` (Quick Settings), `AlarmManager` and notifications, lock-screen activity, runtime permissions |
| LLM (optional) | Groq API, `llama-3.3-70b-versatile`, over HTTPS |
| Quality | JUnit unit tests, GitHub Actions CI |

## Project structure

```
app/src/main/java/com/senseshield/
├── ai/          SensoryRiskPredictor (TFLite + fallback) · PatternAnalyzer · GroqApiClient
├── database/    DatabaseHelper (SQLite schema and queries)
├── models/      User · SensoryProfile · SensoryEvent
├── services/    CalmTileService · AlertScheduler / AlertReceiver · NoiseMonitor
├── ui/          onboarding · home · calm · history · profile · help · caregiver
└── utils/       PinHashUtils (PBKDF2) · PinLockout · AppConstants · accessibility helpers
app/src/main/assets/   sensory_overload_model.tflite + model_metadata.json
app/src/test/          unit tests (risk model, PIN hashing, lockout)
ml/                    train_model.py · requirements.txt (dataset generation + training + TFLite export)
docs/                  screenshots
```

## Getting started

**Requirements:** Android Studio (recent stable) with Android SDK 34, and JDK 17 or newer (the one bundled with Android Studio works).

```bash
git clone https://github.com/bhavyabaweja/SenseShield.git
cd SenseShield
```

1. Open the folder in Android Studio and let Gradle sync, or build from the command line:

   ```bash
   ./gradlew assembleDebug        # Windows: .\gradlew.bat assembleDebug
   ```

   The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

2. **(Optional) enable AI insights.** Get a free key at [console.groq.com](https://console.groq.com) and add it to `local.properties` in the project root, which is git-ignored:

   ```properties
   groq.api.key=gsk_your_key_here
   ```

   Without a key everything else works normally, and the AI insight buttons show a short "key needed" message. The key is compiled into the APK, so for a public release proxy the call through your own backend instead.

3. Run on a device or emulator (Android 5.0 and above; Android 14+ recommended).

**Add the Safe Space tile:** swipe down twice, tap the pencil (edit) icon and drag **Safe Space** into the active tiles.

### Run the tests

```bash
./gradlew testDebugUnitTest
```

33 JVM unit tests cover the rule-based scoring, risk-band thresholds, tile logic, PIN hashing (including the legacy upgrade path) and the lockout policy. They need no device or emulator.

### Retrain the model

```bash
cd ml
pip install -r requirements.txt
python train_model.py
```

Copy the two generated files into `app/src/main/assets/`, replacing the bundled ones. The feature order is defined in `model_metadata.json` and must match `SensoryRiskPredictor`.

## Limitations and roadmap

- ⚠️ **Not a medical device.** The model is trained on *synthetic* data informed by published research. It has not been validated on real users or clinically, so treat the score as a gentle prompt, not a diagnosis.
- The risk model is general. Personalising it from each user's own history (on-device learning) is the natural next step.
- The mic-based noise monitor uses a simple amplitude measure, not calibrated sound levels.
- Test coverage is focused on core logic. UI, database and instrumented tests are still to do.
- Roadmap ideas: wearable heart-rate input, Kotlin and Jetpack Compose migration, multi-language support, a release build with signing and minification, and a backend proxy for the LLM key.

## References

The synthetic data generator and risk factors are informed by:

- Marco et al. (2011), *Sensory processing in autism: a review of neurophysiologic findings*
- Baranek et al. (2006), *Sensory processing subtypes in autism*
- Green et al. (2013), *Sensory over-responsivity in ASD*
- Schmidt et al. (2018), *WESAD: wearable stress and affect detection* (arousal curve shapes)
- Kern et al. (2006), *Sensory processing in the everyday life of children with ASD*
