[Watch the HOLD// 1.0 trailer](https://viddler.com/fi4jVC)

<p align="center">
  <img src="docs/hold-banner.png" alt="HOLD//. One question before you scroll. Now on Android." width="100%">
</p>

<p align="center">
  <img alt="Platform: Android" src="https://img.shields.io/badge/platform-Android-black">
  <img alt="Version: 1.0" src="https://img.shields.io/badge/version-1.0-black">
  <img alt="Price: Free" src="https://img.shields.io/badge/price-free-black">
  <img alt="Status: Now on Android" src="https://img.shields.io/badge/status-now%20on%20Android-black">
</p>

HOLD// is a screen time app by **COCOBOY.K//**, made as a [Kryoto](https://kryo.to) community project. Set limits on the apps that eat your day. When you hit one, you do not get a boring "time's up" screen. You get Ask Telly.

Telly is Kryoto's pixel TV, and now he is your gatekeeper. He asks one question:

> **"What are you opening it for?"**

Answer honestly and he might grant you a **Pass**: timed, and sized to what you actually need. Say "just bored" and you get a **Hold**, and the app closes itself. Claim your friend sent you something? Show him the link.

## 1.0

Made by COCOBOY.K// as a Kryoto community project.

- Drag the timer by its digits. End a Pass on the timer, Today or its notification. The unused portion goes to a 30-minute bank for seven days per deposit. Borrowed and emergency time earn no deposits. On Today, tap Use vault, choose an app, turn the dial and tap Go. You can spend whole minutes directly, or ask Telly for extra time during Check In.
- Early finishes earn modest credit on the next decision. Credit fades after a day and expires after three days. Reworded repeats from yesterday, your night window and the once-daily ten-minute snooze can make Telly stricter.
- Telly chooses a timer or one video from your reason and evidence. When YouTube supplies a duration, your timer includes a two-minute margin. Optional notification access lets Android expose notifications. HOLD// queries only media sessions for playback matching and ignores notification bodies. The first identifiable playing title and duration lock the Pass. Other titles get 60 seconds per break and 120 seconds total. Two different other titles without a return end the Pass. Identifiable ads count toward grace instead. With no usable metadata the timer and End button still work.
- Halfway Focus coaching is optional. The Sunday recap shows recorded days only. Saved time means unused original Pass time returned early, before the bank cap. The recap stays in the app.
- The widget shows today’s usage, bank, most-used limit, active or paused Pass and a Focus shortcut.

## Features

| | |
| --- | --- |
| **Ask Telly** | Hit a limit, waving Telly pops over the app, then Check in or Exit |
| **Pass / Hold** | Earn timed access with a good reason, or get held and the app closes |
| **Focus** | Full-screen animated Kryoto backgrounds, four layouts, notch included |
| **Gradual decrease** | Telly tapers your limit down week by week toward your target |

- **Limits** per app or shared group, plus schedules for protected hours
- **Ask Telly** Check In with personality (Gentle, Blunt, Playful, Witty) and strictness from Lenient to Very firm: "No."
- **Pass or Hold** decisions, with a pullable Pass ticket and a live Pass notification
- **Evidence rule**: "my friend sent me something" needs the actual link before Telly grants a Pass
- **Quarter popups** at 1/4, 2/4 and 3/4 of your limit, and a **30 second wrap-up countdown**, so the limit never ambushes you
- **Live remaining-usage notification** while you are in a limited app
- **Focus sessions** in full-screen animated Kryoto backgrounds, with four layouts to pick from in onboarding: Center, Split, Minimal and Ring
- **Gradual decrease plans**: Telly tapers your limit down week by week toward your target, and adapts if you keep missing the step
- **Emergency Pass**: one per month, 24 hours, pausable. Spend it wisely.
- **Insights**: usage, Check Ins, Passes, Holds, sessions and Pass bank transactions
- Home-screen **widget** and Quick Settings **tile**
- A ton of micro-animations, ASCII wave transitions, haptics, and a Reduce Animation setting

## Telly's brain

You choose how Ask Telly thinks, in onboarding and in Settings:

| Mode | How it works |
| --- | --- |
| **Local model** | Runs on your phone, offline and private. Three levels: Low (Qwen3 0.6B), Mid (Gemma 3 1B) and High (Gemma 3 4B), picked with a slider. A bit dumber, works on most phones. |
| **API key** | Your own key, a smarter Telly. You can hit your usage limits. |
| **Both** | API key as standard, local model as automatic fallback. |

No built-in API key is shipped. The app fully works with no key, no account and no network in local mode.

## Privacy

- Your usage data stays on your phone
- No account, no backend, no ads, no subscription, no in-app purchases
- With a cloud model enabled, only your reason and the context you approved are sent
- Memory entries Telly keeps are viewable and deletable in the app
- JSON export and import for backup, and a full data wipe in Settings

## Setup

HOLD// needs a few Android permissions to do its job:

- **Usage access** to know how long you used an app
- **Accessibility** to notice when a limited app opens and detect clicks or scrolling for the idle prompt (app-limit enforcement only, it does not read window content, text or notifications)
- **Overlay** (required) for quarter popups, the countdown and waving Telly over the app you are using
- **Notifications** (required) for live timers, update alerts and media detection. Skipping this or overlay access requires an explicit warning.
- **Notification access** for optional media session matching. Without it, video Passes use a timer.
- **Battery optimisation exemption** so Android does not kill it in the background

If you use [Shizuku](https://shizuku.rikka.app/), onboarding offers **"Set it up for me"** and Telly attempts the standard grants, including notifications, notification access and battery optimisation where possible. After verification the next step opens automatically. Prefer control? **"Walk me through"** reviews every permission one by one. HOLD// also works without Shizuku, it just takes more taps.

## Navigation

- **Today** — Focus, active Passes, vault, weekly recap, limits and Emergency Pass
- **Limits** — daily and shared limits, schedules and gradual decrease plans
- **Insights** — weekly recap, usage periods and decision history
- **Ask Telly** — chat, AI mode, memory, personality, instructions and goals
- **Settings** from every tab — permissions, backup, About, What’s New, night hours, Focus, appearance, timer alerts and updates

## Building

Kotlin + Jetpack Compose, Material 3, single activity.

```bash
./gradlew assembleDebug
```

The debug APK installs on Android phones for sideload testing. Accessibility interception, overlay popups and live notifications should be tested on a real device.

## Status

HOLD// is in active development and **now on Android**. [Latest published version](https://github.com/COCOBOY-K/HOLD/releases/latest)

- Exit and Back wait for the goodbye wave before returning home. The limit menu stays closed until you reopen the app.
- Downloads show an ASCII meter, size, speed, Pause and Cancel.
- Live timers use plain text and only changed countdown digits flip in the app.
- Passes pause when you leave and resume when you return.
- Repeated or empty Check Ins trigger a Hold. Cooldowns block retries.
- Firm and Very firm require a specific task and evidence when needed.
- Focus remembers your app selection. Pick all limited apps in one tap.
- Updates now come from github.com/COCOBOY-K/HOLD.

## By COCOBOY.K//

Made by **COCOBOY.K//** as a Kryoto community project. Telly is Kryoto's mascot. The Teletext font is licensed for Kryoto use, so do not redistribute it outside Kryoto projects.

**HOLD//. One question before you scroll.**
