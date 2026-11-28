<div align="center">

<img src="docs/readme/logo.png" alt="Sideraven logo" width="160">

# Sideraven

### Zen-style vertical tabs for Firefox on Android tablets, and phones too

[![Latest release](https://img.shields.io/github/v/release/Dweep4269/sideraven?style=for-the-badge&labelColor=1B264F&color=EDF67D)](https://github.com/Dweep4269/sideraven/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Dweep4269/sideraven/total?style=for-the-badge&labelColor=1B264F&color=EDF67D)](https://github.com/Dweep4269/sideraven/releases)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-EDF67D?style=for-the-badge&labelColor=1B264F&logo=android&logoColor=EDF67D)](#install)
[![License: MPL-2.0](https://img.shields.io/badge/license-MPL--2.0-EDF67D?style=for-the-badge&labelColor=1B264F)](LICENSE)

[![Report a bug](https://img.shields.io/badge/Report_a_bug-1B264F?style=for-the-badge&logo=github&logoColor=EDF67D)](https://github.com/Dweep4269/sideraven/issues/new?template=bug_report.yml)
[![Request a feature](https://img.shields.io/badge/Request_a_feature-1B264F?style=for-the-badge&logo=github&logoColor=EDF67D)](https://github.com/Dweep4269/sideraven/issues/new?template=feature_request.yml)

[Screenshots](#screenshots) · [For Zen users](#for-zen-users) · [On your phone](#on-your-phone) · [Features](#features) · [Download](#download) · [FAQ](#faq) · [Build](#build-from-source) · [Support](#support-sideraven)

<img alt="Sideraven on a tablet, with the Sidebar down the side of the page" src="docs/readme/banner.png" width="100%">

</div>

Sideraven is a web browser made mainly for Android tablets, and (not so much) for phones. Most Android browsers are built for phones first and stretched onto tablets. Sideraven starts from the tablet. Your tabs move off the top of the screen into a column down the side, the way [Zen Browser](https://zen-browser.app) does it on the desktop. Essentials sit at the top of the Sidebar, your pinned tabs below them, and Spaces keep work, study and everything else apart. If you use Zen on your computer, Sideraven can sync your Spaces, Essentials and pinned tabs with it.

Under the hood it's a fork of [Iceraven](https://github.com/fork-maintainers/iceraven-browser), which is a fork of Firefox for Android, so it keeps Firefox's engine, add-ons and sync.

> [!WARNING]
> Sideraven is an early, independent project. Mozilla, Zen and the Iceraven maintainers don't make, endorse or review it. Expect bugs, and keep a backup of anything you can't lose. Sideraven has a backup feature for exactly that.

> [!NOTE]
> Sideraven is built with substantial help from AI coding tools. Every change is tested and reviewed before it ships.

### New in 1.3

- **Open tabs first in the Search Pop-up.** Typing an address or a page title puts matching open tabs above everything else, each naming its Space, with a "Go to" row for addresses.
- **Find any Sideraven setting.** Fenix's settings search now includes Sideraven's rows: type "sleep", "corner" or "memory" and land on the right row.
- **A first-run tour.** Three steps explain Spaces, Essentials and the Sidebar's modes; skip it or replay it from Sideraven Settings.
- **Media controls in the Sidebar.** The tab playing audio gets a compact row with play/pause, previous/next and a progress line; tapping it opens the tab. The row follows the playing tab, not the one on screen.
- **Updates & notes.** Sideraven checks GitHub for a newer release and shows its notes and download link in the same sheet; after an update it shows what changed. Reopen it from Sideraven Settings.
- **Rounded page corners.** 0–24dp, with presets and a slider (12dp by default). Look and feel → Corner radius.
- **A Share button in the Sidebar Address Bar.** Beside Back and Forward, using Android's share sheet with the page's URL and title.
- **Keyboard shortcuts for tabs and history.** Ctrl+Tab / Ctrl+Shift+Tab and Alt+Left / Alt+Right. (Thanks to Csaba Huszár.)
- **The Tab List opens on the tab you are on**, with a small pill when it is out of view.
- **Close to where you were.** Closing the selected tab lands on the most recently used tab in that Space.
- **Send to desktop when it can land**, with a failed upload kept queued and removable.

See every change in the [release notes](https://github.com/Dweep4269/sideraven/releases/latest).

---

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/readme/screen-expanded.png" alt="The full Sidebar in Expanded mode: Essentials at the top, the pinned tabs folded, and the open tabs below, beside a web page"></td>
    <td width="50%"><img src="docs/readme/screen-compact.png" alt="The Sidebar in Compact mode, pulled out over a full-screen page, with its handle at the edge"></td>
  </tr>
  <tr>
    <td align="center"><b>Expanded:</b> the whole Sidebar beside the page</td>
    <td align="center"><b>Compact:</b> full-screen pages, the Sidebar a swipe away</td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/readme/screen-collapsed.png" alt="The Sidebar in Collapsed mode: a narrow strip of site icons beside a web page"></td>
    <td width="50%"><img src="docs/readme/screen-search.png" alt="The search pop-up open over a page, with a matching open tab above suggestions and search engines"></td>
  </tr>
  <tr>
    <td align="center"><b>Collapsed:</b> just the icons, more room for the page</td>
    <td align="center"><b>Search pop-up:</b> suggestions, engines, your copied link</td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/readme/screen-fold.png" alt="Pinned tabs folded to the one on screen, with the stack mark and the count beside it"></td>
    <td width="50%"><img src="docs/readme/screen-sleep.png" alt="Sleeping tabs dimmed in the Tab List, with the active tab below"></td>
  </tr>
  <tr>
    <td align="center"><b>Folded pinned tabs:</b> the tab you're on, and how many are waiting</td>
    <td align="center"><b>Sleeping tabs:</b> dimmed, ready when you tap them</td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/readme/screen-tour.png" alt="The first-run tour over Sideraven Settings, explaining Spaces, Essentials and the Sidebar's modes"></td>
    <td width="50%"><img src="docs/readme/screen-updates.png" alt="The Updates &amp; notes sheet showing the 1.3.0 notes"></td>
  </tr>
  <tr>
    <td align="center"><b>The tour:</b> three steps, skippable and replayable</td>
    <td align="center"><b>Updates &amp; notes:</b> what changed, in the app</td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/readme/screen-settings-search.png" alt="Settings search showing Sideraven's rows with their category"></td>
    <td width="50%"><img src="docs/readme/screen-settings.png" alt="Sideraven Settings home, with an icon for each section"></td>
  </tr>
  <tr>
    <td align="center"><b>Settings search:</b> find any Sideraven row</td>
    <td align="center"><b>Sideraven Settings:</b> everything in one place</td>
  </tr>
  <tr>
    <td colspan="2" align="center"><img src="docs/readme/screen-media.png" alt="The Sidebar's media row for the tab playing audio, beside a web page" width="40%"></td>
  </tr>
  <tr>
    <td colspan="2" align="center"><b>Media controls:</b> the tab playing audio, from anywhere</td>
  </tr>
</table>

---

## For Zen users

Sideraven organises tabs the way Zen does, and if you use Zen on your computer, it keeps the two in step.

### Zen's way of organising tabs

- **Spaces.** Separate sets of tabs for work, study or anything else, each with a name, an icon and a colour. Pick the icon from Zen's own icon set or any emoji. Switch with a tap, or with `Ctrl+Alt+←` and `Ctrl+Alt+→`.
- **Essentials.** Up to 12 sites as icons at the top of the Sidebar, the same in every Space. `Ctrl+1` to `Ctrl+9` open the first nine.
- **Pinned tabs and folders.** Up to 12 sites per Space that stay put, grouped into folders if you like. Unload one to free memory and it reopens where you left it.
- **Zen's look.** Rounded tabs, Zen's muted colours and an accent colour of your choice.

### Zen Sync

Zen Sync keeps your Spaces, Essentials, pinned tabs and folders the same on Sideraven and on Zen, in both directions. It goes through the Firefox account you already use, so there's nothing extra to install or host.

- **Your first sync, your call.** Keep this device's Spaces separate, replace them with your computer's, or merge both. Merging shows what it will add to Zen before anything is uploaded.
- **Pick your Spaces.** Choose which of your computer's Spaces appear here. New ones you make on the computer wait until you turn them on.
- **Keep some Spaces local.** Mark a Space **Don't sync this space** and it stays on this device only.
- **Pick what syncs.** Spaces with their pinned tabs and folders, Essentials, and Space colours each have their own switch.
- **See your desktop tabs.** The tabs open in a Space on your computer show at the end of that Space as **On desktop**. Tap one to open it here. Nothing changes on the computer.
- **Send a copy to desktop.** Long-press a web tab in a shared Space and choose **Send to desktop**. A copy appears immediately at the top of **On desktop**, with a loading indicator while it uploads. Sending triggers an immediate sync and keeps the phone tab open. Zen receives the copy in the same Space when desktop next syncs; failed uploads stay queued for retry.
- **Syncs by itself.** When the app opens, every 5 minutes while it's open, and after you change something. Or turn that off and tap **Sync now**.

To set it up:

1. In Zen on your computer, sign in to your Firefox account and turn on Spaces syncing. If Zen doesn't show the option, set `services.sync.engine.spaces` to `true` in `about:config`.
2. In Sideraven, sign in to the same Firefox account from the top of **Settings**.
3. Turn on Zen Sync in **Settings > Sideraven > Zen Sync** and choose how the first sync goes.

To see desktop tabs or send copies to desktop, also set `zen.spaces-sync.normal-tabs` to `true` in Zen's `about:config`.

> [!NOTE]
> Zen Sync is Sideraven's own feature, not an official Zen one. If Zen changes how it stores Spaces, Sideraven stops writing to them until it catches up. It keeps reading, so nothing is lost.

---

## On your phone

<p align="center">
  <img src="docs/readme/phone-sidebar.png" width="35%" alt="The Sidebar pulled out on a phone, with Essentials, pinned tabs and the address bar at the bottom">
  <img src="docs/readme/phone-page.png" width="35%" alt="A web page filling a phone screen, with the Sidebar's handle at the edge">
</p>

On a phone the Sidebar stays out of the way until you want it, so the page gets the whole screen.

- **A handle at the edge.** Tap it or pull it to open the Sidebar. Hold it and slide it up or down to where your thumb rests.
- **Full-screen pages.** Move the address bar into the Sidebar and Firefox's toolbar goes away. Back, forward and reload come with it.
- **Your back gesture still works.** Swiping in from the edge to open the Sidebar is off on phones. Turn it on in **Settings > Sideraven > Sidebar** if you'd rather swipe than tap.
- **Split screen and foldables.** Sideraven picks its layout from the size of its window, so it changes when you resize it or unfold the phone.
- **Nothing left behind.** Spaces, Essentials, pinned tabs, the search pop-up and swipe-to-close all work the same as on a tablet.

Prefer Firefox's own tab tray on your phone? Turn off **Use the sidebar on phones** in **Settings > Sideraven > Sidebar**.

---

## Features

<table>
<tr>
<td width="50%" valign="top">

#### The Sidebar
- **Expanded** keeps the full Sidebar beside the page.
- **Collapsed** shrinks it to a strip of icons.
- **Compact** keeps it out of the way until you pull it from the screen edge or tap its handle. Hold the handle to move it up or down.
- **Media controls** for the tab playing audio, without leaving the page.
- Put it on the left or the right, and choose which buttons it shows.
- Spaces show as a **Header**: the Space's name above its pinned tabs, with a swipe to change Space. Or keep the row of Space icons.
- In Collapsed, drag to size Essentials and Pinned Tabs (**Arrange sidebar** in the ⋮ menu).
- `Ctrl+Shift+S` switches between the modes.

</td>
<td width="50%" valign="top">

#### Tabs
- `Ctrl+Tab` switches to the next open tab; `Ctrl+Shift+Tab` switches to the previous one, wrapping within the current Space and browsing mode.
- `Alt+Left` and `Alt+Right` go back and forward in the current tab's history.
- Swipe a tab toward the screen edge to close it.
- Drag tabs to reorder them, or onto Essentials to pin them.
- **Sleeping tabs:** tabs you haven't used for a while go to sleep on their own and reload where you left them. Or unload one yourself.
- **Fold pinned tabs** to the one you're on, and unfold them when you need the rest.
- Start the tab list from the bottom, so your newest tabs sit by your thumb.
- **The Tab List opens on the tab you're on**, with a pill when it's out of view.
- Your tabs from other devices are a tap away with **Synced tabs**.
- Private browsing switches instantly and gets its own Sidebar.

</td>
</tr>
<tr>
<td width="50%" valign="top">

#### Search and the address bar
- A pop-up search bar with suggestions, search engines, your copied link, QR scanning and voice search.
- **Open tabs come first** in the Search Pop-up, each naming its Space.
- **Share** the page from the Address Bar's navigation row.
- The address bar sits in the Sidebar, so the page gets the whole screen. Prefer Firefox's toolbar? Switch it in any mode that can show it.
- Swipe the address bar up for a new tab, or sideways to switch tabs.

</td>
<td width="50%" valign="top">

#### Make it yours
- **Space themes:** each Space tints the Sidebar with its colours, including Zen's gradients. The dividers between sections take the Space's colour too.
- **Darkest theme:** Firefox's black OLED theme, with your Space colour kept as the accent.
- A full-screen mode that hides Android's status and navigation bars.
- Row size, accent colour, animations and haptics.
- **Rounded page corners**, 0–24dp.
- **Find any setting** with Fenix's settings search, and **Updates & notes** in Sideraven Settings.
- **Icons across Sideraven Settings.**
- App icons, including a few made just for Sideraven.
- **Backup:** save your Spaces, Essentials, pinned tabs and settings to a file, and restore them on another device.

</td>
</tr>
<tr>
<td colspan="2" valign="top">

#### Everything from Iceraven
- Firefox's GeckoView engine, Firefox Sync and tracking protection.
- A longer add-on list than Firefox's, and `about:config`.
- Iceraven's telemetry removal. Sideraven adds no analytics of its own.

</td>
</tr>
</table>

---

## Download

<p align="center">
  <a href="https://github.com/Dweep4269/sideraven/releases/latest"><img src="https://raw.githubusercontent.com/Kunzisoft/Github-badge/main/get-it-on-github.png" alt="Get Sideraven on GitHub" height="70"></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Dweep4269/sideraven"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get Sideraven with Obtainium" height="70"></a>
</p>

| Where | Status |
|---|---|
| GitHub Releases | [![Latest release](https://img.shields.io/github/v/release/Dweep4269/sideraven?labelColor=1B264F&color=EDF67D)](https://github.com/Dweep4269/sideraven/releases/latest) |
| Obtainium | Tracks GitHub Releases: add `https://github.com/Dweep4269/sideraven` |
| Google Play | Not planned |

### Install

Sideraven runs on Android 8.0 or newer.

1. Download `sideraven-<version>-arm64-v8a.apk` from the [latest release](https://github.com/Dweep4269/sideraven/releases/latest). If your device is an older 32-bit one, take `armeabi-v7a` instead.
2. Open the file. When Android asks, let your browser or file manager install apps.

With Obtainium, tap the badge above, or tap **Add app** and enter `https://github.com/Dweep4269/sideraven`. Obtainium then tells you when an update is out.

Sideraven installs as `app.sideraven.browser`, a separate app from Firefox and Iceraven, so you can keep them side by side. Updates install over each other without losing your data.

### Verify your download

Every release is signed with Sideraven's own key. Its certificate's SHA-256 fingerprint is:

```
8F:D7:0E:28:D8:B8:14:80:D5:AA:D6:E6:95:C6:E0:96:2B:35:33:A1:34:56:62:17:E7:AE:E9:7A:B1:B7:A9:6C
```

Check it with `apksigner verify --print-certs sideraven-<version>-arm64-v8a.apk`, or with [AppVerifier](https://github.com/soupslurpr/AppVerifier) on the phone.

From 1.2 on, each release also has a `SHA256SUMS` file to check your download against.

---

## FAQ

<details>
<summary><b>Does it work on phones?</b></summary>

Yes. The Sidebar waits at the edge of the screen behind a handle, and pages can fill the whole screen. See [On your phone](#on-your-phone). To use Sideraven with Firefox's tab tray instead, turn off **Use the sidebar on phones** in **Settings > Sideraven > Sidebar**.
</details>

<details>
<summary><b>Do I need Zen?</b></summary>

No. Spaces, Essentials and pinned tabs work on their own. Zen Sync is only for people who also use Zen on a computer.
</details>

<details>
<summary><b>Can I keep using Firefox or Iceraven?</b></summary>

Yes. Sideraven is a separate app with its own data, so all three install side by side. Sign in to the same Firefox account to share bookmarks, history and passwords.
</details>

<details>
<summary><b>Do my add-ons work?</b></summary>

The add-ons that work in Iceraven work in Sideraven. Iceraven offers a longer list than Firefox, but not every add-on works on Android.
</details>

<details>
<summary><b>Why isn't it on Google Play?</b></summary>

Not planned. Sideraven is a small, independent project, and GitHub Releases with Obtainium covers updates.
</details>

<details>
<summary><b>Does it send data anywhere?</b></summary>

Sideraven keeps Iceraven's removal of Firefox's data collection and adds no analytics of its own. Firefox Sync and Zen Sync talk to Mozilla's sync servers only when you sign in and turn them on.
</details>

---

## Planned

These aren't in Sideraven yet:

- Split view, with two tabs side by side
- Searching your tabs from the Sidebar, and selecting several tabs at once
- Folders for ordinary tabs

---

## Build from source

<details>
<summary>Build Sideraven yourself</summary>

You need Linux (or WSL on Windows), JDK 17 and the Android SDK. The first build compiles Firefox's Android code, so it takes about an hour and 8 GB of memory.

```sh
git clone --recursive https://github.com/Dweep4269/sideraven
cd sideraven
./automation/iceraven/install-sdk.sh          # the Android SDK and NDK, in ~/android-sdk
./automation/sideraven/prepare.sh --release   # Iceraven's patches; the app's text says Sideraven
./gradlew app:assembleForkRelease -PversionName=1.0.0
```

The APKs land in `gradle/build/app/outputs/apk/forkRelease/`, unsigned. Android only installs a signed APK, so sign the one for your device with a key of your own:

```sh
keytool -genkeypair -keystore my-key.jks -alias me -keyalg RSA -keysize 4096 -validity 10000
apksigner=$(ls -d ~/android-sdk/android-sdk-linux/build-tools/*/apksigner | sort -V | tail -1)
"$apksigner" sign --ks my-key.jks --out sideraven.apk \
  gradle/build/app/outputs/apk/forkRelease/app-arm64-v8a-forkRelease-unsigned.apk
```

A build signed with your key can't update an official release, or the other way round. Uninstall one before installing the other.

To work on Sideraven itself, build the development app, Sideraven Dev, with `./gradlew app:assembleForkDebug`. It installs beside the release. Run Sideraven's tests with:

```sh
./gradlew -PtestBuildType=forkDebug -PsideravenTests app:testForkDebugUnitTest
```

Sideraven's own code lives in `app/src/main/java/pt/dweep/sideraven/`. Where it has to change Iceraven's files, the change is a short call marked `SIDERAVEN-HOOK`, so updating to a new Firefox version stays manageable. `./automation/sideraven/list-hooks.sh` lists them all.
</details>

---

## Get help

- Found a bug? [Report it](https://github.com/Dweep4269/sideraven/issues/new?template=bug_report.yml), with your Sideraven version and Sidebar mode.
- Have an idea? [Request a feature](https://github.com/Dweep4269/sideraven/issues/new?template=feature_request.yml).
- Contributions are welcome. For anything big, open an issue first so we can agree on the approach.

---

## Support Sideraven

Sideraven is free. If it's become your everyday browser and you'd like to say thanks, you can send a small donation by UPI. It helps me keep up with new Firefox versions and keep building features.

<p align="center">
  <img src="docs/readme/upi-qr.png" width="220" alt="UPI QR code for donations to Sideraven">
</p>
<p align="center">Scan the code with any UPI app, or pay to <code>s12142647-1@okhdfcbank</code>.</p>

---

## Credits

Sideraven builds on Mozilla's Firefox for Android, GeckoView and Android Components, and on the Iceraven fork. The Sidebar, Spaces and Essentials follow ideas from Zen Browser. The wordmark uses Space Mono by Colophon Foundry, under the SIL Open Font License. The A Short Hike app icon is a fan tribute to the game by adamgryu.

## Star History

<a href="https://www.star-history.com/?repos=dweep4269%2Fsideraven&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=dweep4269/sideraven&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=dweep4269/sideraven&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=dweep4269/sideraven&type=date&legend=top-left" />
 </picture>
</a>

---

<p align="center">
  <sub>Sideraven is licensed under the <a href="LICENSE">Mozilla Public License 2.0</a>. It isn't affiliated with Mozilla, Zen, Iceraven or the makers of A Short Hike. Firefox is a trademark of the Mozilla Foundation, and Sideraven uses no Mozilla or Zen logos.</sub>
</p>
