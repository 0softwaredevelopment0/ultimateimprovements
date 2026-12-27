# Security and moderation

This page summarizes the authentication, moderation and protective systems documented in the source and bundled guide. Security controls must be configured deliberately; do not enable a feature on a production server without understanding its network and permission requirements.

## Authentication

UI-Auth provides registration and login using a custom dialog/screen rather than asking players to type passwords into public chat.

Documented features include:

- Argon2id password hashing;
- configurable password policy (default length 8–64 characters, with digit, lowercase, uppercase and special-character requirements);
- a configurable list of common/forbidden passwords;
- IP checks and account-per-IP limits;
- persisted login sessions and timeouts;
- maximum incorrect attempts and lockouts;
- administrative force-login, registration reset and session reset;
- GitHub-based OAuth 2FA;
- suppression of command log lines from players who are not authenticated yet.

### Command log suppression before login

An unauthenticated player is frozen and every command is cancelled by UI-Auth, but the server writes `issued server command: /...` to the console before the command event runs. A player who spams commands while the login window is open can therefore flood the server log even though nothing executes. With **auth.hide_unauthenticated_command_logs = true** (default), UI-Auth's Log4J filter drops those command lines while the sender is still pending authentication — except for commands on the pre-login allow-list (`/ui auth`, `/ui auth login …`), which are legitimate and stay in the log. The same allow-list is used by the execution gate in UI-Auth, so blocked commands are exactly the ones that are hidden. A blocked command is answered with `messages.auth.messages.command_not_whitelisted` / `messages_ru.auth.messages.command_not_whitelisted` in **UI-Auth.toml** ("command is not whitelisted in the auth config — check using tab-completion or `/ui auth whitelist`"); the auth dialog is re-opened as with any other blocked action. `/ui auth whitelist [page]` (permission `ui.command.auth.whitelist`, default everyone) prints a paginated `/ui help`-style chat menu of the pre-login allow-list and is itself on that list, so a frozen player can always inspect which commands are allowed; `/ui auth` tab-completion before login offers `login` and `whitelist`. Authenticated players and console commands are unaffected, and the setting is re-read on every log event so `/ui reload` applies immediately. Set it to `false` to keep logging every attempt.

### Password handling

Password length does not meaningfully affect login cost: Argon2id's fixed memory and pass parameters dominate the hash, and the extra input is only a few bytes. The default 64-character limit is plenty for passphrases. Do not raise the maximum "for security" — a larger maximum does not make passwords safer, only more awkward to type. The policy is read only from `[auth.password]` (`min_length`, default 8; `max_length`, default 64); the config validator accepts values up to 1024, and that value is also the dialog field limit. The old flat `auth.min_password_length`/`auth.max_password_length` aliases were removed and are cleaned from existing configs on load.

Player registration, password change and login use the plugin dialog flow. Do not use chat, public command arguments or external logs to transmit a player's password.

The administrative console form **/ui auth changepassword other \<nick\> \<new_password\>** accepts a password argument. That can expose the secret through shell history, terminal capture or command logging. Prefer the dialog path for players where possible and restrict console access. Player-initiated resets of another player's password require the `ui.command.auth.changepassword.other` permission (default OP), sudo mode, and a confirmation screen; self-service uses `/ui auth changepassword self` (`ui.command.auth.changepassword.self`, default everyone).

### Lockouts

Incorrect login attempts can lock both the account and the associated IP. Lockout state is persisted in the database, so reconnecting or restarting does not erase it. The penalty increases according to the configured backoff multiplier and is capped by the configured maximum duration. The implementation serializes password checks for an account/IP to prevent parallel submit bursts from bypassing the attempt limit.

### Invulnerable flag on join

An `Invulnerable` NBT flag can be intentional, for example a staff member made immortal with `/ui god`. The auth system therefore leaves it alone by default. **auth.clear_stale_invulnerability = true** restores the old defensive behaviour and clears the flag on every join, which also removes leftovers of an interrupted authentication freeze that would otherwise keep a player immortal across relogs.

### Proxy-aware IP detection

The implementation reads the proxy-aware client address from Paper's player connection API. With Velocity, configure forwarding correctly so the backend receives the real client address.

Missing, unresolved, wildcard and multicast addresses are rejected instead of silently treating the proxy address as the player. Loopback addresses are accepted by default for local testing; **auth.reject_loopback_ips = true** can reject them.

Do not expose the authentication callback or backend to untrusted networks without reviewing the server's proxy and firewall configuration.

### GitHub 2FA network warning

The documented GitHub OAuth callback listener uses plain HTTP. Set **auth.twofa.github.public_url** to an HTTPS reverse-proxy endpoint, or keep the callback port reachable only through a trusted network/VPN. Do not expose the callback directly to the public internet over plain HTTP. The OAuth state/code travel through the callback URL.

See **UI-Auth.toml** for the current keys and comments.

## Punishments

UI-Punish includes:

- kick, ban, mute and warn;
- temporary and permanent durations;
- optional IP and hardware-ID scopes;
- expiration handling;
- active punishment listings and pardon operations;
- punishment history/logging;
- configurable kick screens and chat messages.

Example command shape:

- **/ui punish ban <player> -t 7d -r "Abuse"**
- **/ui punish mute <player> -t 30m -r "Spam"**
- **/ui punish <player> warn <reason>**
- **/ui punish actionlist**

The command guide also documents **-t inf** (permanent), **-ip** and **-hw** options. All flags use space-separated values (`-t 1h -r "<white>Abuse"`). Check **/ui help punish** for exact current syntax and subcommands.

Punishment messages are MiniMessage templates in **UI-Punish.toml**; documented substitutions include **%player%**, **%punisher%**, **%reason%**, **%duration%** and **%discord_url%**.

## Whitelists and access control

The plugin maintains its own database-backed whitelist and blacklist systems, separate from the vanilla whitelist. There are also OP whitelist and OP blacklist controls. Player nicknames are stored exactly as typed (`Smile_W` stays `Smile_W`), while all membership checks and duplicate detection compare them case-insensitively.

The vanilla `/whitelist` command keeps working, but every execution prints a deprecation notice asking to use `/ui whitelist | /ui blacklist` instead: running two independent whitelists side by side can cause confusing access conflicts. For players both command names are clickable — hover shows a hint and click inserts the command into chat. The notice text is `messages.plugin_hide.whitelist_deprecated` in **UI-Core.toml**.

Because these controls affect operator privileges and login access, test their behavior with a controlled account before enabling them on a production server. Use the in-game help for exact commands and temporary-operation flags.

Every scheduled add or remove on the whitelist, blacklist, OP whitelist and OP blacklist (`-t <time>` on add/remove, or an expiring `*-temp` entry) announces a countdown to the affected player only. The warning is a generic action line — “you will be added to the OP whitelist in 5 minutes” or “you will be removed from the blacklist in 2 hours” — so it works for both positive and negative outcomes. OP-list warnings respect the corresponding OP-list feature switch. The cadence mirrors the scheduled restart: the first message shows the exact remaining time, then messages are sent at every threshold in `access_control.warnings.warning_times` (default `1h`, `30m`, `15m`, `5m`, `1m`, `45s`, `30s`, `15s`), and finally every second once `access_control.warnings.second_report_from` (default `10s`) is reached. The section lives in **UI-Punish.toml**; the action texts are `messages[_en].punishment.timed.addition_warning` / `removal_warning`, with `removal_kick` / `readded_notice` kept for the plain whitelist, in **UI-Core.toml**. When the removal executes while the player is online, they are kicked immediately with the expiry message. Warnings stop automatically when the schedule is replaced or cancelled, when the player is re-added, or when the list is disabled. `/ui whitelist list`, `/ui blacklist list`, `/ui opwhitelist list` and `/ui opblacklist list` show the same pending operations in chat: red nicks will be removed, gray nicks will be added, each with the remaining time. `/ui liststatus` and `/ui opliststatus` provide the same information per player.

If an add cancels a pending removal, the player gets the `timed.readded_notice` message (“added back — you will not be removed”). An offline player receives it on their next join (the notice is persisted for up to seven days). Rejoining while a removal is still pending resets the countdown, so the player is immediately told the exact remaining time again.

Running the opposite command cancels a pending operation (for example `/ui blacklist remove <player>` while an addition is pending, or `/ui blacklist off` while a delayed enable is pending). When the command itself changes nothing because it only undoes the schedule, the output names the cancelled operation and the remaining time instead of reporting "not found"/"already in the list"; with no pending operation the normal message is shown. `list` does not show the cancelled entry anymore.

When a pending schedule is exactly what keeps the player out, the countdown cannot reach them in chat, so it is appended to the kick reason instead: a player scheduled for a whitelist addition sees “you will be added to the whitelist in …” below the normal whitelist kick text, and a player scheduled for a blacklist removal sees the equivalent line below the blacklist kick text. The appended line reuses the same `addition_warning` / `removal_warning` message and unit words, and is only shown while the operation is still pending.

Vanilla `/stop` and `/restart` also remain available but are deprecated. A player request is forwarded to the console: the console must type the same command within `power.vanilla_confirm_seconds` (default 15 s); the player cannot self-confirm. On confirmation the player is notified and the action runs after `power.vanilla_execute_delay_ticks` (default 20 ticks). A console-initiated command needs the same repeat-within-the-window confirmation. Without confirmation both sides receive a timeout notice. Both commands are in the sudo dangerous-command list by default and use `ui.command.power.off` / `ui.command.power.reboot` (OP-only by default).

The generic command policy (`command_policy.enabled`, off by default) blocks every prefix listed in `command_policy.disabled_commands` (empty by default) with error 011. It applies to players and the console/RCON equally; the list is fully configurable.

Vanilla `/op` and `/deop` keep their vanilla behaviour and are not overridden. The plugin only gates the dispatch: the first player execution is cancelled with a deprecation notice (clickable `/ui op` / `/ui deop` suggestions) and a request to repeat the exact command within `op.vanilla_confirm_seconds` (default 15 s); the repeated command runs as vanilla (permissions, argument handling, `ops.json` update, target notification), after which the plugin's OP list is reconciled against the real `ops.json` set. Without a repeat the action is cancelled by a timeout notice. The console is not asked to confirm. The existing OP whitelist/blacklist checks continue to run on their own. Both commands are in the sudo dangerous-command list by default; the sudo gate uses `ui.command.op` / `ui.command.deop` (OP-only by default).

## Anti-cheat and server guards

The family includes multiple layers:

- **Player check/freeze:** moderators can freeze a player for investigation.
- **PacketGuard:** limits/guards packet payloads and protects against malformed or oversized traffic.
- **RedstoneGuard:** limits excessive redstone update activity.
- **BotProtection:** join-rate protection.
- **CreativeItemValidator:** validates creative-mode items and their data.
- **Command block tracker:** enumerates active command blocks and their locations.
- **Server lockdown:** additional protection during a bot attack or other incident.
- **Console lockdown:** restricts dangerous console interactions.
- **GSit spin guard:** optional mitigation for a documented GSit version-mismatch invisibility issue.

Bypass permissions exist for selected subsystems. Do not grant them broadly. See [Permissions](permissions.md).

## Offline inventory editing

**/ui invsee <player>** and **/ui endersee <player>** support online and offline players.

- Online inventories are edited through the live player API.
- Offline inventories are read from and written to the player's .dat file.
- Before offline saves, a backup file named like **<uuid>-backup.dat** is created beside the player data file.
- The implementation looks up the correct world player-data folder, including Multiverse-style world layouts.

This is a high-impact administrative feature. Restrict its permissions, make regular world/player-data backups and avoid editing the same offline player file from another tool while the server is running.

## Security checklist

- Use least-privilege groups; do not grant ui.* to ordinary players or broad staff ranks by default.
- Keep GitHub OAuth callback traffic behind HTTPS or a trusted network.
- Verify Velocity forwarding and firewall rules before enabling IP-based auth.
- Restrict force-login, password resets, OP changes, sudo, lockdown, power management and offline inventory editing.
- Keep UI-Core and every addon on the same release.
- Back up the shared SQLite DB and player data before migrations or bulk moderation operations.
