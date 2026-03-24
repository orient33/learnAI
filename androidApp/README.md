# androidApp

Minimal Android (Kotlin + Jetpack Compose) app that streams model output from the local FastAPI proxy.

## Server

Start the Python server first:

```bash
cd ~/learnAI/py3-ai
. venv/bin/activate
uvicorn server.main:app --host 0.0.0.0 --port 8000 --reload
```

## Device networking notes

- **Android Emulator** can reach your computer via: `http://10.0.2.2:8000`
- **Real device** (recommended for dev): use USB port reverse:

```bash
adb reverse tcp:8000 tcp:8000
```

Then your phone can reach the server via: `http://127.0.0.1:8000`

## Configure base URL

Current default is in `ChatViewModel.kt`:

```kotlin
private val api = ChatApi(baseUrl = "http://127.0.0.1:8000")
```

## Build

You need Android SDK at:
- `ANDROID_SDK_ROOT=~/pro/sdk`

```bash
cd ~/learnAI/androidApp
ANDROID_SDK_ROOT=~/pro/sdk
./gradlew :app:assembleDebug
```
