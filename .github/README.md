# Silhouette

Silhouette is an unofficial fork of [Silo Android](https://github.com/Silo-Server/silo-android), a client for your own
self-hosted [Silo](https://github.com/Silo-Server/silo-server) server, on Android TV, Google TV, phones and tablets.
It is not affiliated with or endorsed by Silo Media L.L.C.

## Download

| Device | APK |
|---|---|
| Android TV and Google TV | <https://github.com/ALMN1905/silhouette/releases/latest/download/io.github.almn1905.silhouette.android_tv.apk> |
| Android phone and tablet | <https://github.com/ALMN1905/silhouette/releases/latest/download/io.github.almn1905.silhouette.android.apk> |

Allow installs from unknown sources, then open the file. After that, Silhouette updates itself: it looks for a new
release once a day, and **Settings > Check for updates** (TV) or **Settings > About > Check for updates** (phone) looks
right away. Android asks you to confirm each install.

## What differs from upstream

- Android TV player: OK pauses on the first press, Next Episode plays the next episode directly, Dialogue boost, and
  a switch to turn off audio passthrough.
- Phone player: Dialogue boost. The passthrough switch is in the phone's settings.
- ASS dialogue can follow the subtitle Position setting.
- Playback recovers on files that cannot seek.
- Android TV menus: one tab per library, saved accounts can be removed, and navigation and layout fixes.
- Audio bitrate in the audio pickers; the Version button is hidden when there is one version.
- Its own name and icon, and no start-up animation.

## Source and licence

This repository is the source of every release; each release names the commit it was built from. Silhouette is licensed
under [AGPL-3.0-or-later](../LICENSE), as upstream. The Silo name and logo belong to Silo Media L.L.C.; see
[TRADEMARK.md](../TRADEMARK.md). Third-party notices: [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md).

Built with Claude Code (claude-sonnet-5-5): requirements, decisions and device testing by the repository owner.
