# TickInspector

**TickInspector** brings Carpet Mod's `/profile`, Carpet TIS Addition's `/lifetime`, `/tickwarp`, and tick-rate inspection rules to Minecraft `26.4.1` / NeoForge `26.4.1.5-beta` on top of **RollingGate `1.2.0`** and **AnvilLib `2.0.1`**, using only **2 minimal Mixins**.

**TickInspector** 将 Carpet Mod 的 `/profile`、Carpet TIS Addition 的 `/lifetime`、`/tickwarp` 与刻性能分析规则移植至 Minecraft `26.4.1` / NeoForge `26.4.1.5-beta`，基于 **RollingGate `1.2.0`** 与 **AnvilLib `2.0.1`** 构建，仅使用 **2 个极简 Mixin**。

## Commands / 命令

- `/profile [health [ticks] | entities [ticks]]` — Sample tick timing per dimension, overhead, and top entity counts.
- `/lifetime [tracking start|stop|restart | realtime | filter <entity_type> set|clear | <entity_type> [spawning|removal|lifetime]]` — Track entity spawn/removal reasons, hourly rates, and min/avg/max lifetimes.
- `/tickwarp <ticks> | stop` — Convenience wrapper around vanilla `ServerTickRateManager` sprint.

## Rules / 规则 (`/rg category tick_inspector`)

- `commandProfile`, `commandLifeTime`, `commandTickWarp`
- `tileTickLimit`, `yeetIdleMspt`, `tickFreezeDeep`, `syncServerMsptMetricsData`

## Requirements / 依赖

- Minecraft `26.4.1` / NeoForge `26.4.1.5-beta`+
- Java `25`
- [RollingGate](https://github.com/Anvil-Dev/RollingGate) `1.2.0`+
- [AnvilLib](https://github.com/Anvil-Dev/AnvilLib) `2.0.1`+

## License

LGPL-3.0 — see [LICENSE](LICENSE).
