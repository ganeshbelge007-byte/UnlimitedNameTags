# UnlimitedNameTags v2.0.4

Paper 26.3 plugin source project. Requires Java 25 at build and server runtime.

## Features
- YAML-defined tags and LuckPerms primary-group mapping
- Player-selectable nametag GUI with permission checks
- Admin set/clear/reload/list commands
- MiniMessage formatting and optional PlaceholderAPI expansion
- YAML persistence for manual player selections
- Scoreboard-team nametag prefixes

## Build
1. Install JDK 25 and Maven 3.9+.
2. Open this folder in a terminal.
3. Run `mvn clean package`.
4. The plugin JAR will be in `target/UnlimitedNameTags-2.0.4.jar`.

The Paper API, LuckPerms API and PlaceholderAPI are compile-only dependencies; the server supplies them. Install LuckPerms and/or PlaceholderAPI separately if you want those integrations.

## Install
1. Copy `target/UnlimitedNameTags-2.0.4.jar` into the server's `plugins` folder.
2. Start the server once, then edit `plugins/UnlimitedNameTags/groups.yml`.
3. Restart or run `/untags reload`.

## Commands
- `/untags gui` — open tag selector
- `/untags list` — list configured tag IDs
- `/untags set <player> <tagId>` — admin-set a player's manual tag
- `/untags clear <player>` — remove manual selection; LuckPerms mapping may apply again
- `/untags reload` — reload YAML files

## Permissions
- `unlimitednametags.use` — open GUI
- `unlimitednametags.admin` — administer all tags
- `unlimitednametags.tag.<id>` — select an individual tag

## LuckPerms mapping
Edit `rank-mapping` in `groups.yml`. The left side is the LuckPerms primary group and the value is a tag ID under `tags`.

## Important compatibility note
The plugin uses the main server scoreboard to publish nametag prefixes. Other plugins that replace the main scoreboard or manage the same player's scoreboard teams can conflict. ProtocolLib is not required by this implementation. Vault is not used because Vault does not provide rank-group data; LuckPerms is the rank integration.
