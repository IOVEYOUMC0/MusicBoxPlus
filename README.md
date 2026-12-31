# MusicBoxPlus

Play [NBS songs](https://opennbs.org/) on your Paper server through records, signs, and a GUI menu. Pure Paper API implementation — **no NoteBlockAPI, no NMS** — so it keeps working across versions without per-version maintenance.

> **Supported platforms:** Paper `1.21.4` ~ latest (including `26.x`), Java `21` or newer, Folia supported.
> Building requires JDK 25.

## Introduction

MusicBoxPlus is a full rewrite of [MusicBox](https://github.com/Spliterash/MusicBox), inspired by the Paper API migration approach of [DaringShepard/MusicBox](https://github.com/DaringShepard/MusicBox). The playback engine, GUI, music editor, and shop are all newly implemented with no dependency on NoteBlockAPI or NMS.

## Features

### Core
- Play NBS songs via records, signs, and GUI
- Pure Paper API, no NMS, no NoteBlockAPI
- Multi-language support (English / 中文)
- Fully configurable GUI layouts

### Music Editor
- In-game piano-style music editor
- Multiple instruments per note
- BPM and time signature settings
- Copy, paste, and selection tools with undo/redo
- Extended range of 10 octaves

### Player Music Shop
- Publish your music to the shop with custom prices
- Earn money when others buy your music, tax supported
- Search and browse published music

### Playback
- Speaker / radio / silent playback modes
- Volume, speed, and loop controls
- Playlists
- Auto-play on join

### Customization
- All GUI layouts configurable via `gui-config.yml`
- Custom model data / materials / item models
- Optional CraftEngine item support

## Commands

| Command | Description | Permission |
|---------|-------------|------------|
| `/musicbox` | Open main music menu | `musicboxplus.use` |
| `/musicbox play <song> [speaker\|radio\|silent\|unsilent]` | Play a song | `musicboxplus.use` |
| `/musicbox favorite [list]` | Open favorites | `musicboxplus.use` |
| `/musicbox favorite toggle [song]` | Add or remove a song. Omit the name for the current track. | `musicboxplus.use` |
| `/musicbox resume [on\|off\|status]` | Enable, disable or check resume on reconnect | `musicboxplus.use` |
| `/musicbox stop [player]` | Stop your own or another player's playback | `musicboxplus.stop` / `musicboxplus.stop.others` |
| `/musicbox volume <0-100\|up\|down\|reset>` | Adjust volume | `musicboxplus.volume` |
| `/musicbox speed <value>` | Adjust playback speed | `musicboxplus.speed` |
| `/musicbox shop` | Open the shop | `musicboxplus.shop` |
| `/musicbox shopmusic` | Player music shop alias | `musicboxplus.shopmusic` |
| `/musicbox edit create <name>` | Create music | `musicboxplus.edit` |
| `/musicbox edit gui` | Open the editor | `musicboxplus.edit` |
| `/musicbox reload [all\|config\|lang\|songs\|gui\|database\|aliases]` | Reload plugin data | `musicboxplus.admin` |
| `/musicbox backup` | Zip config, songs, shop data and a SQLite snapshot into `backups/` (keeps the newest 10) | `musicboxplus.admin` |
| `/musicbox backup verify [filename]` | Check the named backup ZIP or the latest one without extracting it | `musicboxplus.admin` |
| `/musicbox export <player\|uuid>` | Write every song that player owns as `.nbs` into `exports/` | `musicboxplus.admin` |
| `/musicbox doctor` | Read-only snapshot: database latency, schema version, library and cache sizes, module flags | `musicboxplus.admin` |
| `/musicbox publish purchase list [page]` | List unsettled and unreadable player music purchases | `musicboxplus.admin` |
| `/musicbox publish purchase <status\|refund> <id>` | Inspect a transaction or retry a confirmed refund failure | `musicboxplus.admin` |

For SQLite, `backup` creates a consistent `data.db` snapshot. For MySQL, back up the database with `mysqldump`.
To restore, stop the server and extract the archive into the plugin data folder. Remove SQLite WAL and
SHM files left by the previous database before starting the restored server. If the configured shop directory
is outside the plugin data folder, restore `_external/published-music/` to that configured directory.

On upgrade, let the library load once before reorganizing files. Keep `song-identities.json`
with the song library when moving or restoring the server. It preserves UUIDs and legacy keys
across unambiguous moves of unchanged songs. Moving identical copies together or editing and
moving a song in one step can prevent a match.

Catalog purchases prepare all discs before charging and attempt to refund any undelivered portion.
Check `purchase-journal/catalog/` against the economy provider using the transaction ID.
The `publish purchase` commands cover player listings only. A refund can be retried only for
`REFUND_DUE` while the buyer is online.

## Playback and previews

- **NBS loops** are off by default. Set `nbsLoopEnabled: true` at the top level of `config.yml` and reload the config to honor the file’s loop point and count. Manual single-track repeat always starts from the beginning. Unlimited file loops give way to queued tracks, the next playlist entry and repeat-all.
- **Favorites** can be toggled with Shift + left-click in the library and its search results. Right-click the playlist button to open favorites. Missing tracks stay hidden until their catalog keys return. Plugin backups include `favorites/<player UUID>.txt`.
- **Shop previews** play privately for up to 15 seconds. Right-click a song in either shop to start, then right-click the same song again or close the menu to stop. Previews incur no charge and leave history untouched. Your personal playback pauses temporarily. Other listeners can still hear your speaker.
- **Resume on reconnect** is off by default. Run `/musicbox resume on` to save catalog playback on logout. Rejoin within 24 hours to restore position, pause, speed, loops and queue in private mode. Your speaker preference stays saved. Stopping playback or running `/musicbox resume off` clears the saved session. When no track can be restored, the normal join auto-play settings apply.

Snapshots retain up to 4096 playlist entries, prioritizing the current and following songs, plus up to 32 pending requests. Move the server’s player data when migrating servers. It holds resume preferences and snapshots and is outside the plugin backup.

## Web editor

Enable `modules.editor`, `modules.webEditor` and `web.enabled` in `config.yml`. Use `/musicbox edit web <song name>` to get an editing link. On narrow screens the instrument and properties panels open from the bar above the piano roll.

- **Draw and select** by tapping or dragging across empty cells. Right-drag or use the eraser to remove notes. Drag a rectangle with the selection tool or hold Ctrl, ⌘ or Alt and click to select multiple notes. Drag selected notes or use the arrow keys to move them. Ctrl and the left or right arrow move one beat.
- **Change instruments** by choosing one from the searchable list and using Replace, Add or Remove in the properties panel. Each note keeps at least one instrument. Undo reverts a batch in one step.
- **Navigate and preview** by clicking the ruler or entering a tick in the footer. Paste starts at that position and shifts the group forward to avoid collisions. Click a piano key to audition a pitch, press Space to play or pause, and use Ctrl plus the wheel to zoom at the pointer. Browser playback uses synthesized sounds. Preview speed leaves the saved BPM unchanged.
- **Save and recover** with Ctrl or ⌘ plus S. Each tab keeps a separate local draft for 24 hours. If another tab saves first, autosave pauses. You can download a JSON copy, keep your edits or load the server version. The editor also offers a download when browser storage is unavailable.
- **Import and back up** from the Import dialog. Download a JSON copy for reference. Only NBS and MIDI files can be imported. Import immediately replaces and saves the current song and clears undo history. An empty import cannot clear existing notes. MIDI uploads use the original file name. The piano labels align with MIDI, with pitch 0 at F♯3.

Reopen the link after upgrading. If you override editor assets, review `web/index.html`, `web/css/style.css` and `web/js/app.js` together. See [ARCHITECTURE.md](ARCHITECTURE.md#web-editor-module) for the save and import protocol.

## Permissions

| Permission | Description | Default |
|------------|-------------|---------|
| `musicboxplus.use` | Basic usage | true |
| `musicboxplus.stop` | Stop your own playback | true |
| `musicboxplus.stop.others` | Stop another player's playback | op |
| `musicboxplus.speaker` | Use speaker mode | true |
| `musicboxplus.hear` | Hear music from speakers | true |
| `musicboxplus.playlist` | Create and manage playlists | true |
| `musicboxplus.volume` | Adjust volume | true |
| `musicboxplus.speed` | Adjust playback speed | true |
| `musicboxplus.autoplay` | Auto-play on join | true |
| `musicboxplus.shop` | Use the shop | true |
| `musicboxplus.shopmusic` | Player music shop | true |
| `musicboxplus.edit` | Create and edit music | op |
| `musicboxplus.edit.limit.unlimited` | Bypass the per-player song limit | op |
| `musicboxplus.sign` | Create music signs | op |
| `musicboxplus.sign.protect` | Protect music signs from destruction | op |
| `musicboxplus.give` | Give music discs | op |
| `musicboxplus.tag` | Manage song tags and aliases | op |
| `musicboxplus.mute` | Stop another player's current music | op |
| `musicboxplus.play.other` | Play songs for other players | op |
| `musicboxplus.silent.other` | Change silent mode for another player | op |
| `musicboxplus.control` | Remote-control another player's playback | op |
| `musicboxplus.publish.review` | Review published music | op |
| `musicboxplus.reload` | Reload plugin data | op |
| `musicboxplus.admin` | Admin commands (reload, backup, export, doctor) | op |

The plugin's command is `musicboxplus`, with `musicbox` as an alias, so both spellings work. Permission nodes keep the `musicboxplus.` prefix, matching `plugin.yml`.

## Configuration

```
plugins/MusicBoxPlus/
├── config.yml           # Main configuration (economy, shop, playback, database, cache)
├── gui-config.yml       # GUI layouts
├── language_en.yml      # English language file
├── language_zh_cn.yml   # Chinese language file
├── songs/               # Song library directory
├── data.db              # SQLite database (default)
└── jukebox-resume.yml   # Jukeboxes the plugin last saw stopped, so a reload does not restart them
```

Each song folder can define its own folder item in `folder.yml`; no separate GUI entry is needed:

```yaml
display:
  item: CHEST
  custom-model-data: 0
  item-model: ""
  craft-engine-item: ""
  name: "<gold>{folder}</gold>"
  lore:
    - "<gray>Songs: {count}</gray>"
    - "{description}"
  description:
    - "Description for this folder"
  glow: false
  skull-owner: ""
```

`display.description` and `display.lore` may also be a single string. Legacy `custom_model_data` and `skull_owner` keys remain supported. Without `folder.yml`, the folder's `info.txt` is still used as lore and is automatically migrated to an equivalent `folder.yml` when the directory is writable (`info.txt` is kept).

MySQL is supported (see `db/MySQL.sql`). Optional integrations: Vault (economy), PlaceholderAPI (placeholders), CraftEngine (item models).

## Building

```bash
./gradlew build
```

The shaded JAR (includes HikariCP and the `musicbox-api` classes) will be in `build/libs/`.
The api artifact for downstream plugins is `musicbox-api/build/libs/musicbox-api-<version>.jar`.

Requires JDK 25 (paper-api 26.x ships class file version 69); bytecode targets Java 21.

## Credits

- **Original plugin:** [Spliterash/MusicBox](https://github.com/Spliterash/MusicBox)
- **Paper API migration reference:** [DaringShepard/MusicBox](https://github.com/DaringShepard/MusicBox)
- **NBS song format:** [OpenNBS](https://opennbs.org/)

## 中文

中文版文档见 [README_zh_CN.md](README_zh_CN.md)。
