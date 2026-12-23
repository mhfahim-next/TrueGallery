# True Gallery

An offline photo gallery for Android 11 and later: photos by date, folders, people, and search by
what is in a picture, in Bangla or English. The app has no internet permission; all processing
happens on the phone.

## Build

Open the folder in Android Studio, or run:

    ./gradlew :app:assembleDebug      # app/build/outputs/apk/debug
    ./gradlew :app:testDebugUnitTest

A release build needs your own signing key. It makes one APK per processor type: `arm64-v8a` for
nearly all phones, `armeabi-v7a` for old 32-bit ones.

## Where things are

| Folder (`app/src/main/java/com/truegallery/app`) | What it does |
|---|---|
| `data` | Reads photos from the phone (MediaStore) and stores results (Room) |
| `ml` | Runs the bundled models with ONNX Runtime |
| `people` | Groups faces into people |
| `search` | Known concepts, the Bangla word list, and ranking |
| `scan` | Background scanning of new photos |
| `edit` | Photo editor: crop, adjustments, filters, markup. Saves a copy; the original stays as it is |
| `ui` | Screens (Jetpack Compose) |

To teach search a new Bangla word, add it to `search/Concepts.kt`.

## Models (`app/src/main/assets/models`)

| File | Model | Licence |
|---|---|---|
| `yunet.onnx` | YuNet, finds faces | MIT |
| `sface.onnx` | SFace, compares faces (weights stored as float16) | Apache 2.0 |
| `clip_image.onnx`, `clip_text.onnx` | TinyCLIP ViT-40M/32, int8, split in two | MIT |

Full texts are in `app/src/main/assets/licenses`.
# TrueGallery
