# Aro Music

Your library, your playlists, and a home feed shaped by what you listen to.

Aro is an Android music app with local playback, YouTube Music discovery, Spotify playlist imports, and artwork-based colors. **1.0.9 (code 32)** speeds up search and eliminates scroll jumps, adds two new Day/Night home-screen widgets (`Artwork card player` and scrollable `Queue card player`), fixes instant widget playback/progress updates, updates Gradle dependencies, and refreshes app screenshots. Component licensing remains unresolved; broader device and provider verification is incomplete. See the [release build](https://github.com/sahilcodexx/aro-music/actions/workflows/phone-release.yml) and [validation record](RELEASE_CHECKLIST.md) for its status.

## Screenshots

| Home | Now Playing | Synced Lyrics | Library |
| :---: | :---: | :---: | :---: |
| ![Home](assets/aro-home.jpg) | ![Now Playing](assets/aro-player.jpg) | ![Synced Lyrics](assets/aro-lyrics.jpg) | ![Library](assets/aro-library.jpg) |

Download individual songs or entire albums/playlists into Music/Aro. Library → Downloads shows progress, retry/cancel controls, an All songs card, and full offline album/playlist pages. Saved albums and artists are independent of song likes. This update also fixes manual playlist selection, adds persistent Spotify playlist hiding with restore, distinct photo genre cards, and joined player actions. Spotify itself stays unchanged when a playlist is hidden in Aro.

The maintainer tested the dev3 preview and reported all features working. Development APKs use `com.aro.music.debug` and keep separate app data; release APKs update `com.aro.music` with the existing production key. AI provider integration and generation remain removed.

In **1.0.7**, use Home’s pencil button to reorder or hide existing sections, and Lyrics → Options → Create lyric card to share selected lines in Aro’s existing song card styles. Queue saves retain metadata for unplayed selected tracks. Update-note Markdown uses a phone-friendly layout. Home-editor and lyric-card labels are currently English. The maintainer approved the dev3 preview; exact signed-package verification is tracked in RELEASE_CHECKLIST.md.

## What you can do

- Play local music and organize songs, favorites, and playlists. Save actual albums and artists from their detail pages independently of song likes.
- Download supported songs or full albums/playlists into Music/Aro and play completed files from Library → Downloads.
- Search YouTube Music, explore artist collections, and start related-song queues.
- Connect Spotify to browse account playlists and liked songs. Spotify metadata is matched to YouTube for audio playback.
- Import YouTube and Spotify playlists as local copies. Remote edits are not automatically synchronized back.
- Open a home feed with recently played, speed dial, daily mix, and discovery shelves. Cached content and loading placeholders preserve the layout; pull to refresh recommendations.
- Use lyrics, listening history, an equalizer, and artwork colors across the player, navigation, and backgrounds. Share selected lyrics as PNG cards.
- Customize Home section order and visibility with explicit Save/reset controls.

Optional server/account integrations include Subsonic/Navidrome, Jellyfin, Telegram, NetEase Music, and QQ Music. Their live release verification is incomplete. Google Drive remains disabled pending OAuth setup. See the [validation record](RELEASE_CHECKLIST.md) for tested features and remaining work.

## Installation

Aro requires **Android 11 or newer**. The phone build targets Android 16.

Download [**Aro-1.0.9-universal.apk**](https://github.com/sahilcodexx/aro-music/releases/download/v1.0.9/Aro-1.0.9-universal.apk), then open it to install or update Aro. This universal APK contains ARM64, ARMv7, x86, and x86_64 native libraries; physical validation covers the Samsung ARM64 phone recorded in the checklist.

[Release notes](https://github.com/sahilcodexx/aro-music/releases/tag/v1.0.9) describe the changes and verification limits. GitHub Actions also retains split APKs, an AAB, and checksums for developers. Choose the universal APK when unsure, or the [smaller ARM64 APK](https://github.com/sahilcodexx/aro-music/releases/download/v1.0.9/Aro-1.0.9-arm64-v8a.apk) for an ARM64 phone. Install one APK; an AAB cannot be installed directly. Only install packages from a trusted source.

Release builds use `com.aro.music`; development builds use `com.aro.music.debug` and keep separate app data. Keep the release signing key for all future updates. Wear OS sources are included but are outside this phone milestone's verified scope.

## Getting started

1. Choose **Library → Songs → Import**, confirm phone-music import, and grant Android audio access to populate your local collection.
2. Use Search to find online songs, albums, artists, and playlists. Start a song or radio queue from its results.
3. Connect Spotify through Aro's account flow to browse your playlists and liked songs. Aro opens Spotify's sign-in page and verifies the session after you log in.
4. Use Library's **Import** action with a supported YouTube or Spotify playlist link to create a local playlist copy. Unavailable or unmatched songs may be omitted from the playable copy.
5. Browse genres in Search to discover online songs. Empty or failed requests offer Retry.
6. Open **Settings → App updates** to check for a newer release. Current source downloads assets with a published checksum in the background using resumable ranges, verifies the checksum and Aro signing certificate, and offers Android installation. Assets without a checksum open in your browser. GitHub is the only host; download speed still depends on its route to your network.
7. Long-press a home song to pin or unpin it in speed dial. Pull down on Home when you want to refresh discovery.
8. Open the Home stats icon for listening highlights, or **Settings → Changelog** for release notes. The full player’s share icon previews a song image before opening Android’s share sheet.

See the release notes, changelog, and validation record for build status, coverage, and limitations.

In **1.0.8**, reopen Aro and tap **Play** to resume the saved track and position. Aro resolves the original source again for supported cloud tracks and preserves mandatory bounded byte-range requests during downloads.

**Recently played** follows listening history. **Speed dial** prioritizes pinned and other quick picks instead of simply duplicating that history. Recommendations stay cached across track changes; switching songs changes playback and artwork colors without rebuilding the whole home feed. First-time loading uses placeholders to reserve the personal shelves before daily mix appears.

A remote playlist's source count can differ from its playable local count. Spotify songs must find a usable YouTube match, and removed or region-restricted items may not play. Large uncached imports can take longer than cached reopening; see [Spotify loading behavior](SPOTIFY_INTEGRATION.md).

Release assets provide smaller ARM64 and ARMv7 APKs alongside universal. Choose universal when unsure; these are standalone installers with the same features. See [release preparation and APK choices](RELEASE.md).

Aro includes a playlist cover header, custom-artwork selection, palette-colored card/sheet surfaces, connected-provider discovery, and restored opt-in phone-music import. It shows local and saved cloud/Spotify content online, then switches Library to local content offline and restores remote visibility after reconnecting. See the changelog and release checklist for build and validation status.

## Build from source

Install JDK 21, Android SDK package `platforms;android-37.0`, and build tools 36.0.0. Set `sdk.dir` in ignored `local.properties` or configure your Android SDK environment. Use the checked-in wrapper:

```sh
./gradlew :app:assembleDebug --no-daemon
./gradlew :app:testDebugUnitTest :app:lintDebug --no-daemon
```

InnerTubeX is built from repository sources; an unpublished Maven-local AAR is not required. For emulator tests, signing, bundle builds, and troubleshooting, read the [development guide](DEVELOPMENT.md).

## App showcase website

The `web/` folder contains a responsive Next.js app website with real Aro screenshots, a keyboard-accessible screen selector, Android installation guidance, and release links. It uses Aro’s rounded type, Material-inspired tonal surfaces, original music illustrations, reduced-motion-aware transitions, Lenis scrolling, light/dark themes, and local Privacy and Terms pages. Run `bun install --frozen-lockfile` and `bun run dev` from `web/` to preview it locally. See the [website guide](web/README.md) for build commands and design details.

## Project documentation

| Document | Contents |
| --- | --- |
| [Contributing](CONTRIBUTING.md) | Issues, pull requests, and review expectations |
| [Development](DEVELOPMENT.md) | Setup, project structure, tests, and release workflow |
| [Changelog](CHANGELOG.md) | Aro changes by version |
| [Release validation](RELEASE_CHECKLIST.md) | Evidence, compatibility limits, and release gates |
| [Spotify integration](SPOTIFY_INTEGRATION.md) | Authentication, playlist caching, and playback matching |
| [Privacy](PRIVACY.md) | On-device data, permissions, and connected services |
| [Security](SECURITY.md) | Reporting vulnerabilities and handling credentials |
| [License status](LICENSE_STATUS.md) | Existing restrictions and the publication blocker |
| [Agent instructions](AGENTS.md) | Repository rules for coding agents |

## Accounts and privacy

Spotify uses one in-app web sign-in page and a stored session cookie. Aro does not offer a device-email picker or browser OAuth flow. Sessions may expire and require reconnecting; see [Spotify behavior and limitations](SPOTIFY_INTEGRATION.md). Aro does not stream Spotify's licensed audio.

Library metadata, preferences, listening history, and playlist caches are stored on your device. Connecting a service sends requests to that service. AI provider integration and generation features were removed in 1.0.3. Do not include passwords, cookies, signing material, or private account information in issue reports.

## License and release status

The existing [root license](LICENSE) is a restrictive license attributed to Theo Vilardo. Included components have GPLv3 obligations; see [source notices](THIRD_PARTY_NOTICES.md). Aro cannot currently claim one resolved GPLv3 license for the combined app. Original notices are preserved. The maintainer authorized publication, including the regular 1.0.4 GitHub release, while compatible distribution rights remain undocumented; see [LICENSE_STATUS.md](LICENSE_STATUS.md). Changing branding does not change those rights.

## Credits

Aro’s UI is inspired by [PixelPlay](https://github.com/theovilardo/PixelPlay). Thanks to its authors and contributors. [InnerTubeX](https://github.com/MetrolistGroup/innertubex) supplies YouTube Music protocol and playback tools. Source provenance, adapted components, and applicable notices are recorded in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md); original copyrights and licenses remain applicable.

Aro uses YouTube/YouTube Music and Spotify as external services, with additional integrations for Telegram/TDLib, Subsonic/Navidrome, Jellyfin, NetEase Music, and QQ Music. Service names and artwork belong to their respective owners; this app is not affiliated with those services. Thanks also to AndroidX, Jetpack Compose, Media3, Kotlin, Ktor, Coil, Room, Hilt, QuickJS, and the other open-source dependencies whose notices and licenses remain applicable.
