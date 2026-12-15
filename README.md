# GreatCombat

[![CodeFactor](https://www.codefactor.io/repository/github/enc0urager/greatcombat/badge)](https://www.codefactor.io/repository/github/enc0urager/greatcombat) [![JitPack](https://jitpack.io/v/Enc0urager/GreatCombat.svg)](https://jitpack.io/#ru.encourager/GreatCombat/GreatCombat)

GreatCombat prevents combat logging on Minecraft servers. By default, each PvP hit starts or resets a **30-second timer** for both players. A player who logs out before the timer expires dies.

[Download](https://github.com/Enc0urager/GreatCombat/releases) · [English documentation](https://encourager.gitbook.io/greatplugins/greatplugins-en) · [Документация на русском](https://encourager.gitbook.io/greatplugins)

## Configuration

After the first server start, you'll find the settings in `plugins/GreatCombat/`.

- [`config.yml`](core/src/main/resources/resources-en/config.yml) — Set the combat duration and logout penalty, restrict commands and teleports, and add cooldowns for items such as golden apples.
- [`messages.yml`](core/src/main/resources/resources-en/messages.yml) — Customize the boss bar, action bar and messages players see when combat starts or ends.
- [`scoreboard.yml`](core/src/main/resources/resources-en/scoreboard.yml) — Show the remaining time and each opponent's name, health and ping.

With PlaceholderAPI installed, set `use-papi: true` in `config.yml` to use placeholders in messages and scoreboards.

## Support

For help, message `_encourager_` or `overwritemc` on Discord.

To [report a bug](https://github.com/Enc0urager/GreatCombat/issues), include your server software and version, the GreatCombat version, and steps to reproduce the issue.

## Developer API

Use the [GreatCombat API](https://encourager.gitbook.io/greatplugins/greatplugins-en/using-the-api) to check whether a player is in combat or listen for combat events. Add the JitPack repository and the API dependency to your Maven project.

```xml
<repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
</repository>

<dependency>
    <groupId>ru.encourager.greatcombat</groupId>
    <artifactId>api</artifactId>
    <version>2.0.0</version>
    <scope>provided</scope>
</dependency>
```
