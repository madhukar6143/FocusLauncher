# FocusLauncher — Android App

A replacement **home screen** with two slides:

- **Slide 1 — Apps:** before a session, shows your configured timed apps (e.g. Instagram
  5 min, YouTube 5 min, Photos 5 min). Pick up to 3, tap **Start session** → only those
  app buttons remain, each counting down. When a timer ends, that app is blocked. When
  **all chosen apps are used up**, the phone **locks** and the session resets — so the
  next unlock shows the chooser again.
- **Slide 2 — Emergency:** always-available apps (WhatsApp, Chase, YouTube Music,
  Spotify, Google Pay, Camera…). No timers, openable anytime.

Any app that's neither chosen nor emergency gets blocked during a session.

> Android only. Read the **"Return to normal / uninstall"** section before you start —
> it's easy, but you need to know the steps.

---

## Why it's a launcher (and what that means)

For the slides to appear on every unlock, FocusLauncher registers as a **Home app**.
Android won't let a normal app force itself onto your unlock screen (that's malware
behavior) — becoming the Home app is the legitimate, safe, removable way. It's how
minimalist launchers (Olauncher, Minimalist Phone) work.

"Lock" = screen off / lock screen. Android can't fully power off the phone on demand;
locking is the real equivalent.

---

## Build & run

Needs **Android Studio**: https://developer.android.com/studio (downloads the SDK itself).

1. Unzip `FocusLauncher.zip`.
2. Android Studio → **File → Open** → select the `FocusLauncher` folder. Let Gradle sync.
3. Phone: Settings → About → tap **Build number** 7× → Developer options → **USB debugging** on.
4. Plug in via USB, accept the debugging prompt, pick your phone in the top dropdown, **Run ▶**.

APK route: **Build → Build APK(s)** → `app/build/outputs/apk/debug/app-debug.apk` → copy to
phone, tap, allow unknown sources.

---

## First-time setup (on the phone)

Open **FocusLauncher** → tap **Setup**:

1. **Permissions:** grant **Usage access**, **Overlay**, and **Device admin**.
2. **Make this your Home screen:** tap **Choose home app** → pick **FocusLauncher** →
   choose **Always**.
3. **Timed apps:** **+ Add timed app** → pick Instagram, enter 5; repeat for YouTube 5,
   Photos 5.
4. **Emergency apps:** **+ Add emergency app** → add WhatsApp, Chase, YouTube Music,
   Spotify, Google Pay, Camera.

Now press Home (or lock+unlock). You'll see the two slides. Pick up to 3 on slide 1,
**Start session**, and use them until the timers run out.

---

## ⭐ Return to normal / Uninstall (IMPORTANT — easy, but do it in order)

Everything is reversible. There is **no account and nothing on any server** — it all
lives only on your phone. To go back to your normal phone:

Open FocusLauncher → **Setup** → scroll to **"Turn it off / uninstall"**, then:

- **Step A — End current session.** Stops the monitor/blocking immediately.
- **Step B — Change Home back to normal.** Opens Home settings; pick your phone's
  original launcher (e.g. "One UI Home", "Pixel Launcher", "Nova", etc.) as the home app.
  *This is the key step* — after this, your normal home screen is back.
- **Step C — Disable device admin.** Opens Security settings → Device admin apps →
  turn **FocusLauncher off**. (Android blocks uninstall while admin is on — this is
  normal for any admin app.)
- **Step D — Uninstall.** Opens FocusLauncher's app info → tap **Uninstall**.
  (Or long-press the icon → Uninstall.)

After Step B alone your phone already behaves normally again, even before uninstalling.

### If you ever get "stuck" and can't reach Setup
- Press **Home** — FocusLauncher's home screen has a **Setup** button at the bottom.
- Or open **Settings** directly (from the quick-settings gear, or app drawer) →
  **Apps → FocusLauncher**, and/or **Settings → Home/Default apps** to switch launcher.
- Worst case: **Settings → Apps → FocusLauncher → Force stop**, then switch launcher.
- Device admin can always be turned off in **Settings → Security → Device admin apps**.

Nothing here can permanently lock you out — it deliberately does **not** use the
un-removable "Device Owner" mode.

---

## Honest limitations

1. **Self-discipline tool.** You can open Setup and end the session, or switch launcher,
   anytime. That's intentional and safe.
2. **~1s timing granularity** — fine for minute-scale limits.
3. **Battery savers** (Xiaomi/MIUI, Samsung, OnePlus, Oppo, Vivo) can kill the monitor
   service → blocking stops. Set FocusLauncher to **Unrestricted battery** + enable
   **Autostart**. #1 cause of "it stopped working", common on India-market phones.
4. **Recents/links** may briefly show a blocked app before the block screen appears
   (within ~1s). It then kicks you back.

---

## File map

| File | Role |
|------|------|
| `HomeActivity` | The 2-slide home screen (launcher) |
| `AppsFragment` | Slide 1: choose ≤3 apps / launch chosen ones with countdown |
| `EmergencyFragment` | Slide 2: always-allowed apps |
| `MonitorService` | Counts time, blocks disallowed apps, locks when all used up |
| `BlockActivity` | Full-screen block → back to home |
| `SetupActivity` | Permissions, app config, set-as-home, **exit/uninstall steps** |
| `LockAdminReceiver` | Device-admin component for locking |
| `Store` | Saves config + live session in SharedPreferences |
"# FocusLauncher" 
