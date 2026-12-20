# Headless desktop

A headless session runs the Dextop desktop on its own virtual display and never
draws anything on the phone. The phone stays usable, and the desktop can be
watched and controlled from another computer with `scrcpy`.

This is useful for:

- driving Dextop from a PC without touching the phone screen;
- recording or streaming the desktop;
- keeping a long-running desktop alive while the phone is in another app;
- attaching the desktop to an already-connected monitor or cast display.

Two ways to start it are available:

- the **Dextop Display** picker in the app, which attaches the desktop to an
  existing display;
- the ADB broadcast hook, which can also create a brand-new display.

## Requirements

- A GitHub-distribution build of Dextop (`--flavor github`). The ADB broadcast
  hook refuses to run on Play builds. The in-app picker works on every build.
- Dextop's privileged access runtime (the normal setup on 1.5.0 and later), or
  an existing compatible privileged service.
- `adb` access to the phone for the broadcast hook, and optionally
  [scrcpy](https://github.com/Genymobile/scrcpy) 2.0 or later to view it.

## Build the APK on GitHub Actions

The repository ships a fork-friendly workflow that does not need a self-hosted
runner.

1. Fork or push the repository to GitHub.
2. Open the **Actions** tab, select **Headless APK** in the sidebar, and press
   **Run workflow**. You can also build it from the command line with the
   GitHub CLI:

   ```bash
   gh workflow run headless-build.yml
   ```

3. Wait for the run to finish, open it, and download the
   **dextop-headless-debug** artifact. It contains
   `app-github-debug.apk`.

The same APK can be built locally:

```bash
flutter pub get
flutter build apk --flavor github --debug --dart-define=DISTRIBUTION_CHANNEL=github
```

Install it with:

```bash
adb install -r build/app/outputs/flutter-apk/app-github-debug.apk
```

## Start a new headless display over ADB

```bash
adb shell am broadcast \
  -n moe.n4tsu.dextop/.HeadlessSessionReceiver \
  -a moe.n4tsu.dextop.action.START_HEADLESS \
  --ei width 1920 --ei height 1080 --ei density 240
```

Optional extras:

| Extra         | Default | Meaning                                              |
| ------------- | ------- | ---------------------------------------------------- |
| `width`       | `1920`  | Display width in pixels (480–7680).                  |
| `height`      | `1080`  | Display height in pixels (480–7680).                 |
| `density`     | `240`   | Display density in dpi (80–640).                     |
| `secure`      | `false` | Mark the display secure (screenshots are blanked).   |
| `decorations` | `false` | Request system decorations on the display.           |
| `displayId`   | `-1`    | Attach to an existing display instead of creating one. |

The display id is written to logcat under the `DextopHeadless` tag:

```bash
adb logcat -s DextopHeadless
# desktop ready display=12 1920x1080/240
```

Mirror it on the computer:

```bash
scrcpy --display-id=12
```

Starting again replaces the running session: the receiver stops the previous
desktop and waits for its cleanup before creating the new one.

## Attach to an existing display

Pass the display id of a connected monitor, cast target, or another virtual
display:

```bash
adb shell am broadcast \
  -n moe.n4tsu.dextop/.HeadlessSessionReceiver \
  -a moe.n4tsu.dextop.action.START_HEADLESS \
  --ei displayId 12
```

Dextop never automatically resizes, rotates, or removes a display it did not
create. When the session stops, that display stays connected. If the existing
display changes size or density while the session runs (for example a resizable
`scrcpy --flex-display` window), the desktop layout follows the new metrics
live. Physical and external displays keep their own home screen visible behind
Dextop's windows and bars, while virtual and overlay displays (such as a
`scrcpy --flex-display` window) draw Dextop's own wallpaper instead.

The resolution and DPI sliders in Book's quick settings temporarily change the
display used by the running session. They are allowed only after an explicit
user change and are restored when the session stops. On a brand-new headless
display Dextop draws its own desktop wallpaper as usual.

The same choice is available without ADB: open **Settings → Display** and select
**Dextop Display**. The choices are:

- **This display** (the default): runs the desktop on the display showing
  Dextop when you tap Start, so opening Dextop on a `scrcpy --flex-display`
  window and starting it keeps the desktop there. On the phone it behaves like
  a normal phone session.
- **Phone**: always runs the usual phone session.
- any other listed display, including public virtual displays created by tools
  such as `scrcpy`, an extended monitor, or a cast display. Choosing one runs
  the desktop there headlessly, preserving the home screen of physical displays
  and drawing Dextop's desktop wallpaper on virtual displays.

The choice is remembered and used by the next start, including **Recover** and
**Restart**.

## Stop the session

```bash
adb shell am broadcast \
  -n moe.n4tsu.dextop/.HeadlessSessionReceiver \
  -a moe.n4tsu.dextop.action.STOP_HEADLESS
```

The normal in-app **Stop** button and the quick-settings tile also stop a
headless session.

## Limitations

- The broadcast receiver is protected by `android.permission.DUMP`, which the
  ADB shell holds and ordinary apps do not. A non-GitHub build ignores the
  broadcast even if it is delivered.
- The desktop still needs Dextop's privileged runtime for display creation and
  windowing. Without it the broadcast logs a failure instead of starting.
- Headless sessions survive the phone lock screen, like Android Auto sessions.
- Android may still show the display in its own display settings while the
  session runs. It disappears when the session stops.
