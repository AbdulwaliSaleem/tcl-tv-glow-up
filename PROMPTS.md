# The prompts

## Set it up on your TV

Turn on USB debugging on the TV first ([README, step 1](README.md#by-hand)). Then open Claude Code in an empty folder and paste this, with your details filled in:

```text
Set up the home screen from https://github.com/AbdulwaliSaleem/tcl-tv-glow-up on my TV.
My TV model is [YOUR TV MODEL] and its IP address is [YOUR TV'S IP ADDRESS].

1. Read that repo's README.md, then clone it and CleanYourTV (at the commit the README names) next to each other.
2. Check that this computer has Python 3, a JDK between 17 and 22, and Android SDK platform 34 with build-tools 34.
   Tell me what is missing and wait for my OK before installing anything.
3. Back up the TV's app list and settings first. Do not switch off any app without asking me.
4. Apply the patch, build and install the home screen, then send the theme. Ask me which apps I want in the dock.
5. Before turning on the button helper, explain what the accessibility service can see and ask me.
6. Add the Koi Pond screensaver.
7. Test Home, Back, Settings, Netflix and YouTube with me on the real remote. If one is wrong, find its code with
   scripts/watch_remote.py and fix it in theme/config.json.
8. Send me a screenshot, give me the undo command, then walk me through turning debugging off and check that the port is closed.
```

## How I built it

I started with [the free guide by @sanji.chien](https://docs.google.com/document/d/1GUjFPCyD-x_gBFwgiRkj3kLROd5eyaUWZJdxhNm51aY/edit), which uses
[CleanYourTV's PROMPT.md](https://github.com/Gathin23/cleanyourtv/blob/main/PROMPT.md). These are my own messages after that, with the spelling tidied:

1. **The start:** *[link to the guide]* "Read this. I want to modify my TCL Android TV's layout."
2. **Out of space:** "Can't we shift from the C drive to E?"
3. **Something nicer:** "I would like something fancier yet decent in the background. Can I send you a photo and you set it up, or a theme maybe? Also,
   what if we add a live wallpaper on the TV?"
4. **First bug:** "Not everything is working. I can't open Settings from my remote."
5. **The big one:** "Everything works fine, but I want you to optimise it even more so that it runs a bit faster, and also add a custom creamy sound effect when we
   press any button. Moreover, I want to edit the backgrounds with football ones, like Ronaldo with his Ballon d'Ors, Salah with his Premier League, or Messi with the
   World Cup. Add more like these, and make them change every 10 minutes. The screensaver is perfect."
6. **Too blurry:** "Fix this bad resolution. The images should be in 4K and very clear." (The TV's menus are 1280x720, so the fix was sharper originals.)
7. **Light and dark:** "Also add a dark and light mode, and add it on the top right."
8. **Second bug:** "When I press the Settings button, it takes me to HDMI 1."
9. **One more button:** "And add a Bluetooth button as well in the top right."
