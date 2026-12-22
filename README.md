# Glyph Flare

**A free app that gives each person their own light on the back of your Nothing Phone (2).** Mom is a heartbeat
around the ring. Jess is a sweep across the top arc. When your phone is face down on the table, you know who it is
before you pick it up, whichever app they used: texts, calls, WhatsApp, Instagram, Discord, Signal, Telegram,
email or anything else that shows the sender's name.

![Four phones side by side, each playing a different person's light](docs/lights.gif)

You design each light by tapping the parts of the phone you want to glow. The ring alone is six separate pieces,
and every piece can have its own style. It's free and open source, has no ads or account, and has no internet
permission, so your people and notifications never leave the phone.

| Your people | Tap a light, pick a style | Chain steps together | Person + keyword |
|---|---|---|---|
| ![List of people, each with their own light](docs/home.png) | ![Editor with the top arc selected and Sweep chosen](docs/editor.png) | ![A two-step light, camera first and then the strip](docs/sequence.png) | ![A rule that glows only when Jess says urgent](docs/keyword.png) |

*Screens and lights are drawn by the app's own code, with made-up sample people. They aren't photos of a phone.*

**[Install it](#install)** · [How to use it](#using-it) · [Build it yourself](#build-from-source)

## Why you might want it

- **Screen down, still in the loop.** Leave the phone face down and only look when it's someone who matters.
- **One person, one light.** The same light whether they text, call or message you in another app.
- **Only the urgent ones.** Give "Jess + urgent" its own light, so an emergency looks different from a meme.
- **Quiet when you want it.** Set quiet hours, and choose who still gets through.

## Features

- **Per-person lights.** Pick someone from your contacts, then design their light.
- **Works across apps.** Matches by phone number, contact name, or the other names they show up as
  (e.g. `Mom, Mama 💕, jess.k`). Optionally limit a person to specific apps.
- **Their name anywhere.** Optionally glow when their name appears in a notification's text too,
  such as a group chat message or "Missed call from Mom".
- **Zone-by-zone styles.** Tap any light on the phone drawing (each of the two camera lights, the slash, each of the six
  ring pieces, the strip, the dot) and give it its own style: Heartbeat, Breathe, Double tap, Flash, Glow, Fade,
  Orbit (ring), Rise (strip), Ping-pong (camera) or Sparkle. All zones play together. Select several zones
  at once to style them in one go.
- **Someone, a keyword, or both.** Light up for a person, for words like "urgent" or "delivered", or for
  "someone + keyword": only when that person's message contains one of the words (it beats their regular light).
- **Custom sequences.** Chain steps into one pattern, like "the ring flashes, then the strip rises".
  Each step has its own zones, styles and length.
- **Quiet hours.** A daily schedule with no lights (say 11 PM to 7 AM), separate from Do Not Disturb.
  Let chosen people or keywords through anyway.
- **Style suggestions.** One tap suggests a ready-made design that nobody else on your list is using,
  so everyone looks different. New people still start blank.
- **Keep glowing until I check.** Repeats every 15 seconds until you open or clear the notification (up to 10 minutes).
- **Everyone else.** An optional light for people who aren't on your list.
- **Respects Do Not Disturb.** Stays dark in DND, except for people you've allowed through.
- **Home screen widget.** Turn Glyph Flare on or off, pause it for an hour, or preview someone's light.
- **Private.** Everything stays on the phone. The app has no internet permission, opts out of Android
  cloud backup and phone-to-phone transfer, and never writes names to the system log.
  (This also means your lights don't move to a new phone automatically.)

## Requirements

- A **Nothing Phone (2)** running **Nothing OS 4 (Android 16)** or later.
  The app targets Android 16, where Nothing no longer requires a Glyph API key.
- Other Nothing phones aren't supported yet: the light layout is specific to the Phone (2).

## Install

1. Download `GlyphFlare.apk` from the [Releases](../../releases) page (or build it yourself, below) and open it
   on the phone. Allow "Install unknown apps" for your browser or Files app when asked.
2. Open **Glyph Flare** and tap **Allow notification access**, then switch Glyph Flare on.
   - If the switch is greyed out (Android blocks this for sideloaded apps): tap **App info** in Glyph Flare,
     tap the **⋮** menu at the top right, choose **Allow restricted settings**, then try again.
3. Allow notifications when asked. Glyph Flare keeps a silent "Glyph Flare is ready" notification so Nothing OS
   lets it drive the lights.
4. Recommended: **App info → Battery → Unrestricted**, so Nothing OS doesn't put it to sleep.

Tip: if Nothing's built-in Glyph notifications also flash for the same apps, turn those off in
**Settings → Glyph Interface** so only Glyph Flare's lights show.

## Using it

- **Add → Someone → Choose from contacts** fills in their name and number.
- **Other names**: how they show up in other apps, comma separated.
- **Apps**: *Any app* by default, or pick exactly which apps count for this person.
- **Their light**: tap an area on the phone drawing, then choose its style. Tap the camera lenses or the
  ring's middle to style the whole camera or ring at once.
- **Suggest a style no one else has**: fills the current step with a distinct design; tap again for another.
- **+ Then…**: adds a step that plays after the current one. Tap a selected step again to remove it.
- **How long**: Short, Medium or Long, per step.
- **Add**: choose *Someone*, *Keyword* or *Someone + keyword* at the top. Words are comma separated.
  Matching order: someone + keyword, then someone, then keyword.
- **Quiet hours**: switch on and tap the times to change them. "Glow during quiet hours" on a person or
  keyword lets it through.
- **Widget**: long-press the home screen → Widgets → Glyph Flare.

### If the lights don't respond

Glyph Flare shows a card on its home screen when the Glyph service refuses it. On Nothing OS 4 that
shouldn't happen. On older versions you can turn on Glyph developer mode for 48 hours from a computer:

```sh
adb shell settings put global nt_glyph_interface_debug_enable 1
```

The **Recent activity** log on the home screen shows what Glyph Flare matched and played, which helps
when a light doesn't fire.

## Build from source

The app is plain Java (Java 8 language level) built with the Android SDK command-line tools. No Gradle.

### 1. Install the tools

You need a JDK (17 or later), `aapt`, `dalvik-exchange` (dx), `zipalign`, `apksigner`, `curl` and `unzip`.
On Debian or Ubuntu:

```sh
sudo apt install openjdk-17-jdk-headless aapt dalvik-exchange zipalign apksigner curl unzip
```

You also need two Android platform jars. With the Android SDK's `sdkmanager`:

```sh
sdkmanager "platforms;android-36" "platforms;android-34"
```

The build uses android-36 for compiling Java and android-34 for `aapt`, because the Debian/Ubuntu `aapt`
can't read the API 36 resource table. The app still targets API 36.

### 2. Get Nothing's Glyph SDK

The Glyph Developer Kit isn't included here because Nothing hasn't published a license for it.
`fetch-sdk.sh` downloads it from
[Nothing-Developer-Programme/Glyph-Developer-Kit](https://github.com/Nothing-Developer-Programme/Glyph-Developer-Kit),
checks its checksum, and saves its classes as `libs/glyph-sdk.jar`. `build.sh` runs it for you if the jar is missing.

```sh
./fetch-sdk.sh
```

### 3. Build

```sh
export ANDROID_JAR=$ANDROID_HOME/platforms/android-36/android.jar
export AAPT_JAR=$ANDROID_HOME/platforms/android-34/android.jar
export KEYSTORE_PASS='choose-a-strong-password'
./build.sh
```

The signed app is written to `build/GlyphFlare.apk`. Install it with `adb install -r build/GlyphFlare.apk`
or copy it to the phone.

On the first build, `build.sh` creates a signing key in `glow.keystore` with the password you gave.
**Keep that file and password safe and reuse them for every build**: Android only installs an update over
the existing app if it's signed with the same key. You can point at a different keystore with `KEYSTORE`
and `KEY_ALIAS`; see `keystore.env.example`. Keystores are listed in `.gitignore` so they're never committed.

## How it works

- `GlyphListener` is a notification listener. It reads each notification's sender (the MessagingStyle sender,
  the title, attached contacts and phone numbers) and `Matcher` checks it against your list: phone number
  first, then exact name or nickname, then a whole-word match.
- `GlyphEngine` drives the lights through Nothing's Glyph Developer Kit (`com.nothing.ketchum`). It renders
  its own frames every 30 ms, setting each of the Phone (2)'s 33 light channels, so every zone can run its own style.
- `GlowService` is a foreground service, since Nothing only lets foreground apps control the Glyph lights.
- `GlyphGeometry` and `GlyphPreviewView` draw the Phone (2)'s light layout for the editor.
- Your list of people is stored privately on the phone (`Store`).

## Project layout

```
src/main/AndroidManifest.xml
src/main/java/app/glow/   App code
src/main/res/             Layouts, drawables, widget
build.sh                  Builds and signs build/GlyphFlare.apk
fetch-sdk.sh              Downloads Nothing's Glyph SDK into libs/
docs/                     Images for this README and the social preview
```

## At a glance

![Glyph Flare on a phone: your people, the light editor, a person + keyword rule and quiet hours](docs/phone-strip.png)

## Not affiliated with Nothing

Glyph Flare is an independent project. Nothing, Phone (2) and Glyph are trademarks of Nothing Technology Limited.
The Glyph Developer Kit is Nothing's. This repository's source doesn't include it: `fetch-sdk.sh` downloads it
from Nothing's repository. The prebuilt `GlyphFlare.apk` on the Releases page does contain the kit's classes,
as any app built with it must. Nothing hasn't published a license for the kit.

## Credits

Made by [Micah](https://github.com/micahfk) and [Claude](https://github.com/claude), Anthropic's AI assistant.

## License

[MIT](LICENSE)
