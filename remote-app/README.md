# TV Remote (beta)

An Android phone app that works as a remote for Android TV and Google TV, made to match [my TV's home screen](../README.md).

![Dark mode, light mode, touchpad and number pad](../images/remote-app.jpg)

> **This is a beta.** I have only tested it with an emulated phone and a pretend TV on my PC, not on a real TV yet. Pairing and the basic buttons
> follow Google's own remote protocol. The Settings, Input and Live TV buttons are the ones most likely to act differently on your TV.

## Install it

1. On your Android phone (Android 8 or newer), download **TV-Remote.apk** from the
   [Releases page](https://github.com/AbdulwaliSaleem/tcl-tv-glow-up/releases) and open it.
2. Android may warn you about apps from outside the Play Store. Allow it for this one install, and switch the permission off again afterwards.
3. Turn the TV on, with the phone on the same Wi-Fi. Open the app and tap your TV.
4. Type the 6-character code the TV shows. You only do this once.

It doesn't need root or USB debugging, and nothing gets installed on the TV.

## What's in it

- A round pad, a swipe touchpad and a number pad
- Power, back, home, settings, input, volume, mute, channels, rewind, play/pause and fast forward. Hold a button for a long press or to repeat
- Shortcuts for YouTube, Netflix, Prime Video, PTV Sports and Live TV
- Typing on the TV with the phone's keyboard, which opens by itself when the TV asks for text
- Football photos that change every 10 minutes, and dark and light mode
- The same creamy click as the TV, a light vibration, and phone volume buttons that control the TV (each can be switched off)

## Good to know

- Turning the TV *on* only works if the TV stays on the Wi-Fi while it is off. Many don't.
- If the app can't find the TV, type its address in. It's in the TV's network settings.
- To change the app shortcuts, edit `APPS` in [`RemoteScreen.java`](app/src/main/java/com/tvglowup/remote/RemoteScreen.java) and build it again.

## Privacy

The app only uses your own Wi-Fi, to find your TV and control it, and sends nothing to the internet. It has no ads, accounts or tracking. The key it uses to pair is made on your phone and
stays there, and after pairing it only connects to that same TV.

## Build it yourself

You need a JDK (17 to 22) and the Android SDK (platform 34, build-tools 34), with `ANDROID_HOME` pointing at the SDK. In this folder, in PowerShell:

```powershell
.\gradlew.bat assembleRelease
```

On Mac or Linux, use `./gradlew assembleRelease`. The APK lands in `app/build/outputs/apk/release`. It is signed with your own debug key, so uninstall my version first.

`bash run-tests.sh` checks the connection code against a pretend TV. No phone or TV needed.

## Credits

- The message format comes from [androidtvremote2](https://github.com/tronikos/androidtvremote2) by tronikos (Apache 2.0). No code was copied; this app has its own version in Java.
- [Claude Code](https://code.claude.com/docs) wrote the code from my requests.
- Header photos: the same nine as the TV, listed with their authors and licences in [theme/CREDITS.md](../theme/CREDITS.md). **Changes made:** cropped for a phone,
  resized to 1080x800, sharpened, slightly more contrast. The app lists them under Options > Photo credits.
- Font: [Outfit](https://github.com/Outfitio/Outfit-Fonts), [SIL Open Font License](FONT-LICENSE-OFL.txt). Icons: [Material Icons](https://github.com/google/material-design-icons) (Apache 2.0).

The code is [MIT](../LICENSE). App names belong to their owners. This isn't affiliated with TCL, Google, or any app, player or club.
