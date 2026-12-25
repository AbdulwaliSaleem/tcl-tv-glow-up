# TCL TV glow-up

My TCL Android TV had a boring home screen, so I gave it a new one: football wallpapers that change every 10 minutes,
a creamy click on every button press, light and dark mode, and a live koi pond as the screensaver. No root, and it can be undone.

![Before and after](images/before-after.png)

![Dark mode, light mode, wallpapers and the screensaver](images/features.png)

## What's in it

| Feature | How it works |
|---|---|
| **Football wallpapers** | 9 photos (Ronaldo, Salah, Maradona, Liverpool, Mbappé, Messi, Pelé, Van Dijk, France), a new one every 10 minutes, each with a caption |
| **Creamy button sound** | Soft "thock" clicks for move, OK and back, made from pure maths in [`make_sounds.py`](scripts/make_sounds.py). [Listen](sounds/preview.wav) |
| **Light and dark mode** | A sun/moon button at the top right. Text, buttons and the shading on the photo all switch |
| **Bluetooth button** | At the top right, opens the TV's pairing screen for speakers, gamepads and remotes |
| **Live screensaver** | Koi Pond: a moving pond that follows the time of day, with ripples and rain |
| **Fixed remote buttons** | My Settings button did nothing on the new home screen, so it is mapped by its hardware code |

## New: a phone remote to match (beta)

![The remote app in dark and light mode, with the touchpad and number pad](images/remote-app.jpg)

An Android phone app with the same football photos, creamy click, and dark and light mode. It pairs with a code on the TV, so it doesn't need USB debugging.
**It's a beta: I haven't tested it on a real TV yet.** Get the APK from the [Releases page](https://github.com/AbdulwaliSaleem/tcl-tv-glow-up/releases),
and see [remote-app](remote-app/README.md) for the setup steps and the code.

## Credit first

This is built on **[CleanYourTV](https://github.com/Gathin23/cleanyourtv) by Gathin** (MIT), which provides the launcher and the tools that
talk to the TV. The Koi Pond screensaver is one of its add-ons, by [@nottoobright](https://github.com/nottoobright). I started from
[this free guide by @sanji.chien](https://docs.google.com/document/d/1GUjFPCyD-x_gBFwgiRkj3kLROd5eyaUWZJdxhNm51aY/edit), and
[Claude Code](https://code.claude.com/docs) wrote the code from my prompts, which are in [PROMPTS.md](PROMPTS.md).

My part is in this repo: the idea and testing, the theme, the sounds, light/dark mode, the Bluetooth button and the button fixes.

## Set it up

**You need:** a TV with Android TV or Google TV, a Windows PC on the same Wi-Fi, Git, Python 3, a Java JDK (17 to 22) and the Android SDK
(platform 34, build-tools 34). On Mac or Linux, use the `.sh` version of each script; see CleanYourTV's README.

### The easy way: let Claude Code do it

Do step 1 below, then paste the setup prompt from [PROMPTS.md](PROMPTS.md#set-it-up-on-your-tv) into Claude Code.

### By hand

**1. On the TV:** Settings > Device Preferences > About, press OK on **Build** seven times. Go back, open **Developer options** and turn on
**USB debugging** (and **Network debugging** if you see it). Note the TV's IP address under Network settings.

**2. On the PC,** in PowerShell. The commands use `192.168.1.50`; put your TV's address there instead.

```powershell
git clone https://github.com/Gathin23/cleanyourtv
git clone https://github.com/AbdulwaliSaleem/tcl-tv-glow-up
cd cleanyourtv
git checkout 2e51b2920d3c1162cdc1cbbcb760ff745a34e29a
python -m venv tools\venv
tools\venv\Scripts\python.exe -m pip install -r tools\requirements.txt
```

**3. Add my changes and install the home screen.** Accept "Allow USB debugging?" on the TV when it appears.

```powershell
git apply ..\tcl-tv-glow-up\launcher-patch\tv-makeover.patch
powershell -ExecutionPolicy Bypass -File launcher\build-and-install.ps1 -TvHost 192.168.1.50 -HomeKeyService
```

`-HomeKeyService` turns on an Android accessibility service on the TV. It sees remote button presses, which is how the sounds and the
button fixes work. Leave it out if you don't want that; everything else still works.

**4. Send the wallpapers and layout.**

```powershell
powershell -ExecutionPolicy Bypass -File tools\theme.ps1 -TvHost 192.168.1.50 ..\tcl-tv-glow-up\theme
```

**5. Add the live screensaver.**

```powershell
powershell -ExecutionPolicy Bypass -File addons\koi-pond\build-and-install.ps1 -TvHost 192.168.1.50
```

**6. Turn debugging off again.** Don't skip this: while it is on, other devices on your Wi-Fi may be able to reach the TV. Turn off USB and
Network debugging, revoke the authorisations, restart the TV, then check that this says the port is closed:

```powershell
tools\venv\Scripts\python.exe tools\adb-closed.py 192.168.1.50
```

## Make it yours

- **Apps in the dock:** edit `dock_apps` in [`theme/config.json`](theme/config.json), then repeat step 4.
- **Your own wallpapers:** put 1280x720 JPGs in `theme/wallpapers`, with captions in `captions.txt`. [`get_photos.py`](scripts/get_photos.py) and
  [`prep_photos.py`](scripts/prep_photos.py) are how I made mine.
- **A remote button that does the wrong thing:** `561` and `365` in `app_keys` are the codes from *my* remote. Find yours with
  [`watch_remote.py`](scripts/watch_remote.py), change them, then repeat step 4.
- **The sound:** change the numbers in `make_sounds.py`, copy the three `press_*.wav` files into `launcher/app/src/main/res/raw`, then repeat step 3.

## Problems I hit, and the fixes

| Problem | Fix |
|---|---|
| No "Network debugging" option on the TV | On my TCL, USB debugging alone also opened the network connection |
| C: drive nearly full | Moved the project and all the build tools to another drive |
| Settings button did nothing | The remote sends a code that Android has no name for. I captured the raw hardware code and mapped it |
| Settings button then opened HDMI 1 | The TV's log showed Settings opening, then the TV app taking over two seconds later. I had mapped a second button code to Live TV, which resumes the last input. Both codes now go to Settings |
| Blurry wallpapers | Started again from the largest originals, sharpened them, and removed one that was a blurry video frame |
| My photos had dark shading saved into them, which would have spoiled light mode | The launcher now paints dark or white shading over each photo itself, so one set of photos works in both modes |

## Good to know

- Tested on one TV: a TCL running Android 11 (board C06, 1 GB of memory). Other models may need changes.
- That TV draws its menus at 1280x720, so the wallpapers are made for exactly that size.
- Shorter animations make the menus feel quicker, but apps did not open faster when I measured it.
- Pop-up menus stay dark in light mode.

## Undo

Nothing is uninstalled. This brings the original home screen back (turn debugging on first):

```powershell
powershell -ExecutionPolicy Bypass -File ..\tcl-tv-glow-up\scripts\undo.ps1 -CleanYourTv . -TvHost 192.168.1.50
```

## Licence

The code is [MIT](LICENSE), like CleanYourTV. The photos have their own licences, listed in [theme/CREDITS.md](theme/CREDITS.md). App names and logos in the
screenshots belong to their owners. This project isn't affiliated with TCL, Google, or any player or club.
