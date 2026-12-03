# heartis

An open-source, clean, dark-mode optical biometric heart-rate monitor for Android with 10-second signal stabilization and local CSV logging. Built in Kotlin using Android Studio.

---

## Features

* **Optical Heart-Rate Measurement:** Captures resting and post-activity pulse readings using the device's built-in biometric sensor.
* **10-Second Signal Stabilization:** Filters initial sensor noise for 10 seconds and provides haptic vibration feedback once a steady reading is locked.
* **Context Tagging & Reference Ranges:** Log elevated heart-rate reasons (such as workout, running, or illness) alongside built-in BPM reference ranges.
* **Local-First Privacy & CSV Export:** Stores timestamped readings exclusively on your device with a scrollable history list and one-tap CSV export—zero cloud sync, accounts, or internet permissions required.
* **Minimal Dark-Mode Interface:** High-contrast dark UI designed for low-glare reading and reduced battery draw.

---

## Device Compatibility

* **Primary Target Device:** Samsung Galaxy S9 (featuring dedicated rear optical heart-rate sensor hardware).
* **General Android Support:** Compatible with Android devices running **Android 8.0 (Oreo) / API 26** or higher equipped with a dedicated heart-rate sensor.

---

## Installation

### Option 1: Install via Pre-Built APK (Recommended)
1. Open the [**Releases**](../../releases) section on the right sidebar of this repository.
2. Download the latest `heartis-v1.0.0.apk` file to your Android phone.
3. Open the downloaded `.apk` file and allow **Install from unknown sources** for your browser or file manager if prompted.

### Option 2: Build from Source in Android Studio
1. Clone this repository:
   ```bash
   git clone [https://github.com/poornima_madhava/heartis.git](https://github.com/poornima_madhava/heartis.git)

---

## Disclaimer

`heartis` is intended for personal wellness and informational tracking only. It is not a medical device and should not be used for medical diagnosis, treatment, or clinical monitoring.

---

## Author

Developed by **Poornima Madhava**
