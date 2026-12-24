# WorldEditDisplay

<div align="center">

[![Minecraft Version](https://img.shields.io/badge/Minecraft-26.4-brightgreen.svg)](https://www.minecraft.net/)
[![Java Version](https://img.shields.io/badge/Java-17%2B-orange.svg)](https://www.oracle.com/java/)
[![License](https://img.shields.io/badge/License-Apache2.0-blue.svg)](LICENSE)

A server-side WorldEdit selection visualization plugin | WorldEdit 選區視覺化伺服器端插件

[English](#english) | [繁體中文](#繁體中文)

</div>

---

## English

### About

WorldEditDisplay is a server-side plugin for Minecraft that adds visual selection rendering for WorldEdit. It intercepts WorldEdit's CUI (Client User Interface) protocol packets and renders selections using Display Entities on the server side. This means players can see their WorldEdit selections without installing any client-side mods.

Version 2.5.1 preserves the retained-line renderer and expanded debug statistics while improving WorldEditCUI client detection and handoff, on top of the VirtualEntities rendering backend introduced in 2.5.0.
Version 2.6.0 adds Minecraft 26.3 support, corrects Text Display geometry via TextDisplayShapes 3.0.1, and separates line and fill see-through settings.
Version 2.7.0 renders WorldEditCUI multi-regions sent by other plugins (such as the ClipboardCUI clipboard preview) like WorldEditCUI does: transparent colours are skipped, `+grid` below 1 hides the grid, and steady updates render at least every 250 ms.
Version 2.8.0 moves regions that only shifted (such as a clipboard preview following the player) by teleporting their existing line entities instead of respawning them, using TextDisplayShapes 3.1.0, and publishes a Spigot jar next to the Paper jar.
Version 2.8.1 keeps server rendering for players who have the WorldEdit client mod but not WorldEditCUI (only the WorldEditCUI handshake counts as detection now), and respawns a player's own selections and multi-regions after changing world.

Version 2.9.0 adds the `+wed|outline` multi-region hint: an ellipsoid is drawn as its three great circles and a cylinder as its end circles and four sides, so previews that follow the crosshair, such as the [BrushCUI](https://github.com/twme-ai/BrushCUI) brush preview, use about a quarter of the entities.

Version 2.10.0 adds Minecraft 26.4 support (PacketEvents 2.15.0 or newer is required on 26.4 servers) and renders selections for Bedrock players through Geyser: continuous outlines, grids, point markers and optional faces when Geyser-Spigot runs on the same server, with particle outlines as a fallback.

### Features

**Selection Types**
- Cuboid - Box selections with edge lines and grid display
- Polygon - 2D polygon boundaries with vertical columns
- Ellipsoid - Smooth elliptical selections
- Cylinder - Circular selections with adjustable height
- Polyhedron - Complex 3D polyhedral structures

**Visual Rendering**
- Uses Minecraft's Display Entity (TextDisplay) system
- Customizable hex colors (#RRGGBBAA) for all visual elements
- Adjustable line thickness and grid density
- Translucent face filling for Cuboid, Polygon, and Polyhedron regions
- Grid overlay for easier size calculation

**Multi-language Support**

The interface is available in multiple languages with automatic client language detection:
- Traditional Chinese (zh_tw)
- English (en_us)

**Player Settings**

Players can customize their own rendering preferences:
- Choose preferred hex colors for elements
- Enable or disable face filling
- Adjust line thickness within server limits
- Control grid spacing and density
- Changes apply immediately

**Selection Sharing**
- Share your WorldEdit selection with other players in real-time
- Invite, accept, revoke, and unwatch shares via `/wedisplay share`
- Each shared selection is displayed in a unique auto-generated color
- Share relationships persist across server restarts

**View All Mode** *(op-only by default)*
- Toggle monitoring of all online players' selections via `/wedisplay view`
- Hide specific players from your view, toggle name labels, and list monitored players

**Multi-region Messages from Other Plugins**
- Renders WorldEditCUI multi-region messages (`+s|<shape>|<uuid>`, `+p`, `+poly`, `+col`, `+grid`) sent by other plugins, such as the [ClipboardCUI](https://github.com/twme-ai/ClipboardCUI) clipboard paste preview
- Colours with alpha `00` are not rendered, and `+grid` below 1 hides the cuboid grid, matching WorldEditCUI
- `+wed|outline` (a WorldEditDisplay hint that WorldEditCUI ignores) draws an ellipsoid as its three great circles and a cylinder as its two end circles and four sides, for previews that move often such as the [BrushCUI](https://github.com/twme-ai/BrushCUI) brush preview (about 100 lines instead of 460 for a radius 5 sphere)
- Frequent updates are rendered at least every 250 ms instead of being postponed until they stop
- A region that only moved (same shape and colours) is moved by teleporting its existing line entities in one bundle, instead of despawning and respawning them

**Configuration System**
- Server-wide defaults in `config.yml`
- Per-player overrides in `player_config/*.yml`
- Hot reload without server restart

### Requirements

- Paper 1.19.4 ~ 26.4; Folia / Spigot 1.20 ~ 26.4
- Java 17 or higher (subject to the Minecraft server version's own Java requirement; Minecraft 26.x requires Java 25)
- Required plugins:
  - [PacketEvents](https://github.com/retrooper/packetevents) 2.14.0+ (2.15.0+ for Minecraft 26.4)

### Installation

1. Make sure WorldEdit and PacketEvents are installed on your server
2. Download the jar for your server from the [releases](https://github.com/TWME-TW/WorldEditDisplay/releases): `WorldEditDisplay-<version>-paper.jar` for Paper and Folia, `WorldEditDisplay-<version>-spigot.jar` for Spigot
3. Place it in your server's `plugins` folder
4. Restart the server
5. Edit `plugins/WorldEditDisplay/config.yml` if needed
6. Use `/wedisplayreload` to reload the configuration

#### Bedrock through Geyser

Bedrock players can see continuous outlines, grids, point markers and optional translucent faces without a resource pack. WorldEditDisplay sends these overlays directly to Bedrock clients when Geyser-Spigot runs on the same server and supports text primitives. This was tested with Geyser-Spigot 2.12.1 build 1313. Other Geyser builds use particle outlines and point markers when text primitives are unavailable.

Enable fills with the same settings as on Java, for example `/wedisplay set cuboid fill_enabled true`. Triangular and skewed faces are approximated with strips because Bedrock primitive text supports rotation and uniform scaling.

If Geyser runs on a proxy (Velocity, BungeeCord) or standalone, install Floodgate on the backend and enable player data forwarding so WorldEditDisplay can recognise Bedrock players. See the [Floodgate setup guide](https://geysermc.org/wiki/floodgate/setup/). WorldEditDisplay then sends those players TextDisplay entities that Geyser 2.12.1 build 1311 or newer draws as the same outlines, grids and fills. Nothing needs to be installed on the proxy. If the proxy runs an older Geyser build, set `bedrock.proxy_renderer` to `particle` in `config.yml` to use particle outlines and point markers instead.

### Commands

**Admin Commands**

`/wedisplayreload` - Reload plugin configuration
- Permission: `worldeditdisplay.reload` (default: op)

**Player Commands**

`/wedisplay set <renderer> <setting> <value>` - Configure personal rendering settings
- Example: `/wedisplay set cuboid edge_color #FFD700FF`
- Permission: `worldeditdisplay.use.settings`

`/wedisplay reset <renderer> [setting]` - Reset to server defaults
- Example: `/wedisplay reset cuboid` (reset all settings)
- Example: `/wedisplay reset cuboid edge_color` (reset specific setting)

`/wedisplay show [renderer]` - Show current settings
- Example: `/wedisplay show` (show all)
- Example: `/wedisplay show cuboid` (show specific renderer)

`/wedisplay toggle` - Toggle rendering on/off
- Quick command to enable or disable selection visualization
- Explicitly enabling WED overrides automatic WorldEditCUI detection and requests a fresh copy of the current selection from WorldEdit, so WED can still render when a client registers `worldedit:cui` but does not actually draw the selection
- Disabling a manual override refreshes the current selection and hands rendering back to native WorldEditCUI
- The override is remembered across reconnects and server switches (stored in each backend server's player data)
- When rendering is handed to WorldEditCUI, the player gets a chat notice pointing at this command
- Works independently for each player

`/wedisplay reloadplayer` - Reload your personal configuration file

`/wedisplay lang <language>` - Set interface language
- Example: `/wedisplay lang en_us`
- Supported: zh_tw, en_us

`/wedisplay share invite <player>` - Invite a player to view your selection
- Permission: `worldeditdisplay.use.share.invite`

`/wedisplay share accept <player>` - Accept a pending share invitation
- Permission: `worldeditdisplay.use.share.accept`

`/wedisplay share revoke <player>` - Revoke a share you previously granted
- Permission: `worldeditdisplay.use.share.revoke`

`/wedisplay share unwatch <player>` - Stop watching another player's selection
- Permission: `worldeditdisplay.use.share.unwatch`

`/wedisplay share list [page]` - List current share relationships
- Permission: `worldeditdisplay.use.share.list`

**View All Sub-commands** *(op-only by default)*

`/wedisplay view` - Toggle view-all mode (see all online players' selections)
- Permission: `worldeditdisplay.use.view`

`/wedisplay view hide <player>` - Exclude a player from your view-all mode
- Permission: `worldeditdisplay.use.view.hide`

`/wedisplay view hideall` - Exclude all online players from view-all mode
- Permission: `worldeditdisplay.use.view.hide`

`/wedisplay view unhide <player>` - Remove exclusion for a player
- Permission: `worldeditdisplay.use.view.hide`

`/wedisplay view label` - Toggle name label display for watched selections
- Permission: `worldeditdisplay.use.view.label`

`/wedisplay view list [page]` - Show view-all monitoring status
- Permission: `worldeditdisplay.use.view.list`

### Configuration

The main configuration file is `config.yml`:

```yaml
language:
  default: "en-us"              # Default language
  auto_detect: true             # Auto-detect player's client language
  allow_player_change: true     # Allow players to change language manually

client_cui:
  handoff: true                 # Let a detected WorldEditCUI client draw selections instead of WED
  notify_on_handoff: true       # Tell players when rendering was handed to WorldEditCUI

renderer:
  cuboid:
    edge_color: "#FFD700FF"     # Color for edges in #RRGGBBAA
    edge_thickness: 0.05        # Line thickness
    grid_spacing: 8             # Grid spacing
    see_through: true           # Show edges and lines through blocks
    fill_enabled: true          # Enable face filling
    fill_see_through: false     # Keep fill faces hidden behind blocks
    fill_color: "#FF000040"     # Face fill color
    # ... more settings

player_limits:
  thickness:
    min: 0.01                   # Minimum thickness
    max: 0.5                    # Maximum thickness players can set
  # ... more limits
```

Each renderer type has its own configuration section:
- **cuboid**
<img width="2880" height="1750" alt="image" src="https://cdn.modrinth.com/data/eVvfozdY/images/5d72f189305f54de130e3cd1918a82f06dbbee53.png" />
- **polygon**
<img width="2880" height="1750" alt="image" src="https://cdn.modrinth.com/data/eVvfozdY/images/1f5ff5afe4a2ec302268a2d5ac65e80fadd02c8e.png" />
- **ellipsoid**
<img width="2880" height="1750" alt="image" src="https://cdn.modrinth.com/data/eVvfozdY/images/2641d5fc53d19b7bbeb8e3ac82266648c60c1bc2.png" />
- **cylinder**
<img width="2880" height="1750" alt="image" src="https://cdn.modrinth.com/data/eVvfozdY/images/8dad5d894ce5b09282311ea3fd61227c8603672b.png" />
- **polyhedron**
<img width="2879" height="1750" alt="image" src="https://cdn.modrinth.com/data/eVvfozdY/images/b902289ee7020086b93f6591fd3f8f30d29bf156.png" />

`see_through` controls a shape's lines and markers; `fill_see_through` controls its fill surfaces independently. Both settings are available for cuboid, cylinder, ellipsoid, polygon, and polyhedron renderers. Existing server configs and player overrides copy their current `see_through` value into the new fill setting when upgrading.

### How It Works

**Core Components**
- Packet listener intercepts WorldEdit CUI protocol messages
- Render engine creates Display Entities to visualize selections
- Configuration manager handles server-wide and per-player settings
- Language manager provides multi-language support

**Rendering Technology**

The plugin uses Minecraft's Display Entity system:
- Display entities render the visual elements
- More efficient than particle effects
- Works with vanilla clients (no mods required)

**Performance**
- Only updates when selections change
- Server admins can limit grid density and segment counts
- Each player's settings are independent

### Permissions

```yaml
worldeditdisplay.use:                    # Use visualization features (default: true)
worldeditdisplay.use.settings:           # Manage personal rendering settings (default: true)
worldeditdisplay.use.share:              # General share feature toggle (default: true)
worldeditdisplay.use.share.invite:       # Send share invitations (default: true)
worldeditdisplay.use.share.accept:       # Accept share invitations (default: true)
worldeditdisplay.use.share.revoke:       # Revoke granted shares (default: true)
worldeditdisplay.use.share.unwatch:      # Stop watching a shared selection (default: true)
worldeditdisplay.use.share.list:         # List share relationships (default: true)
worldeditdisplay.use.view:               # Toggle view-all mode (default: op)
worldeditdisplay.use.view.defaultenable: # Auto-enable view-all on join (default: op)
worldeditdisplay.use.view.hide:          # Hide players from view-all (default: op)
worldeditdisplay.use.view.list:          # List view-all monitoring status (default: true)
worldeditdisplay.use.view.label:         # Toggle name label display (default: true)
worldeditdisplay.use.view.label.defaultenable: # Auto-enable labels on join (default: true)
worldeditdisplay.reload:                 # Reload configuration (default: op)
worldeditdisplay.render.auto-enable:     # Automatically enable rendering on join (default: true)
```

**About Auto-Enable Permission**

The `worldeditdisplay.render.auto-enable` permission controls whether rendering is automatically enabled when a player joins the server:
- **With permission**: Rendering is enabled by default when logging in
- **Without permission**: Players must manually use `/wedisplay toggle` to enable rendering

This allows server admins to control which player groups have rendering enabled by default.

### Usage

**Basic Usage**
1. Use WorldEdit's `//wand` command to get the selection tool
2. Left/right click blocks to define your selection
3. The selection is automatically visualized (no extra steps needed)
4. Use `/wedisplay` commands to customize the appearance

**Customization Examples**
```bash
# Change cuboid edges to solid diamond blue
/wedisplay set cuboid edge_color #55FF55FF

# Make lines thicker
/wedisplay set cuboid edge_thickness 0.08

# Change grid spacing
/wedisplay set cuboid height_grid_division 8

# Enable face filling with half-transparent red
/wedisplay set cuboid fill_enabled true
/wedisplay set cuboid fill_color #FF000080

# Show lines through blocks but keep fill surfaces occluded
/wedisplay set cuboid see_through true
/wedisplay set cuboid fill_see_through false

# Toggle rendering on/off
/wedisplay toggle

# Reset all settings
/wedisplay reset cuboid
```

### Building

To build the plugin from source:

```bash
mvn clean package
```

The compiled jar will be in `target/WorldEditDisplay-version-platform.jar`

Building against the Paper 26.4 API requires JDK 25. The artifact still targets Java 17 bytecode, so every server version listed under [Requirements](#requirements) keeps working.

Run the Paper 1.21.11, PacketEvents 2.15.0, and Mineflayer CUI rendering test with:

```bash
./integration/mineflayer/run-e2e.sh
```

Mineflayer cannot log in to Minecraft 26.x yet, so the black-box test pins a Paper 1.21.11 server and exercises the same plugin jar that targets 26.4.

**Project Structure**
```
src/main/java/dev/twme/worldeditdisplay/
├── event/          # CUI event system
├── display/        # Render engine
│   └── renderer/   # Renderer implementations
├── config/         # Configuration management
├── lang/           # Language system
├── command/        # Command handlers
├── listener/       # Packet listeners
└── player/         # Player data management
```

### Contributing

Issues and pull requests are welcome.

### License

See [LICENSE](LICENSE) file for details.

### Credits

- **TWME-TW** - Developer

### Related Projects

- [WorldEdit](https://github.com/EngineHub/WorldEdit) - The core editing tool
- [WorldEditCUI](https://github.com/EngineHub/WorldEditCUI) - Client-side CUI mod (protocol reference)
- [PacketEvents](https://github.com/retrooper/packetevents) - Packet handling library
- [TextDisplayShapes](https://github.com/TWME-TW/TextDisplayShapes) - VirtualEntities-based shape rendering library used by the plugin
- [ClipboardCUI](https://github.com/twme-ai/ClipboardCUI) - Shows the WorldEdit clipboard paste footprint through WorldEditCUI or WorldEditDisplay
- [BrushCUI](https://github.com/twme-ai/BrushCUI) - Shows the space the WorldEdit/FAWE brush in hand would affect through WorldEditCUI or WorldEditDisplay
- [VirtualEntities](https://github.com/twme-ai/VirtualEntities) - Packet-only entity lifecycle and metadata library used by TextDisplayShapes and shared labels

---

## 繁體中文

### 關於

WorldEditDisplay 是一個 Minecraft 伺服器端插件，為 WorldEdit 增加視覺化選區渲染功能。它會攔截 WorldEdit 的 CUI（Client User Interface）協議封包，並在伺服器端使用 Display Entity 進行渲染。這表示玩家不需要安裝任何客戶端模組就能看到他們的 WorldEdit 選區。

### 功能

**選區類型**
- 長方體 - 方框選區，包含邊框線和網格顯示
- 多邊形 - 2D 多邊形邊界與垂直柱體
- 橢圓體 - 平滑的橢圓形選區
- 圓柱體 - 圓形選區，可調整高度
- 多面體 - 複雜的 3D 多面體結構

**視覺渲染**
- 使用 Minecraft 的 Display Entity (TextDisplay) 系統
- 所有視覺元素都可以自訂 HEX 顏色 (#RRGGBBAA)
- 支援長方體、多邊形與多面體的半透明表面填充
- 可調整線條粗細和網格密度
- 網格覆蓋層方便計算大小

**多語言支援**

介面支援多種語言，並可自動偵測客戶端語言：
- 繁體中文 (zh_tw)
- 英文 (en_us)

**玩家設定**

玩家可以自訂渲染偏好：
- 選擇喜歡的 HEX 顏色
- 開啟或關閉半透明表面填充
- 在伺服器限制內調整線條粗細
- 控制網格間距和密度
- 變更後立即生效

**選區分享**
- 即時與其他玩家分享你的 WorldEdit 選區
- 透過 `/wedisplay share` 進行邀請、接受、撤銷及停止觀看等操作
- 每個共享選區會自動分配一個獨特的顯示顏色
- 分享關係在伺服器重啟後仍會保持

**全覽模式** *（預設僅 op）*
- 透過 `/wedisplay view` 切換監看所有線上玩家選區的模式
- 可隱藏特定玩家的選區、切換名稱標籤，以及查看監看清單

**其他插件送出的多選區訊息**
- 渲染其他插件送出的 WorldEditCUI 多選區訊息（`+s|<shape>|<uuid>`、`+p`、`+poly`、`+col`、`+grid`），例如 [ClipboardCUI](https://github.com/twme-ai/ClipboardCUI) 的剪貼簿貼上預覽
- alpha 為 `00` 的顏色不生成實體；`+grid` 小於 1 時不畫長方體網格，與 WorldEditCUI 一致
- `+wed|outline`（WorldEditDisplay 專用提示，WorldEditCUI 會忽略）讓橢球只畫三個大圓、圓柱只畫上下兩圈和四條邊，適合頻繁移動的預覽，例如 [BrushCUI](https://github.com/twme-ai/BrushCUI) 的筆刷範圍預覽（半徑 5 的球約 100 條線，原本約 460 條）
- 更新頻繁時至少每 250 ms 渲染一次，不會一直延後到停止更新
- 選區只是整體移動（形狀、顏色不變）時，會在同一個 bundle 中 teleport 既有的線段實體，而不是刪除後重新生成

**配置系統**
- 伺服器預設值設定在 `config.yml`
- 玩家個人覆寫設定在 `player_config/*.yml`
- 無需重啟伺服器即可熱重載

### 需求

- Paper 1.19.4 ~ 26.4；Folia / Spigot 1.20 ~ 26.4
- Java 17 或更高版本（仍須符合 Minecraft 伺服器版本本身的 Java 需求；Minecraft 26.x 需要 Java 25）
- 必要插件：
  - [PacketEvents](https://github.com/retrooper/packetevents) 2.14.0+（Minecraft 26.4 需 2.15.0+）

### 安裝

1. 確保伺服器已安裝 WorldEdit 和 PacketEvents
2. 從 [releases](https://github.com/TWME-TW/WorldEditDisplay/releases) 下載對應的 jar：Paper 與 Folia 用 `WorldEditDisplay-<版本>-paper.jar`，Spigot 用 `WorldEditDisplay-<版本>-spigot.jar`
3. 放入伺服器的 `plugins` 資料夾
4. 重啟伺服器
5. 如需要可編輯 `plugins/WorldEditDisplay/config.yml`
6. 使用 `/wedisplayreload` 重新載入配置

#### 透過 Geyser 連線的基岩版玩家

基岩版不需資源包即可顯示連續輪廓、網格、選點及可選的半透明填充面。當支援文字圖元的 Geyser-Spigot 與 WorldEditDisplay 安裝於同一台伺服器時，會自動使用此渲染方式。此功能已在 Geyser-Spigot 2.12.1 build 1313 上測試。若 Geyser 不支援文字圖元，則會使用粒子顯示輪廓與選點。

填充面與 Java 版使用相同設定，例如 `/wedisplay set cuboid fill_enabled true`。三角形和非矩形的平行四邊形填充面以條帶近似呈現。

如果 Geyser 安裝在代理伺服器（Velocity、BungeeCord）上或以獨立模式執行，請在後端安裝 Floodgate 並啟用玩家資料轉發，讓 WorldEditDisplay 能辨識基岩版玩家。請參閱 [Floodgate 安裝指南](https://geysermc.org/wiki/floodgate/setup/)。WorldEditDisplay 會對這些玩家送出 TextDisplay 實體，由 Geyser 2.12.1 build 1311 以上版本轉成相同的輪廓、網格與填充面，代理伺服器上不需另外安裝任何東西。若代理伺服器上的 Geyser 版本較舊，請在 `config.yml` 將 `bedrock.proxy_renderer` 設為 `particle`，改用粒子顯示輪廓與選點。

### 指令

**管理員指令**

`/wedisplayreload` - 重新載入插件配置
- 權限：`worldeditdisplay.reload`（預設：op）

**玩家指令**

`/wedisplay set <renderer> <setting> <value>` - 設定個人渲染設定
- 範例：`/wedisplay set cuboid edge_color #FFD700FF`
- 權限：`worldeditdisplay.use.settings`

`/wedisplay reset <renderer> [setting]` - 重置為伺服器預設值
- 範例：`/wedisplay reset cuboid`（重置所有設定）
- 範例：`/wedisplay reset cuboid edge_color`（重置特定設定）

`/wedisplay show [renderer]` - 顯示當前設定
- 範例：`/wedisplay show`（顯示全部）
- 範例：`/wedisplay show cuboid`（顯示特定渲染器）

`/wedisplay toggle` - 切換渲染開關
- 快速指令來啟用或停用選區視覺化
- 玩家明確啟用 WED 時，會覆寫自動 WorldEditCUI 偵測，並主動要求 WorldEdit 重送目前選區；即使客戶端註冊了 `worldedit:cui` 但實際沒有繪製選區，WED 仍可接手顯示
- 關閉手動覆寫時會刷新目前選區，並將渲染交還給原生 WorldEditCUI
- 覆寫設定在重新連線與切換伺服器後仍會保留（存於各後端伺服器的玩家資料）
- 渲染交給 WorldEditCUI 時，玩家會收到聊天提示，告知可用此指令切換
- 每個玩家獨立運作

`/wedisplay reloadplayer` - 重新載入你的個人配置檔案

`/wedisplay lang <language>` - 設定介面語言
- 範例：`/wedisplay lang en_us`
- 可用語言：zh_tw, en_us

`/wedisplay share invite <player>` - 邀請玩家觀看你的選區
- 權限：`worldeditdisplay.use.share.invite`

`/wedisplay share accept <player>` - 接受待處理的分享邀請
- 權限：`worldeditdisplay.use.share.accept`

`/wedisplay share revoke <player>` - 撤銷你已授予的分享
- 權限：`worldeditdisplay.use.share.revoke`

`/wedisplay share unwatch <player>` - 停止觀看另一位玩家的選區
- 權限：`worldeditdisplay.use.share.unwatch`

`/wedisplay share list [page]` - 列出目前的分享關係
- 權限：`worldeditdisplay.use.share.list`

**全覽子指令** *（預設僅 op）*

`/wedisplay view` - 切換全覽模式（查看所有線上玩家的選區）
- 權限：`worldeditdisplay.use.view`

`/wedisplay view hide <player>` - 從全覽模式中排除特定玩家
- 權限：`worldeditdisplay.use.view.hide`

`/wedisplay view hideall` - 從全覽模式中排除所有線上玩家
- 權限：`worldeditdisplay.use.view.hide`

`/wedisplay view unhide <player>` - 移除玩家的排除設定
- 權限：`worldeditdisplay.use.view.hide`

`/wedisplay view label` - 切換被觀看選區的名稱標籤顯示
- 權限：`worldeditdisplay.use.view.label`

`/wedisplay view list [page]` - 顯示全覽監看狀態
- 權限：`worldeditdisplay.use.view.list`

### 配置

主要配置檔案是 `config.yml`：

```yaml
language:
  default: "zh_tw"              # 預設語言
  auto_detect: true             # 自動偵測玩家客戶端語言
  allow_player_change: true     # 允許玩家手動變更語言

client_cui:
  handoff: true                 # 偵測到 WorldEditCUI 時改由客戶端模組顯示選區
  notify_on_handoff: true       # 交接給 WorldEditCUI 時提示玩家

renderer:
  cuboid:
    edge_color: "#FFD700FF"     # 邊緣顏色 (#RRGGBBAA)
    edge_thickness: 0.05        # 線條粗細
    grid_spacing: 8             # 網格間距
    see_through: true           # 線條與邊緣可透過方塊顯示
    fill_enabled: true          # 是否啟用表面填充
    fill_see_through: false     # 填充面不透過方塊顯示
    fill_color: "#FF000040"     # 表面填充顏色
    # ... 更多設定

player_limits:
  thickness:
    min: 0.01                   # 最小粗細
    max: 0.5                    # 玩家可設定的最大粗細
  # ... 更多限制
```

每種渲染器類型都有自己的配置區段：
- **cuboid**
<img width="2880" height="1750" alt="image" src="https://cdn.modrinth.com/data/eVvfozdY/images/5d72f189305f54de130e3cd1918a82f06dbbee53.png" />
- **polygon**
<img width="2880" height="1750" alt="image" src="https://cdn.modrinth.com/data/eVvfozdY/images/1f5ff5afe4a2ec302268a2d5ac65e80fadd02c8e.png" />
- **ellipsoid**
<img width="2880" height="1750" alt="image" src="https://cdn.modrinth.com/data/eVvfozdY/images/2641d5fc53d19b7bbeb8e3ac82266648c60c1bc2.png" />
- **cylinder**
<img width="2880" height="1750" alt="image" src="https://cdn.modrinth.com/data/eVvfozdY/images/8dad5d894ce5b09282311ea3fd61227c8603672b.png" />
- **polyhedron**
<img width="2879" height="1750" alt="image" src="https://cdn.modrinth.com/data/eVvfozdY/images/b902289ee7020086b93f6591fd3f8f30d29bf156.png" />

`see_through` 控制形狀的線條與標記；`fill_see_through` 獨立控制填充面。長方體、圓柱、橢球、多邊形與多面體都可分別設定。升級時，既有伺服器設定與玩家覆寫會將原本的 `see_through` 值複製到新的填充設定。

### 運作原理

**核心組件**
- 封包監聽器攔截 WorldEdit CUI 協議訊息
- 渲染引擎建立 Display Entity 來視覺化選區
- 配置管理器處理伺服器端和玩家端設定
- 語言管理器提供多語言支援

**渲染技術**

插件使用 Minecraft 的 Display Entity 系統：
- Display 實體渲染視覺元素
- 比粒子效果更有效率
- 原版客戶端即可使用（不需要模組）

**效能**
- 只在選區變更時更新
- 伺服器管理員可限制網格密度和分段數
- 每個玩家的設定互相獨立

### 權限

```yaml
worldeditdisplay.use:                    # 使用視覺化功能（預設：true）
worldeditdisplay.use.settings:           # 管理個人渲染設定（預設：true）
worldeditdisplay.use.share:              # 分享功能總開關（預設：true）
worldeditdisplay.use.share.invite:       # 發送分享邀請（預設：true）
worldeditdisplay.use.share.accept:       # 接受分享邀請（預設：true）
worldeditdisplay.use.share.revoke:       # 撤銷已授予的分享（預設：true）
worldeditdisplay.use.share.unwatch:      # 停止觀看共享選區（預設：true）
worldeditdisplay.use.share.list:         # 列出分享關係（預設：true）
worldeditdisplay.use.view:               # 切換全覽模式（預設：op）
worldeditdisplay.use.view.defaultenable: # 登入時自動啟用全覽模式（預設：op）
worldeditdisplay.use.view.hide:          # 從全覽模式隱藏玩家（預設：op）
worldeditdisplay.use.view.list:          # 列出全覽監看狀態（預設：true）
worldeditdisplay.use.view.label:         # 切換名稱標籤顯示（預設：true）
worldeditdisplay.use.view.label.defaultenable: # 登入時自動啟用名稱標籤（預設：true）
worldeditdisplay.reload:                 # 重新載入配置（預設：op）
worldeditdisplay.render.auto-enable:     # 登入時自動啟用渲染（預設：true）
```

**關於自動啟用權限**

`worldeditdisplay.render.auto-enable` 權限控制玩家加入伺服器時是否自動啟用渲染：
- **擁有權限**：登入時預設啟用渲染
- **沒有權限**：玩家必須手動使用 `/wedisplay toggle` 來啟用渲染

這讓伺服器管理員可以控制哪些玩家群組預設啟用渲染。

### 使用方式

**基本使用**
1. 使用 WorldEdit 的 `//wand` 指令取得選取工具
2. 左鍵/右鍵點擊方塊來定義選區
3. 選區會自動視覺化（不需要額外步驟）
4. 使用 `/wedisplay` 指令來自訂外觀

**自訂範例**
```bash
# 將長方體邊緣改為不透明的鑽石藍色
/wedisplay set cuboid edge_color #55FF55FF

# 增加線條粗細
/wedisplay set cuboid edge_thickness 0.08

# 變更高度網格分割
/wedisplay set cuboid height_grid_division 8

# 啟用半透明的紅色表面填充
/wedisplay set cuboid fill_enabled true
/wedisplay set cuboid fill_color #FF000080

# 線條透視顯示，但填充面仍被方塊遮擋
/wedisplay set cuboid see_through true
/wedisplay set cuboid fill_see_through false

# 切換渲染開關
/wedisplay toggle

# 重置所有設定
/wedisplay reset cuboid
```

### 建置

從原始碼建置插件：

```bash
mvn clean package
```

編譯後的 jar 檔會在 `target/WorldEditDisplay-version-platform.jar`

以 Paper 26.4 API 建置需要 JDK 25；產物仍以 Java 17 bytecode 為目標，因此 [需求](#需求) 中列出的所有伺服器版本都能繼續運作。

**專案結構**
```
src/main/java/dev/twme/worldeditdisplay/
├── event/          # CUI 事件系統
├── display/        # 渲染引擎
│   └── renderer/   # 渲染器實作
├── config/         # 配置管理
├── lang/           # 語言系統
├── command/        # 指令處理器
├── listener/       # 封包監聽器
└── player/         # 玩家資料管理
```

### 貢獻

歡迎提交 Issue 和 Pull Request。

### 授權

詳見 [LICENSE](LICENSE) 文件。

### 製作

- **TWME-TW** - 開發者

### 相關專案

- [WorldEdit](https://github.com/EngineHub/WorldEdit) - 核心編輯工具
- [WorldEditCUI](https://github.com/EngineHub/WorldEditCUI) - 客戶端 CUI 模組（協議參考）
- [PacketEvents](https://github.com/retrooper/packetevents) - 封包處理函式庫
- [TextDisplayShapes](https://github.com/TWME-TW/TextDisplayShapes) - 此插件使用、基於 VirtualEntities 的形狀渲染函式庫
- [ClipboardCUI](https://github.com/twme-ai/ClipboardCUI) - 透過 WorldEditCUI 或 WorldEditDisplay 顯示 WorldEdit 剪貼簿的貼上範圍
- [BrushCUI](https://github.com/twme-ai/BrushCUI) - 透過 WorldEditCUI 或 WorldEditDisplay 顯示手上 WorldEdit/FAWE 筆刷的作用範圍
- [VirtualEntities](https://github.com/twme-ai/VirtualEntities) - TextDisplayShapes 與共享標籤使用的封包虛擬實體生命週期與 metadata 函式庫

---

<div align="center">

**Made with ❤️ by TWME-TW**

</div>
