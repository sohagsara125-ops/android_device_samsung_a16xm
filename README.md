# Android device tree for samsung SM-A166P (a16xm)

# How-to compile it:

- twrp-12.1 Manifest
```
    repo init --depth=1 -u https://github.com/minimal-manifest-twrp/platform_manifest_twrp_aosp.git -b twrp-12.1
```
 - Sync
```
    repo sync
```
 - Clone TheNoobDevs-Staging twrp tree
```
    git clone https://github.com/galaxy-a16/android_device_samsung_a16xm.git -b android-12.1 device/samsung/a16xm
```
 - Build
```
    export ALLOW_MISSING_DEPENDENCIES=true; . build/envsetup.sh; lunch twrp_a16xm-eng; mka recoveryimage
```
## Multidisabler
once in twrp go to advanced, terminal and type "multidisabler" to stop restoration of stock recovery

# Personal AI for A16 XM

The `assistant` Android app supports a free Gemini API tier and a local Ollama server.

## Gemini setup

1. Create a free API key in Google AI Studio.
2. Open the app and select **Gemini API**.
3. Enter the API key and keep `gemini-2.5-flash` as the model.
4. Use the **ছবি** button to attach an image for vision questions.
5. Use the **ভয়েস** button for Bengali speech input and spoken replies.

Gemini API usage is subject to Google's current free-tier limits and terms.

## Local Ollama setup

1. Start Ollama on a LAN server and expose it on port `11434`.
2. Select **Local Ollama**.
3. Enter the server URL, for example `http://192.168.1.10:11434`.
4. Enter an installed Ollama model name, for example `qwen2.5:3b`.

Press **ভয়েস** and speak supported actions in Bengali or English, such as “হোমে যাও”, “নোটিফিকেশন দেখাও”, “সাম্প্রতিক অ্যাপ দেখাও”, or “YouTube খোলো”. App launches ask for confirmation. Home, Recents, and Notifications actions require enabling the app in Android Settings > Accessibility.

The app only performs built-in, confirmed actions for `open <app name>`, `home`, `recents`, and `notifications`. Opening an app requires confirmation.
