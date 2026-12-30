# Free Android Face Liveness Detection SDK

[Download the Android AAR](https://github.com/identixia-IDV/free-face-liveness-android/releases/download/v1.0.0/identixia-face-liveness-android-1.0.0.aar) · [Demo project with SDK](https://github.com/identixia-IDV/free-face-liveness-android/releases/download/v1.0.0/face-liveness-android-demo-1.0.0.zip) · [SHA-256](https://github.com/identixia-IDV/free-face-liveness-android/releases/download/v1.0.0/SHA256SUMS.txt) · [Commercial Android Face SDK](https://github.com/identixia-IDV/identixia-face-android)

Use the camera to check for a live face or inspect a gallery image for signs of a print or screen replay. The Java demo shows a combined liveness score and three component scores. Video mode tracks results across frames.

**Free for personal and commercial Android apps.** No license key, account, activation or runtime internet connection. The AAR includes native inference and encrypted IXM models. See the [free SDK terms](LICENSE.md) for redistribution limits and [third-party notices](NOTICE.md).

| Requirement | Supported setup |
| --- | --- |
| Device | Android 7.0+ (API 24), ARM64 phone |
| Build | Android Studio, JDK 17, Android SDK Platform 36 |
| SDK | v1.0.0 · 12.7 MiB AAR · Java API callable from Kotlin |
| Demo | CameraX and photo picker · no NDK or CMake required |

## Run the demo

Download the **demo project with SDK** above and extract it, or clone this repository.

```sh
git clone https://github.com/identixia-IDV/free-face-liveness-android.git
cd free-face-liveness-android
```

Open the folder containing `settings.gradle` in Android Studio. Let Gradle sync, connect a supported device, select **app** and press **Run**. The clone downloads the pinned AAR from GitHub Releases on first sync and checks its SHA-256. The demo ZIP already includes it. Both need internet for uncached Android build dependencies.

You can also build, run unit tests and install from the project root with one device connected.

```sh
# macOS or Linux
./gradlew testDebugUnitTest assembleDebug installDebug
# Windows PowerShell
.\gradlew.bat testDebugUnitTest assembleDebug installDebug
```

## Evaluate liveness

1. Tap **Live camera**, allow camera access and center your face in even light. Wait for a stable result. Tracking needs at least five good frames and 0.6 seconds.
2. Repeat with a printed portrait and a replay on a second screen. Use **Gallery photo** to inspect texture, near and wide scores for a single image.
3. Compare real and replay scores under the same lighting. Record false accepts and false rejects separately. If the app asks you to move or find better light, correct the capture before counting a trial.

The demo uses a default 0.80 threshold. A live score is a model output, not a measured probability of authenticity. A still image cannot establish physical presence. This sample has no certified attack detection rate.

Use consenting participants and delete test data after evaluation. Avoid using the demo alone for high-stakes access decisions. See [face capture guidance](https://docs.identixia.com/facesdk/api/capture) and the [commercial Android liveness guide](https://docs.identixia.com/facesdk/products/android/android-liveness).

## Integrate the AAR

Copy [identixia-face-liveness-android-1.0.0.aar](https://github.com/identixia-IDV/free-face-liveness-android/releases/download/v1.0.0/identixia-face-liveness-android-1.0.0.aar) into `app/libs/`. In your app module's Groovy `build.gradle`, keep the IXM assets uncompressed and select supported ABIs.

```groovy
android {
    defaultConfig {
        minSdk 24
        ndk { abiFilters 'arm64-v8a' }
    }
    androidResources { noCompress += ['ixm'] }
}
dependencies {
    implementation files('libs/identixia-face-liveness-android-1.0.0.aar')
}
```

```java
import com.identixia.openface.liveness.FaceResult;
import com.identixia.openface.liveness.LivenessEngine;

// Run on a worker thread with an upright ARGB_8888 bitmap.
LivenessEngine sdk = LivenessEngine.get(context);
for (FaceResult face : sdk.analyze(bitmap, 1)) {
    if (face.quality != FaceResult.Quality.GOOD) continue;
    float score = face.liveness;
    boolean passesThreshold = face.isReal();
}
```

See the [demo source](app/src/main/java) for image handling, threading and result display. The SDK initializes on first use. Keep that work off the UI thread.

## Using recognition and liveness together

Both v1.0.0 AARs include the same ARM64 OpenMP library. Use Android API 26 or later and restrict the combined app to `arm64-v8a`. Merge the blocks below into your existing Android configuration to package one copy. If other libraries supply a different OpenMP build, resolve that version conflict first.

```groovy
android {
    defaultConfig {
        minSdk 26
        ndk { abiFilters 'arm64-v8a' }
    }
    packaging { jniLibs { pickFirsts += ['**/libomp.so'] } }
}
```

The two APIs run independently. Your application must decide how to handle capture quality, liveness and matching results.

## Troubleshooting

- **Download blocked or checksum mismatch** — Download the AAR manually from [v1.0.0](https://github.com/identixia-IDV/free-face-liveness-android/releases/tag/v1.0.0), verify the SHA-256 and put the file in `app/libs/`. Keep the original filename.
- **No matching ABI** — Check the device table above. A 32-bit Android system cannot load these libraries.
- **No face detected** — Use an upright image, remove glare and keep the entire face in the frame.
- **Model loading fails** — Keep all `assets/identixia/liveness/` entries in the APK. Use the AAR as shipped. Commercial models and grants are separate.

## More Identixia SDKs

For a second free demo, try [Android face recognition](https://github.com/identixia-IDV/free-face-recognition-android). If you need recognition and liveness in one commercial integration, start with the [Android Full guide](https://docs.identixia.com/facesdk/products/android/android-full).

| Goal | Resources |
| --- | --- |
| Evaluate commercial features | [Identixia Face SDK](https://github.com/identixia-IDV/identixia-face-sdk) · [Developer documentation](https://docs.identixia.com/facesdk/face-sdk) |
| Run a commercial sample | [Sample repository](https://github.com/identixia-IDV/identixia-face-samples) · [Project downloads](https://github.com/identixia-IDV/identixia-face-samples/releases) |
| Build for other clients | [iOS](https://github.com/identixia-IDV/identixia-face-apple) · [Flutter](https://github.com/identixia-IDV/identixia-face-flutter) · [React Native](https://github.com/identixia-IDV/identixia-face-react-native) |
| Evaluate browser or server integration | [Web SDK](https://github.com/identixia-IDV/identixia-face-web) · [Python SDK](https://github.com/identixia-IDV/identixia-facesdk-python) |
| Discuss a commercial deployment | [Request an evaluation](https://docs.identixia.com/document-sdk-samples-and-support/request-a-license-and-support) · [Contact support](https://docs.identixia.com/document-sdk-samples-and-support/contact-us) · [Identixia](https://identixia.com/) |

The commercial products have separate licensing and APIs. This free demo requires no evaluation license.
