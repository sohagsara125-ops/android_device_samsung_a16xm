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

# A16 XM local AI assistant

The `assistant` Android app connects to an Ollama-compatible server over the local network.

1. Start Ollama on the LAN server and expose it on port `11434`.
2. Open the app and enter the server URL, for example `http://192.168.1.10:11434`.
3. Enter an installed Ollama model name, for example `qwen2.5:3b`.
4. Enable the app in Android Settings > Accessibility for Home, Recents, and Notifications actions.

The app only performs built-in, confirmed actions for `open <app name>`, `home`, `recents`, and `notifications`. Opening an app requires confirmation.
