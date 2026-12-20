# Installation and updates

## Requirements

The current build targets:

- **Paper 26.3+** or a compatible Paper fork. Compatibility with a fork should be verified using the exact plugin release.
- **Java 26 or newer**.
- A server where Paper's modern plugin loader and bootstrap APIs are available.

Spigot and legacy Bukkit-only servers are not supported. Do not try to install only selected addons: the project is designed and released as one family.

## Install from a release

1. Open the [GitHub Releases](https://github.com/0softwaredevelopment0/ultimateimprovements/releases) page.
2. Download the distribution archive for the release, or download the individual \`UI-*-all.jar\` files.
3. Stop the server and make a backup of the current plugin data folder.
4. Put **all 22 JARs** (UI-Core plus the 21 addon JARs) into the server's \`plugins/\` directory.
5. Start the server and inspect the console for plugin-load errors.
6. Confirm that \`UI-Core\` and the addons loaded, then check \`/ui help\` and \`/ui addon list\`.

Do not mix JARs from different releases. The family uses explicit plugin dependencies and shared APIs; mixed versions can lead to class-loading or linkage errors.

## Datapack-free content (UI-Datapack)

No datapack files are shipped or registered any more (zero-pack mode). The **UI-Datapack** plugin registers the former pack content from code: enchantments and tags through Paper lifecycle APIs at bootstrap, then custom structures, loot tables and advancements through NMS registry injection when the plugin enables. Vanilla worldgen entries are not replaced with full JSON copies; targeted edits are applied from the \`[datapack.worldgen_overrides]\` lists in \`UI-Datapack.toml\` to the values already loaded from the current server version (for example \`minecraft:overworld sea_level = -64\`). Older materialised packs under \`plugins/UltimateImprovements/datapack/\` and \`world/datapacks/ui-datapack*\` are removed automatically at startup. The settings are in:

\`plugins/UltimateImprovements/configs/UI-Datapack.toml\`

Relevant settings include:

- \`datapack.enabled\` — master switch.
- \`datapack.lang\` — a language code such as \`"en"\`/\`"ru"\`, or \`"auto"\`; selects the advancement message section (\`[messages]\` for English, \`[messages_ru]\` for Russian, \`[messages_<code>]\` for a custom language).
- \`datapack.position\` — legacy compatibility key; has no effect in zero-pack mode.
- \`datapack.modules.*\` — feature-level content switches.

Registry injection happens during startup. Restart after changing these settings.

## First-start data layout

The family shares one data directory:

\`\`\`text
plugins/
└── UltimateImprovements/
    ├── database.db
    ├── configs/
    │   ├── UI-Core.toml
    │   ├── UI-Shared.toml
    │   ├── UI-MBS.toml
    │   └── ... one file per config owner
    ├── logs/
    └── addon-owned files
\`\`\`

The exact set of generated TOML files is defined by the current AddonCatalog. Missing config files are generated from templates bundled in the JARs. See [Configuration](configuration.md).

## Updating

The family has **no in-game updater**. Releases are distributed as GitHub
release JARs, and updating is a manual server-side operation: stop the server,
replace the JARs, restart. The old \`/ui update\` + \`/ui swapjar\` pair was
removed in \`1.24.0-alpha.4\` — a runtime JAR swap cannot take effect on Paper's
plugin loader without a restart, and the download step targeted an outdated
release layout.

### Manual update

1. Read the release notes and check the supported Paper/Java versions.
2. Stop the server.
3. Back up \`plugins/UltimateImprovements/\` and the existing UI JARs.
4. Replace the complete family with the JARs from the same release. Every
   \`UI-*.jar\` must come from that one release — never mix versions, and never
   replace only UI-Core or a single addon.
5. Start the server and review the startup log.
6. Verify modules and important systems in-game.

Configuration and database files are kept as-is; new or changed keys are
merged into the existing TOMLs on startup.

### What remains in-game

There is no download, version-compare or JAR-swap command. Only diagnostics and
server-side management are left:

| Feature | What it does |
|---|---|
| Startup banner | Prints plugin, API, server and Bukkit versions on every start. |
| API compatibility check | Warns when the server API is older than \`min_api_version\`; toggle \`[version_check] enabled\`, default \`true\` in \`UI-Core.toml\`. |
| LuckPerms check | Reports in the console whether LuckPerms is present. |
| \`/ui addon list\` / \`/ui addon status <addon>\` | Shows loaded addons and their versions. |
| \`/ui plugin\` | Manages other installed plugins (not the UI family). |
| \`/ui uninstall\` | Deletes every \`UI-*.jar\` from \`plugins/\`. Disabled by default, requires \`ui.command.uninstall\`, the \`uninstall\` nickname list in \`UI-Other.toml\` and an active sudo session; restart to finish the removal. |

The commands \`/ui checkver\`, \`/ui updatejar\`, \`/ui update\` and \`/ui swapjar\`
and their permissions (\`ui.command.checkver\`, \`ui.command.updatejar\`,
\`ui.command.swapjar\`) no longer exist.

Read the command's confirmation and status messages before proceeding. Keep a
manual backup before any destructive action.

## Verify installation

Run:

\`\`\`text
/ui help
/ui addon list
/ui modules
\`\`\`

Then verify:

- all expected UI plugins are shown as loaded by the server;
- the addon list does not report missing family members;
- essential modules initialized successfully;
- no configuration parse, database or class-loading errors appear in the console;
- the bundled datapack and custom registry content are available after startup.

## Rollback

1. Stop the server.
2. Restore the previous complete set of UI JARs.
3. Restore the matching data-folder backup if the new release migrated data or changed persistent state.
4. Start the server and inspect the log.

Do not restore only an old database while leaving newer configuration or JARs without checking the release's migration notes.
