<div align="center">

<img src="docs/readme/logo.png" alt="Sideraven logo" width="160">

# Sideraven

### Zen-style vertical tabs for Firefox on Android tablets, phones and foldables

[![Latest release](https://img.shields.io/github/v/release/Dweep4269/sideraven?style=for-the-badge&labelColor=1B264F&color=EDF67D)](https://github.com/Dweep4269/sideraven/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Dweep4269/sideraven/total?style=for-the-badge&labelColor=1B264F&color=EDF67D)](https://github.com/Dweep4269/sideraven/releases)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-EDF67D?style=for-the-badge&labelColor=1B264F&logo=android&logoColor=EDF67D)](#install)
[![License: MPL-2.0](https://img.shields.io/badge/license-MPL--2.0-EDF67D?style=for-the-badge&labelColor=1B264F)](LICENSE)

[![Report a bug](https://img.shields.io/badge/Report_a_bug-1B264F?style=for-the-badge&logo=github&logoColor=EDF67D)](https://github.com/Dweep4269/sideraven/issues/new?template=bug_report.yml)
[![Request a feature](https://img.shields.io/badge/Request_a_feature-1B264F?style=for-the-badge&logo=github&logoColor=EDF67D)](https://github.com/Dweep4269/sideraven/issues/new?template=feature_request.yml)

<a href="https://buymeacoffee.com/dweep"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" height="50" alt="Buy me a coffee"></a>

[See it in action](#see-it-in-action) · [On your phone](#on-your-phone) · [Screenshots](#screenshots) · [For Zen users](#for-zen-users) · [Features](#features) · [Download](#download) · [FAQ](#faq) · [Build](#build-from-source) · [Support](#support-sideraven)

<img alt="Sideraven on a tablet, with the Sidebar down the side of the page" src="docs/readme/banner.png" width="100%">

</div>

Sideraven is an Android browser built around a vertical Sidebar, for tablets, phones and foldables. On a tablet the Sidebar sits beside the page; on a phone it waits behind a handle at the edge, so pages get the whole screen. Instead of tabs stretched across the top, your tabs live in a column down the side, the way [Zen Browser](https://zen-browser.app) does it on the desktop. Essentials stay one tap away at the top, pinned tabs sit below them, and Spaces keep work, study and everything else apart. On phones, Split View works with up to three panes, the floating toolbar hides on scroll and the 3-dot menu scales to fit; foldables reflow as the window changes size. If you use Zen on your computer, Sideraven can sync your Spaces, Essentials and pinned tabs with it.

Under the hood it's a fork of [Iceraven](https://github.com/fork-maintainers/iceraven-browser), which is a fork of Firefox for Android, so it keeps Firefox's engine, add-ons and sync.

> [!WARNING]
> Sideraven is an early, independent project. Mozilla, Zen and the Iceraven maintainers don't make, endorse or review it. Expect bugs anywhere in the app, and keep a backup of anything you can't lose. Sideraven has a backup feature for exactly that.

> [!CAUTION]
> **Split View is new and can be buggy.** Panes can show the wrong page, flip focus, mis-size, blank out or need a restart, especially with three panes, top-down layouts, rotation or the experimental Canvas split and Dynamic canvas split. Turn on Automatic backup in Sideraven Settings → Backup for anything you can't lose.

> [!NOTE]
> Sideraven is built with substantial help from AI coding tools. Every change is tested and reviewed before it ships.

### New in 1.4

- **Split View, now on tablets and phones.** Drag a tab onto another and hold to open both side by side; drag onto a split group's middle to add a third pane, up to three panes on tablets and phones. Drag the divider to resize, drag it to an edge to pull a pane out of the split without closing its tab (the pane with the larger area stays in view), hold it for Expand, Close, Adjust and Add pane, and use Adjust or drag a pane onto another to move or swap panes. "Split with this tab" is in the tab menu; for a stacked layout use **Split below with this tab**.
- **Phones get the full set.** Phones get up to three panes, top-down splits, Add pane, Adjust and corner zones; drag a tab out of the Sidebar and the snap zones stay under your thumb. The floating toolbar hides on scroll, and the 3-dot menu's tiles and icons scale to the panel. Foldables reflow live as the window resizes.
- **Top-down splits and Canvas split (experimental).** Top-down splits stack pages; on phones and tablets turn on Dynamic canvas split from the divider handle menu to slide there too. Left-right Canvas split is always on for phones and can be turned on from the divider handle menu on tablets.
- **A floating Zen toolbar.** The browser toolbar is a rounded pill with an inset URL capsule and line icons, themed for light, dark, Private, Darkest and Space colours. It hides on scroll on tablets and phones and sits above split panes. The Sidebar Address Bar is unchanged.
- **A new 3-dot menu and matching search.** The 3-dot menu opens from its button as a floating panel with a tile grid and plain icon rows. Tap the pencil to rearrange tiles and rows by drag, then Done; on phones the tiles and icons scale to the panel. The Search Pop-up and Sidebar menus (tab long-press, pinned tabs, Essentials, folders and Spaces) share the same panel style.
- **Link menus and a new tab prompt.** Long-press a link or image to open its actions in the same rounded panel as the Sidebar menus. Opening a link in a background tab shows a rounded "New tab opened" prompt with a Switch button, matching the Undo prompt.
- **Fast tab scrubbing.** When the Tab List has enough tabs to scroll, a small pill sits on its inner edge in the lower half for thumb reach. Hold the pill (or the larger hidden area around it) until it buzzes, slide up or down to scrub through tabs, and release to select; the bubble shows the page title, or the site address when the title is empty. Holding around it does not start a tab drag or menu. Turn off Fast tab scrubbing in Sideraven Settings.
- **Search the site you are on.** On a web page, the Search Pop-up offers a Search row for the current site above suggestions, using the site's own search when the address shows one or your search engine.
- **Automatic backups.** In Sideraven Settings → Backup, turn on Automatic backup and pick a folder. Sideraven saves at most once a day when your data changes, keeps the newest 3, 5 or 10 backups, and shows the last backup or failure.
- **First-use tips and consistent haptics.** Short non-blocking bubbles explain Split View, the divider menu and Adjust, the Canvas strip, the menu pencil and tab scrubbing once each; replay them in Sideraven Settings. One shared set of light buzzes marks drag ticks, holds, thresholds and drops, following the Haptic feedback setting.
- **Also in 1.4:** Close all tabs at the bottom of every tab's long-press menu (keeping pinned tabs and Essentials, with Undo); pin address edits for Essentials and pinned tabs; **Skip Collapsed when cycling modes** in Sideraven Settings; full screen hides the Sidebar and frame and can keep rounded corners (system-bar hiding is tablets only). See every change in the [release notes](https://github.com/Dweep4269/sideraven/releases/latest).

Sideraven's core features stay: Spaces, Essentials, pinned tabs and folders, Zen Sync, **Updates & notes** (Sideraven checks GitHub for a newer release and shows its notes and download link in the sheet, then opens with what changed after an update), the first-run tour, settings search, media controls, backups and Private browsing. Their screenshots are below in [Screenshots](#screenshots), and the full list is in [Features](#features).

---

## See it in action

<p align="center"><b>On your phone</b></p>

<table>
  <tr>
    <td width="33%" align="center"><img src="docs/readme/demos/phone-split.gif" alt="Phone: Split below with this tab opening a top-down split, with the floating toolbar hiding on scroll"><br><b>Phone · Split below:</b> stacked panes from the tab menu, with the toolbar hiding on scroll</td>
    <td width="33%" align="center"><img src="docs/readme/demos/phone-drag-split.gif" alt="Phone: dragging a tab out of the Sidebar to open a top-down split"><br><b>Phone · Drag to split:</b> drag a tab out of the Sidebar; the snap zones stay under your thumb</td>
    <td width="33%" align="center"><img src="docs/readme/demos/phone-scrub.gif" alt="Phone: holding the scrub pill and sliding through tabs in the Sidebar"><br><b>Phone · Tab scrubbing:</b> hold the edge pill, slide through tabs and release to select</td>
  </tr>
</table>

<p align="center"><b>On your tablet</b></p>

<table>
  <tr>
    <td width="50%" align="center"><img src="docs/readme/demos/tablet-split.gif" alt="Tablet: dragging a tab out of the Sidebar to open Split View, then resizing the divider and pulling a pane out so its tab stays open"><br><b>Tablet · Split View:</b> drag a tab out of the Sidebar to split, resize the divider and pull a pane out without closing its tab</td>
    <td width="50%" align="center"><img src="docs/readme/demos/tablet-canvas.gif" alt="Tablet: Split View tour with the divider handle menu, Canvas split, Add pane and three panes"><br><b>Tablet · Split View tour:</b> the divider handle menu, Canvas split, Add pane and a third pane</td>
  </tr>
  <tr>
    <td colspan="2" align="center"><img src="docs/readme/demos/tablet-scrub.gif" alt="Tablet: holding the scrub pill on the edge of the Tab List and sliding through open tabs" width="50%"><br><b>Tablet · Tab scrubbing:</b> hold the pill on the edge of the Tab List, slide through tabs and release to select</td>
  </tr>
</table>

---

## On your phone

<p align="center">
  <img src="docs/readme/phone-split.png" width="35%" alt="Split View below with this tab on a phone: Wikipedia's Crow page and Bird intelligence stacked top and bottom">
  <img src="docs/readme/phone-3dot-menu.png" width="35%" alt="The 3-dot menu on a phone: tiles and icons scaled to fit the panel, with the pencil to rearrange them">
</p>

<p align="center">
  <img src="docs/readme/phone-tab-menu.png" width="25%" alt="A tab long-press menu on a phone with Split with this tab and Split below with this tab">
</p>

Phones are an equal citizen in Sideraven, not an afterthought. The Sidebar stays out of the way until you want it, so the page gets the whole screen, and the same Spaces, Essentials and open tabs are there when you open it.

- **A handle at the edge.** Tap it or pull it to open the Sidebar. Hold it and slide it up or down to where your thumb rests.
- **Full-screen pages.** Move the address bar into the Sidebar and Firefox's toolbar goes away. Back, forward and reload come with it.
- **Your back gesture still works.** Swiping in from the edge to open the Sidebar is off on phones. Turn it on in **Settings > Sideraven > Sidebar** if you'd rather swipe than tap.
- **Split screen and foldables.** Sideraven picks its layout from the size of its window, so it changes when you resize it or unfold the phone.
- **Split View on phones.** Drag a tab onto another and hold to split; phones get the same up-to-three-pane splits, top-down layouts, divider menu, Adjust overlay and Add pane picker as tablets. Dragging a tab out of the Sidebar tucks the Sidebar away and keeps the split snap zones under your thumb. Left-right splits use Canvas split (always on for phones), so the other page waits as a narrow strip at the edge to tap or drag; top-down splits can turn on Dynamic canvas split from the divider handle menu.
- **Menus made for the phone.** The 3-dot menu panel scales its tiles and icons to the phone; the Search Pop-up, Sidebar menus and link menus share the same panel.
- **Toolbars step aside.** The floating toolbar hides on scroll on phones too, so full-height pages and split panes get the room.
- **Nothing left behind.** Spaces, Essentials, pinned tabs, **Updates & notes**, the search pop-up, tabs from other devices and swipe-to-close all work the same as on a tablet.

Prefer Firefox's own tab tray on your phone? Turn off **Use the sidebar on phones** in **Settings > Sideraven > Sidebar**.

---

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/readme/changelog/split-view.png" alt="Two pages side by side in Split View, with the linked tabs grouped in the Sidebar"></td>
    <td width="50%"><img src="docs/readme/changelog/divider-menu.png" alt="The split divider handle pill with Expand, Close, Adjust, Add pane and Canvas split, and the Adjust first-use tip"></td>
  </tr>
  <tr>
    <td align="center"><b>Split View:</b> two pages side by side, with linked tabs grouped in the Sidebar</td>
    <td align="center"><b>Divider handle:</b> hold it for Expand, Close, Adjust, Add pane and Canvas split</td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/readme/changelog/split-adjust.png" alt="The Adjust overlay showing zones for moving the focused split pane"></td>
    <td width="50%"><img src="docs/readme/changelog/canvas-split.png" alt="Canvas split with the focused page wide and a narrow strip of the other page waiting at the right edge"></td>
  </tr>
  <tr>
    <td align="center"><b>Adjust:</b> tap where the focused pane should go, or drag a pane onto another</td>
    <td align="center"><b>Canvas split (experimental):</b> the other page waits as a strip at the edge</td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/readme/changelog/floating-toolbar.png" alt="The floating Zen toolbar pill with an inset URL capsule above a web page"></td>
    <td width="50%"><img src="docs/readme/changelog/three-dot-menu.png" alt="The new 3-dot menu panel with a tile grid, plain icon rows and the customise pencil"></td>
  </tr>
  <tr>
    <td align="center"><b>Floating toolbar:</b> a rounded pill with the URL inside, hides on scroll</td>
    <td align="center"><b>3-dot menu:</b> tiles and rows; tap the pencil to rearrange them</td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/readme/changelog/site-search.png" alt="The floating Search Pop-up with a Search row for the current site above suggestions"></td>
    <td width="50%"><img src="docs/readme/changelog/link-menu.png" alt="The Sideraven-style link long-press menu with the link address and actions"></td>
  </tr>
  <tr>
    <td align="center"><b>Site search:</b> search the site you are on from the Search Pop-up</td>
    <td align="center"><b>Link menu:</b> long-press a link for actions in the new menu style</td>
  </tr>
  <tr>
    <td colspan="2" align="center"><img src="docs/readme/changelog/new-tab-prompt.png" alt="The rounded New tab opened prompt with a Switch button above the toolbar" width="50%"></td>
  </tr>
  <tr>
    <td colspan="2" align="center"><b>New tab prompt:</b> matches the Undo prompt, with Switch</td>
  </tr>
</table>

### Core Sideraven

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
    <td width="50%"><img src="docs/readme/screen-search.png" alt="The Search Pop-up over a page, with matching open tabs first and search engines below"></td>
  </tr>
  <tr>
    <td align="center"><b>Collapsed:</b> just the icons, more room for the page</td>
    <td align="center"><b>Search Pop-up:</b> open tabs first, suggestions and engines</td>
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
    <td width="50%"><img src="docs/readme/screen-updates.png" alt="The Updates &amp; notes sheet showing the 1.4.0 release notes"></td>
  </tr>
  <tr>
    <td align="center"><b>The tour:</b> three steps, skippable and replayable</td>
    <td align="center"><b>Updates &amp; notes:</b> update prompt, notes and download link, in the app</td>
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

## Features

<table>
<tr>
<td width="50%" valign="top">

#### The Sidebar
- **Expanded** keeps the full Sidebar beside the page.
- **Collapsed** shrinks it to a strip of icons.
- **Compact** keeps it out of the way until you pull it from the screen edge or tap its handle. Hold the handle to move it up or down.
- **On phones:** the Sidebar waits behind a handle at the edge; tap or pull it to open, and hold the handle to slide it up or down.
- **Choose your mode cycle:** skip Collapsed when cycling modes and the Sidebar button goes straight between Expanded and Compact.
- **Media controls** for the tab playing audio, without leaving the page.
- Put it on the left or the right, and choose which buttons it shows.
- Spaces show as a **Header**: the Space's name above its pinned tabs, with a swipe to change Space. Or keep the row of Space icons.
- In Collapsed, drag to size Essentials and Pinned Tabs (**Arrange sidebar** in the ⋮ menu).
- `Ctrl+Shift+S` switches between the modes.

</td>
<td width="50%" valign="top">

#### Tabs
- **Split View:** drag a tab onto another and hold for a moment to open two pages side by side; drag onto a split group's middle to add a third pane (up to three panes on tablets and phones), or use **Split below with this tab** for a stacked layout. Drag the divider to resize or drag it to an edge to pull a pane out of the split without closing it (the pane with the larger area stays in view); hold it for Expand, Close, Adjust and Add pane, and use Adjust or drag a pane onto another to move or swap panes. "Split with this tab" is also in the tab menu. On phones, dragging a tab out of the Sidebar tucks the Sidebar away and keeps the split snap zones under your thumb.
- **Canvas split (experimental):** left-right splits become a sliding canvas with the other page as a narrow strip at the edge (tap the strip or drag it to pan). Always on for left-right splits on phones; off by default on tablets, where the divider handle menu turns it on. Dynamic canvas split in the divider handle menu of a top-down split works independently on phones and tablets.
- **Undo a close:** closing a pane, tab, pinned tab, Essential or Space shows an Undo prompt; Unload others keeps split panes open.
- **Fast tab scrubbing:** hold the pill on the Tab List's inner edge, slide up or down through tabs and release to select; the enlarged trigger has a quiet zone around it so holding nearby does not start a tab drag or menu. Turn Fast tab scrubbing off in Sideraven Settings.
- **Link menus and new-tab prompt:** long-press a link or image for actions in the same rounded panel as the Sidebar menus; opening a background tab shows a rounded prompt with a Switch button.
- **Close all tabs** from the bottom of any tab's long-press menu, keeping pinned tabs and Essentials (with Undo).
- `Ctrl+Tab` switches to the next open tab; `Ctrl+Shift+Tab` switches to the previous one, wrapping within the current Space and browsing mode.
- `Ctrl+W` closes the current tab (with Undo).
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
- A floating Search Pop-up with suggestions, search engines, your copied link, QR scanning and voice search.
- **Search the site you are on** with a Search row for the current site above suggestions, using the site's own search when the address shows one or your search engine.
- **Open tabs come first** in the Search Pop-up, each naming its Space.
- **Floating Zen toolbar:** the browser toolbar is a rounded, outlined pill with an inset URL capsule and line icons that hides on scroll on tablets and phones and sits above split panes. The Sidebar Address Bar is unchanged.
- **Share** the page from the Address Bar's navigation row.
- The address bar sits in the Sidebar, so the page gets the whole screen. Prefer Firefox's toolbar? Switch it in any mode that can show it.
- Swipe the address bar up for a new tab, or sideways to switch tabs.

</td>
<td width="50%" valign="top">

#### Make it yours
- **Space themes:** each Space tints the Sidebar with its accent colour, and synced Zen colours come over from Zen Sync. Matching Zen desktop Space backgrounds is planned for 1.5.
- **Darkest theme:** Firefox's black OLED theme, with your Space colour kept as the accent.
- A full-screen mode that hides the Sidebar and page frame and can keep rounded corners; hiding Android's status and navigation bars is tablets only.
- Row size, accent colour, animations and haptics.
- **Rounded page corners**, 0–24dp.
- **Menu customisation:** tap the pencil in the 3-dot menu to drag tiles and rows into place, then Done. On phones the tiles and icons scale to the panel, and the Search Pop-up, Sidebar menus and link menus share the same panel.
- **First-use tips** for Split View, the divider menu and Adjust, the Canvas strip, the menu pencil and tab scrubbing; replay them in Sideraven Settings.
- **Updates & notes (including the update prompt):** Sideraven checks GitHub for a newer release and shows its version, notes and download link at the top of the sheet; after an update the sheet opens with what changed. Reopen it from Sideraven Settings.
- **Find any setting** with Fenix's settings search.
- **Icons across Sideraven Settings.**
- App icons, including a few made just for Sideraven.
- **Backup:** save your Spaces, Essentials, pinned tabs and settings to a file and restore them on another device, or turn on **Automatic backup** to a folder once a day when data changes (keeps the newest 3, 5 or 10).
- **Pin address edits:** Essentials and pinned tabs can be pointed at the current URL or edited.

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
| Google Play | Only if donations cover it |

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

Yes. The Sidebar waits at the edge of the screen behind a handle, and pages can fill the whole screen. Split View and the floating toolbar work on phones too, with up to three panes, top-down splits, left-right Canvas split always on, and the toolbar hiding on scroll. See [On your phone](#on-your-phone). To use Sideraven with Firefox's tab tray instead, turn off **Use the sidebar on phones** in **Settings > Sideraven > Sidebar**.
</details>

<details>
<summary><b>Is Canvas split experimental?</b></summary>

Yes. Canvas split and Dynamic canvas split are experimental in 1.4.0. Left-right Canvas split is always on for phones and can be turned on from the divider handle menu on tablets; Dynamic canvas split is turned on from the divider handle menu of a top-down split on phones and tablets. Both are off by default on tablets. Phones and tablets can both use up to three split panes.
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

Not yet. Publishing on Google Play costs a developer account fee and ongoing upkeep, so it will only happen if donations cover it. Until then, GitHub Releases with Obtainium is the way to install and update Sideraven.
</details>

<details>
<summary><b>Does it send data anywhere?</b></summary>

Sideraven keeps Iceraven's removal of Firefox's data collection and adds no analytics of its own. Firefox Sync and Zen Sync talk to Mozilla's sync servers only when you sign in and turn them on.
</details>

---

## Planned

These aren't in Sideraven yet:

- Searching your tabs from the Sidebar (1.5), and selecting several tabs at once
- Matching Zen desktop Space backgrounds (1.5)
- Folders for ordinary tabs
- An Essentials home-screen widget (1.5, with a new icon set)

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

Sideraven is free and built in my spare time. If it has become your everyday browser and you'd like to say thanks, you can [buy me a coffee](https://buymeacoffee.com/dweep). It helps me keep up with new Firefox versions and keep building features, and donations are what a Google Play listing would be funded from if there is enough.

<p align="center">
  <a href="https://buymeacoffee.com/dweep"><img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-support%20Sideraven-FFDD00?style=for-the-badge&logo=buymeacoffee&logoColor=black" alt="Buy Me a Coffee: support Sideraven"></a>
</p>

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
