package com.ultimateimprovements.config;

import java.util.ArrayList;
import java.util.List;

/**
 * All validation rules for the composite config (per-addon TOML files).
 * <p>
 * Extracted from {@link ConfigIntegrityValidator} to reduce class size.
 */
final class ConfigRules {

    private ConfigRules() {}

    enum ValueType { BOOLEAN, INT, DOUBLE, STRING, STRING_LIST, INT_LIST, DOUBLE_LIST }

    static class Rule {
        final String key;
        final ValueType type;
        final double min;
        final double max;
        final boolean notEmpty;
        final boolean notBlank;
        final String regex;
        final int maxLength;
        final String description;

        Rule(String key, ValueType type, double min, double max,
             boolean notEmpty, boolean notBlank, String regex,
             int maxLength, String description) {
            this.key = key;
            this.type = type;
            this.min = min;
            this.max = max;
            this.notEmpty = notEmpty;
            this.notBlank = notBlank;
            this.regex = regex;
            this.maxLength = maxLength;
            this.description = description;
        }
    }

    // =========================
    // FACTORY METHODS
    // =========================
    static Rule bool(String key) {
        return new Rule(key, ValueType.BOOLEAN, 0, 0, false, false, null, 0, "");
    }

    static Rule integer(String key, int min, int max) {
        return new Rule(key, ValueType.INT, min, max, false, false, null, 0, "");
    }

    static Rule integer(String key, int min, int max, String desc) {
        return new Rule(key, ValueType.INT, min, max, false, false, null, 0, desc);
    }

    static Rule dbl(String key, double min, double max) {
        return new Rule(key, ValueType.DOUBLE, min, max, false, false, null, 0, "");
    }

    static Rule dbl(String key, double min, double max, String desc) {
        return new Rule(key, ValueType.DOUBLE, min, max, false, false, null, 0, desc);
    }

    static Rule string(String key, boolean notEmpty, int maxLength) {
        return new Rule(key, ValueType.STRING, 0, 0, notEmpty, false, null, maxLength, "");
    }

    static Rule notBlank(String key, int maxLength) {
        return new Rule(key, ValueType.STRING, 0, 0, true, true, null, maxLength, "");
    }

    static Rule stringList(String key) {
        return new Rule(key, ValueType.STRING_LIST, 0, 0, false, false, null, 0, "");
    }

    static Rule intList(String key) {
        return new Rule(key, ValueType.INT_LIST, 0, 0, false, false, null, 0, "");
    }

    /** A string that must be one of {@code values} (case-sensitive, as documented). */
    static Rule stringEnum(String key, String... values) {
        String regex = "^(?:" + String.join("|", values) + ")$";
        return new Rule(key, ValueType.STRING, 0, 0, false, false, regex,
                values.length == 0 ? 0 : 64, "");
    }

    /**
     * A duration text such as {@code 30s}, {@code 5m}, {@code 2h}, {@code 1d} or
     * a combined {@code 1h30m} (units: s, m, h, d; case-insensitive). A bare
     * {@code 0} is allowed because enabled features accept it as "disabled".
     */
    static Rule duration(String key) {
        String regex = "(?i)(?:0|(?:\\d+\\s*[smhd]\\s*)+)";
        return new Rule(key, ValueType.STRING, 0, 0, true, false, regex, 32, "");
    }

    // =========================
    // VALIDATION RULES
    // =========================

    /** Equipment slots accepted by {@code enchantments.<id>.active_slots}. */
    private static final String[] ACTIVE_SLOT_GROUPS = {
            "ANY", "MAINHAND", "OFFHAND", "HAND", "FEET", "LEGS", "CHEST", "HEAD",
            "ARMOR", "BODY", "SADDLE"};

    static final List<Rule> ALL = build();

    /**
     * Builds the rule list. Most rules are literal; the custom enchantments are
     * generated from {@code Enchantments.IDS} so a new enchantment cannot be
     * forgotten here.
     */
    private static List<Rule> build() {
        List<Rule> rules = new ArrayList<>(List.of(
            integer("config.read_timeout_sec", 1, 300, "Таймаут чтения одного конфиг-TOML, сек (медленный файл = бэкап + регенерация)"),
            integer("reload.slow_threshold_ms", 0, 3_600_000,
                    "Порог предупреждения о медленной загрузке/выгрузке аддона или модуля, мс (по умолчанию 10000)"),
            bool("bstats.enabled"),

            bool("placeholderapi.override_version"),
            string("placeholderapi.version", false, 32),

            bool("debug.startup_scans"),

            // AI assistant (UI-AI.toml)
            integer("ai.config_revision", 0, 1_000_000),
            bool("ai.enabled"),
            bool("ai.breaker"),
            string("ai.api_url", false, 2048),
            string("ai.api_key", false, 4096),
            string("ai.model", true, 128),
            dbl("ai.temperature", 0.0, 2.0),
            bool("ai.thinking"),
            stringEnum("ai.thinking_effort", "minimal", "low", "medium", "high", "xhigh", "max", "ultra"),
            bool("ai.thinking_show_console"),
            bool("ai.thinking_show_players"),
            bool("ai.tool_show_console"),
            bool("ai.tool_show_players"),
            integer("ai.max_tokens", 1, 32768),
            integer("ai.timeout_sec", 1, 300),
            integer("ai.max_tool_iterations", 1, 30),
            integer("ai.repeated_tool_limit", 1, 10),
            string("ai.repeated_tool_warning", false, 1000),
            string("ai.repeated_tool_error", false, 1000),
            integer("ai.empty_retries", 0, 10),
            integer("ai.empty_retry_delay_ms", 0, 60000),
            string("ai.empty_retry_prompt", false, 2000),
            string("ai.empty_response_error", false, 1000),
            integer("ai.chat_history_size", 1, 10000),
            integer("ai.read_default_limit", 1, 1000),
            integer("ai.read_max_limit", 1, 1000),
            string("ai.log_file", true, 2048),
            integer("ai.write_chat_limit", 1, 8192),
            integer("ai.write_private_limit", 1, 8192),
            integer("ai.execute_console_limit", 1, 8192),
            integer("ai.execute_terminal_limit", 1, 8192),
            integer("ai.execute_terminal_timeout_sec", 1, 120),
            bool("ai.tools.server_status"),
            bool("ai.tools.read_chat"),
            bool("ai.tools.reply"),
            bool("ai.tools.read_logs"),
            bool("ai.tools.execute_console"),
            bool("ai.tools.execute_terminal"),
            bool("ai.tools.block_ai"),
            bool("ai.tools.trusted_players"),
            bool("ai.tools.appeal_actions"),
            stringList("ai.tools.execute_terminal_whitelist"),
            stringList("ai.trusted_players"),
            string("ai.trusted_players_description", true, 4000),
            string("ai.trusted_players_action_description", true, 512),
            string("ai.trusted_players_page_description", true, 512),
            string("ai.trusted_players_info", false, 20000),
            string("ai.trusted_players_empty", false, 1000),
            string("ai.trusted_players_list_header", false, 1000),
            string("ai.trusted_players_list_line", false, 1000),
            string("ai.trusted_players_invalid_action", false, 1000),
            string("ai.terminal_permission", false, 256),
            integer("ai.final_answer_limit", 0, 8192),
            integer("ai.status_recent_minutes", 1, 1440),
            integer("ai.status_recent_lines", 1, 200),
            bool("ai.broadcast_players"),
            bool("ai.broadcast_console"),
            string("ai.response_permission", false, 256),
            string("ai.error_permission", false, 256),
            bool("ai.errors_to_console"),
            string("ai.prefix", false, 512),
            string("ai.private_prefix", false, 512),
            bool("ai.allow_interactive_tags"),
            string("ai.block_message_timed", false, 2000),
            string("ai.block_message_permanent", false, 2000),
            string("ai.block_unblock_notice", false, 2000),
            string("ai.block_ai_description", true, 4000),
            string("ai.block_ai_player_description", true, 512),
            string("ai.block_ai_time_description", true, 512),
            string("ai.block_ai_reason_description", true, 512),
            string("ai.block_ai_reason_required", false, 1000),
            string("ai.block_ai_result", false, 2000),
            string("ai.block_ai_log_reason", false, 2000),
            string("ai.block_ai_log_line", false, 4000),
            string("ai.block_unblock_log_reason", false, 2000),
            string("ai.block_unblock_log_line", false, 4000),
            integer("ai.appeal_messages_per_continue", 1, 10),
            integer("ai.appeal_max_continues", 0, 100),
            integer("ai.appeal_max_message_length", 1, 4000),
            integer("ai.appeal_max_history", 2, 100),
            integer("ai.appeal_max_reason_length", 1, 4000),
            string("ai.appeal_no_response_reason", false, 1000),
            string("ai.appeal_actions_description", true, 4000),
            string("ai.appeal_action_description", true, 512),
            string("ai.appeal_reason_description", true, 512),
            string("ai.appeal_reason_required", false, 1000),
            string("ai.appeal_reason_invalid", false, 1000),
            string("ai.appeal_system_prompt", false, 200000),
            string("ai.appeal_prompt", false, 200000),
            string("ai.appeal_not_blocked", false, 2000),
            string("ai.appeal_disabled", false, 2000),
            string("ai.appeal_waiting", false, 2000),
            string("ai.appeal_no_messages", false, 2000),
            string("ai.appeal_usage", false, 2000),
            string("ai.appeal_too_long", false, 2000),
            string("ai.appeal_only_players", false, 2000),
            string("ai.appeal_already_decided", false, 4000),
            string("ai.appeal_result_decline", false, 2000),
            string("ai.appeal_result_close", false, 2000),
            string("ai.appeal_result_accept", false, 2000),
            string("ai.appeal_accept_log_reason", false, 2000),
            string("ai.appeal_accept_log_line", false, 4000),
            string("ai.system_prompt", false, 200000),
            string("ai.user_prompt", false, 200000),
            string("ai.trigger_prompt", false, 200000),
            string("ai.private_prompt", false, 200000),
            bool("ai.chat_enabled"),
            stringList("ai.chat_triggers"),
            string("ai.chat_permission", false, 256),
            integer("ai.chat_cooldown_sec", 0, 3600),
            integer("ai.chat_max_per_minute", 0, 600),
            integer("ai.chat_context_lines", 0, 200),
            integer("ai.chat_max_message_length", 1, 4000),
            bool("ai.chat_allow_console"),
            bool("ai.private_allow_console"),
            string("ai.console_permission", false, 256),
            string("ai.chat_prompt", false, 200000),

            // Startup chat alerts (LoadedAlertListener)
            bool("loaded_alert.enabled"),
            bool("luckperms_warning.enabled"),

            bool("uninstall.enabled"),
            stringEnum("uninstall.mode", "whitelist", "blacklist"),
            stringList("uninstall.players"),

            bool("energy.generator.enabled"),
            integer("energy.generator.energy_per_fuel", 0, Integer.MAX_VALUE, "Энергия за тик горения"),
            integer("energy.generator.fuel_burn_ticks", 1, 72000, "Длительность горения топлива"),
            integer("energy.generator.buffer_capacity", 1, Integer.MAX_VALUE, "Ёмкость буфера генератора (энергия без батарей в сети)"),
            bool("energy.generator.log"),

            bool("energy.electric_furnace.enabled"),
            integer("energy.electric_furnace.energy_per_smelt", 0, Integer.MAX_VALUE),
            integer("energy.electric_furnace.cooldown_ms", 0, 3600000),

            // Blink intervals are REAL ticks (a 5-tick visual pass reads them).
            bool("energy.cable.blink.enabled"),
            integer("energy.cable.blink.off_ticks", 1, 200),
            integer("energy.cable.blink.on_ticks", 1, 200),

            // Per-block battery capacity — also defines the cluster capacity
            // (blocks × this value) and the CableNode charge limit.
            integer("energy.battery.max_energy", 1, Integer.MAX_VALUE, "Ёмкость одного блока батареи"),

            bool("energy.balancer.enabled"),
            integer("energy.balancer.max_transfer", 0, Integer.MAX_VALUE),
            bool("energy.balancer.log"),

            integer("codepanel.max_length", 1, 256, "Макс. длина пароля кодовой панели"),
            integer("codepanel.enter_cooldown", 0, 3600),
            notBlank("codepanel.sounds.digit", 64),
            notBlank("codepanel.sounds.backspace", 64),
            notBlank("codepanel.sounds.enter", 64),
            notBlank("codepanel.sounds.success", 64),
            notBlank("codepanel.sounds.fail", 64),

            bool("energy_crafting.enabled"),
            integer("energy_crafting.energy_per_craft", 0, Integer.MAX_VALUE),
            dbl("energy_crafting.workbench_search_radius", 0, 100),

            bool("reactor.enabled"),
            bool("reactor.log_save"),
            integer("reactor.core_temp_max", 1, 2000000000),
            integer("reactor.core_work_temp", 1, 2000000000),
            dbl("reactor.press_follow_rate", 0.0, 1.0),
            dbl("reactor.spin_follow_rate", 0.0, 1.0),
            integer("reactor.energy_rate", 0, 1000000),
            integer("reactor.startup_energy", 0, 2000000000, "Буфер энергии на стартап (заряжается через Junction корпуса)"),
            dbl("reactor.laser_ramp_rate", 0.0, 100.0),
            integer("reactor.power_laser_heat_rate", 0, 2000000000),
            integer("reactor.stab_cool_rate", 0, 2000000000),
            dbl("reactor.shield_build_rate", 0.0, 100.0),
            dbl("reactor.shield_stress_heat_per", 1.0, 2000000000.0),
            dbl("reactor.shield_stress_press_per", 0.01, 1000.0),
            dbl("reactor.shield_stress_spin_per", 1.0, 10000000.0),
            dbl("reactor.shield_decay_base", 0.001, 100.0),
            integer("reactor.shield_recovery_every_sec", 1, 3600),
            dbl("reactor.shield_recovery_rate", 0.0, 100.0),
            integer("reactor.shield_failure_countdown", 1, 3600),
            integer("reactor.shield_explosion_radius", 0, 500),
            dbl("reactor.shield_particle_rod_speed", 0.0, 10.0),
            integer("reactor.shield_integrity_shutdown_percent", 1, 100),
            dbl("reactor.selfdestruct_chance", 0.0, 100.0),
            integer("reactor.selfdestruct_no_signal_sec", 0, 3600),
            integer("reactor.selfdestruct_timed_sec", 1, 3600),
            dbl("reactor.selfdestruct_overpower_rate", 0.1, 100.0),
            dbl("reactor.absorber_cool_rate", 0.0, 2000000000.0),
            dbl("reactor.absorber_rad_per_sec", 0.0, 100000.0),
            integer("reactor.shield_particle_rod_count", 0, 1000),
            integer("reactor.shield_particle_dust_count", 0, 1000),
            dbl("reactor.vent_pressure_min", 0.0, 999.0, "Давление щита (МПа), с которого начинается пар с крыши"),
            dbl("reactor.vent_pressure_max", 1.0, 1000.0, "Давление щита (МПа), при котором пар с крыши достигает полной силы"),
            integer("reactor.vent_particles_per_sec", 0, 500, "Максимум частиц пара с крыши в секунду"),
            dbl("reactor.vent_white_weight", 0.0, 100.0, "Относительный вес белого дыма"),
            dbl("reactor.vent_cloud_weight", 0.0, 100.0, "Относительный вес облачных клубов"),
            dbl("reactor.vent_signal_weight", 0.0, 100.0, "Относительный вес высокого дыма от костра"),
            dbl("reactor.vent_large_weight", 0.0, 100.0, "Относительный вес крупного дыма"),
            dbl("reactor.vent_signal_start", 0.0, 1.0, "Нормированное давление, с которого появляется высокий дым"),
            dbl("reactor.vent_signal_full", 0.0, 1.0, "Нормированное давление полной силы высокого дыма"),
            dbl("reactor.vent_large_start", 0.0, 1.0, "Нормированное давление, с которого появляется крупный дым"),
            dbl("reactor.vent_large_full", 0.0, 1.0, "Нормированное давление полной силы крупного дыма"),
            dbl("reactor.vent_rise_multiplier", 0.0, 10.0, "Множитель скорости подъёма пара"),
            dbl("reactor.vent_spread_multiplier", 0.0, 10.0, "Множитель разброса частиц пара"),
            integer("reactor.vent_max_particles_per_tick", 1, 200, "Жёсткий лимит частиц пара за тик"),
            dbl("reactor.fuel_spin_min", 0.0, 1000000.0),
            dbl("reactor.fuel_work_spin", 1.0, 10000000.0),
            dbl("reactor.fuel_over_spin", 1.0, 10000000.0),
            dbl("reactor.fuel_base_rate", 0.0, 100.0),
            dbl("reactor.fuel_min_rate", 0.0, 100.0),
            dbl("reactor.fuel_over_per_10k", 0.0, 100.0),
            dbl("reactor.fuel_no_fuel_spin_decay", 0.0, 100000.0),
            integer("reactor.fusion_temp_min", 0, 2000000000),
            integer("reactor.fusion_temp_work", 1, 2000000000),
            integer("reactor.fusion_temp_peak", 1, 2000000000),
            integer("reactor.fusion_temp_end", 1, 2000000000),
            integer("reactor.fusion_particles_per_sec", 0, 10000),
            dbl("reactor.fusion_absorb_rate", 0.0, 10000.0),
            integer("reactor.fusion_debris_per", 1, 1000000000),
            integer("reactor.case_heat_rate", 0, 100000),
            integer("reactor.case_temp_max", 1, 100000),
            dbl("reactor.case_press_max", 0.0, 1000.0),
            dbl("reactor.case_press_follow_rate", 0.0, 1.0),
            integer("reactor.case_int_decay_temp", 0, 100000),
            dbl("reactor.case_int_decay_press", 0.0, 1000.0),
            dbl("reactor.case_int_decay_rate", 0.0, 100.0),
            integer("reactor.meltdown_explosion_radius", 0, 500, "Reactor detonation explosion radius"),
            dbl("reactor.temp_limit_offset", -1000000.0, 1000000.0),
            dbl("reactor.temp_limit_biome_multiplier", 0.0, 1000000.0),
            dbl("reactor.temp_limit_biome_fallback", -1000000.0, 1000000.0),
            dbl("reactor.natural_cool_rate", 0.0, 1000000.0),
            dbl("reactor.natural_cool_multiplier_offset", -10.0, 10.0),
            dbl("reactor.natural_cool_biome_fallback", 0.0, 1.0),
            dbl("reactor.natural_cool_multiplier_min", 0.0, 1.0),
            dbl("reactor.natural_cool_multiplier_max", 0.0, 10.0),

            // Compact energy reactor (3×3×3 safe energy generator)
            bool("compact_energy_reactor.enabled"),
            integer("compact_energy_reactor.energy_per_second", 0, 1000000, "Compact reactor output (energy per second)"),
            integer("compact_energy_reactor.fuel_interval_seconds", 1, 3600, "Seconds one fuel item lasts"),
            notBlank("compact_energy_reactor.fuel_item", 64),
            bool("compact_energy_reactor.log"),
            integer("compact_energy_reactor.buffer_capacity", 1, Integer.MAX_VALUE,
                    "Ёмкость выходного буфера CER (энергия без батарей в сети)"),
            // Thermal model: heating, working point, meltdown
            integer("compact_energy_reactor.heat_rate", 0, 10000, "Heating rate in degrees per second"),
            integer("compact_energy_reactor.work_temp", 1, 1000000, "Working temperature (coolant drain starts here)"),
            integer("compact_energy_reactor.max_temp", 1, 1000000, "Maximum temperature (meltdown)"),
            dbl("compact_energy_reactor.passive_cool_rate", 0.0, 10000.0, "Passive cooling in degrees per second"),
            dbl("compact_energy_reactor.passive_cool_multiplier_offset", -10.0, 10.0),
            dbl("compact_energy_reactor.passive_cool_biome_fallback", 0.0, 1.0),
            dbl("compact_energy_reactor.passive_cool_multiplier_min", 0.0, 1.0),
            dbl("compact_energy_reactor.passive_cool_multiplier_max", 0.0, 10.0),
            dbl("compact_energy_reactor.temp_limit_biome_multiplier", 0.0, 1000000.0),
            dbl("compact_energy_reactor.temp_limit_offset", -1000000.0, 1000000.0),
            dbl("compact_energy_reactor.temp_limit_biome_fallback", -1000000.0, 1000000.0),
            // Coolant (ice in the barrel)
            integer("compact_energy_reactor.cooling_max", 1, 10000, "Full cooling buffer in percent"),
            integer("compact_energy_reactor.cooling_blocks_per_second", 0, 64, "Ice blocks converted per second"),
            integer("compact_energy_reactor.cooling_ice", 0, 1000, "Cooling percent per plain ice block"),
            integer("compact_energy_reactor.cooling_packed_ice", 0, 1000, "Cooling percent per packed ice block"),
            integer("compact_energy_reactor.cooling_blue_ice", 0, 1000, "Cooling percent per blue ice block"),
            integer("compact_energy_reactor.cooling_drain_seconds", 1, 3600, "Seconds one cooling percent lasts"),
            // Meltdown and alerts
            integer("compact_energy_reactor.audit_cells_per_second", 1, 4096, "Template cells re-read per second (lazy audit)"),
            integer("compact_energy_reactor.meltdown_seconds", 1, 3600, "Detonation countdown in seconds"),
            integer("compact_energy_reactor.meltdown_core_check_ticks", 1, 72000, "Lava core re-read interval during a meltdown, in ticks"),
            integer("compact_energy_reactor.explosion_power", 1, 500, "Charged creeper explosion radius"),
            integer("compact_energy_reactor.alert_radius", 1, 512, "CER alert broadcast radius in blocks"),

            bool("features.antimatter.enabled"),
            integer("features.antimatter.explosion_radius", 0, 100),
            bool("features.antimatter.break_blocks"),
            bool("features.antimatter.set_fire"),
            bool("features.attributes.enabled"),
            bool("features.beacon.enabled"),
            integer("features.beacon.interval_ticks", 1, 72000),
            bool("features.blockdmg.enabled"),
            integer("features.blockdmg.dripstone_damage", 0, Integer.MAX_VALUE),
            integer("features.blockdmg.endrod_damage", 0, Integer.MAX_VALUE),
            integer("features.blockdmg.interval_ticks", 1, 72000),
            bool("features.boostedcobweb.enabled"),

            bool("features.block_collapse.enabled"),
            dbl("features.block_collapse.rate", 0, 10000),
            integer("features.block_collapse.interval_ticks", 1, 72000),
            integer("features.block_collapse.save_interval_seconds", 1, 86400),
            bool("features.block_collapse.lore_enabled"),
            integer("features.block_collapse.lore_interval_ticks", 1, 72000),
            bool("features.block_collapse.log_block_actions"),
            dbl("features.block_collapse.default_heaviness", 0, 1000),
            bool("features.block_collapse.scan.enabled"),
            integer("features.block_collapse.scan.delay_seconds", 0, 3600),
            integer("features.block_collapse.scan.interval_seconds", 1, 3600),
            integer("features.block_collapse.scan.area", 1, 64),
            dbl("features.block_collapse.scan.max_mspt", 1, 1000),
            bool("features.deathbell.enabled"),
            bool("features.deathbell.lightning"),
            bool("features.dragonegg.enabled"),
            notBlank("features.dragonegg.world", 256),
            integer("features.dragonegg.x", -30000000, 30000000),
            integer("features.dragonegg.y", -64, 320),
            integer("features.dragonegg.z", -30000000, 30000000),
            integer("features.dragonegg.interval_ticks", 1, Integer.MAX_VALUE),
            dbl("features.dragonegg.spawn_chance", 0, 1, "Шанс спавна (0.0 — 1.0)"),
            bool("features.enderchest.enabled"),
            dbl("features.enderchest.explosion_chance", 0, 1, "Шанс взрыва (0.0 — 1.0)"),
            dbl("features.enderchest.explosion_power", 0, 100),
            integer("features.enderchest.damage", 0, Integer.MAX_VALUE),
            bool("features.entitylocator.enabled"),
            integer("features.entitylocator.scan_radius", 1, 1000),
            integer("features.entitylocator.interval_ticks", 1, 72000),
            integer("features.mobfinder.danger_threshold", 0, 1000, "Порог враждебных мобов для предупреждения Mob Finder"),
            bool("features.exp_bottle_upgrade.enabled"),
            integer("features.exp_bottle_upgrade.max_multiplier", 1, 1000000, "Макс. множитель пузырька опыта"),
            integer("features.exp_bottle_upgrade.anvil_cost_amount", 0, 100, "Стоимость крафта в наковальне (уровни)"),
            notBlank("features.exp_bottle_upgrade.item_name", 200),
            stringList("features.exp_bottle_upgrade.item_lore"),
            bool("features.glassbreak.enabled"),
            integer("features.glassbreak.damage", 0, Integer.MAX_VALUE),
            bool("features.magnet.enabled"),
            integer("features.magnet.radius.min", 1, 1000),
            integer("features.magnet.radius.max", 1, 1000),
            integer("features.magnet.interval_ticks", 1, 100),
            dbl("features.magnet.force.base", 0, 100),
            dbl("features.magnet.force.distance_multiplier", 0, 100),
            dbl("features.magnet.force.max", 0, 100),
            dbl("features.magnet.force.max_speed", 0, 100),
            dbl("features.magnet.item_y_boost", 0, 100),
            dbl("features.magnet.force_curve.power_exponent", 0, 10),
            dbl("features.magnet.force_curve.power_normalize", 1, 10000),
            notBlank("features.magnet.distance_curve.type", 32),
            dbl("features.magnet.distance_curve.min_factor", 0, 1),
            integer("features.magnet.particles.center_max", 0, 10000),
            integer("features.magnet.particles.blocks_max", 0, 10000),
            integer("features.magnet.particles.crit_max", 0, 10000),
            integer("features.magnet.particles.portal_max", 0, 10000),

            bool("features.modeprotect.enabled"),
            stringList("features.modeprotect.worlds"),
            notBlank("features.modeprotect.bypass_permission", 128),

            bool("features.shieldslowness.enabled"),
            integer("features.shieldslowness.slowness_amplifier", 0, 255),
            integer("features.shieldslowness.slowness_duration", 0, 72000),
            bool("features.terracotaspeed.enabled"),
            integer("features.terracotaspeed.speed_amplifier", 0, 255),
            integer("features.terracotaspeed.interval_ticks", 1, 72000),

            bool("features.unbreakable_breaker.enabled"),

            bool("sudo.enabled"),
            integer("sudo.session_minutes", 1, 1440, "Длительность sudo-сессии (мин)"),
            integer("sudo.attempt_cooldown_seconds", 1, 3600, "Кулдаун между попытками пароля (сек)"),
            stringList("sudo.dangerous_commands"),

            bool("features.integrity.enabled"),
            bool("features.integrity.on_break.play_sound"),
            dbl("features.integrity.on_break.sound_volume", 0, 2),
            dbl("features.integrity.on_break.sound_pitch", 0.5, 2),
            bool("features.integrity.unbreaking.enabled"),
            bool("features.integrity.piercing.enabled"),
            dbl("features.integrity.piercing.extra_integrity_cost", 0, 100),

            bool("features.creative_item_validator.enabled"),
            notBlank("features.creative_item_validator.bypass_permission", 128),
            integer("features.creative_item_validator.max_item_bytes", 1, Integer.MAX_VALUE),
            integer("features.creative_item_validator.max_pdc_keys", 0, 10000),
            integer("features.creative_item_validator.max_lore_lines", 0, 10000),
            integer("features.creative_item_validator.max_lore_chars", 0, 100000),
            integer("features.creative_item_validator.max_name_chars", 0, 10000),
            integer("features.creative_item_validator.max_enchantments", 0, 10000),

            bool("features.shulker_protection.enabled"),
            bool("features.leash.enabled"),
            integer("features.leash.max_distance", 1, 1000, "Макс. дистанция поводка"),
            integer("features.leash.pull_back_interval", 1, 200, "Интервал подтягивания (тики)"),
            bool("features.leash.prevent_break"),
            bool("features.leash.hard_stop"),
            bool("features.container_trigger.enabled"),
            integer("features.container_trigger.interval_ticks", 1, 200, "Интервал проверки контейнера (тики)"),

            bool("brand_spoof.enabled"),
            notBlank("brand_spoof.custom_brand", 64),

            stringList("vanish.vanished_players"),

            bool("radiation.enabled"),
            integer("radiation.natural_decay", 0, Integer.MAX_VALUE),
            string("radiation.natural_decay_formula", true, 512),
            bool("radiation.effects_enabled"),
            integer("radiation.ancient_debris_radiation", 0, Integer.MAX_VALUE),
            integer("radiation.basalt_deltas_radiation", 0, Integer.MAX_VALUE),
            integer("radiation.end_radiation", 0, Integer.MAX_VALUE),
            integer("radiation.kill_reduction", 0, Integer.MAX_VALUE),
            bool("radiation.death_reset"),
            integer("radiation.mace_use_radiation", 0, Integer.MAX_VALUE),
            integer("radiation.trident_use_radiation", 0, Integer.MAX_VALUE),
            integer("radiation.elytra_use_radiation", 0, Integer.MAX_VALUE),
            integer("radiation.reactor_core_radiation", 0, Integer.MAX_VALUE),
            integer("radiation.reactor_pressure_radiation", 0, Integer.MAX_VALUE),
            integer("radiation.reactor_meltdown_close", 0, Integer.MAX_VALUE),
            integer("radiation.reactor_meltdown_far", 0, Integer.MAX_VALUE),
            intList("radiation.level_thresholds"),
            stringList("radiation.level_effects_1"),
            stringList("radiation.level_effects_2"),
            stringList("radiation.level_effects_3"),
            stringList("radiation.level_effects_4"),
            stringList("radiation.level_effects_5"),
            stringList("radiation.level_effects_6"),
            stringList("radiation.level_effects_7"),
            stringList("radiation.level_effects_8"),
            integer("radiation.effect_duration_ticks", 1, 1200),
            dbl("radiation.food_reduction_multiplier", 0.0, 1000.0),
            dbl("radiation.soft_limit", 1.0, 1_000_000_000.0),
            dbl("radiation.hard_limit", 1.0, 1_000_000_000.0),
            integer("radiation.tick_interval_ticks", 1, 1200),
            integer("radiation.effects_interval_ticks", 1, 1200),
            integer("radiation.dosimeter_interval_ticks", 1, 1200),
            stringEnum("radiation.dosimeter_mode", "ticks", "seconds", "minutes", "hours", "days"),
            integer("radiation.dosimeter_dose_decimals", 0, 6),
            integer("radiation.dosimeter_rate_decimals", 0, 6),
            integer("radiation.sneak_check_interval_ticks", 1, 1200),
            integer("radiation.water_check_interval_ticks", 1, 1200),
            integer("radiation.sneak_window_ticks", 1, 72000),
            dbl("radiation.sneak_decay_multiplier", 1.0, 100.0),
            dbl("radiation.water_decay_multiplier", 1.0, 100.0),
            dbl("radiation.water_full_decay_multiplier", 1.0, 100.0),

            bool("hazmat.enabled"),
            integer("hazmat.scan_interval_ticks", 1, 1200),
            dbl("hazmat.protection_per_piece", 0, 1),

            bool("auth.enabled"),
            bool("auth.hide_unauthenticated_command_logs"),
            integer("auth.session_duration_minutes", 0, Integer.MAX_VALUE),
            bool("auth.check_ip.enabled"),
            integer("auth.login_timeout_seconds", 1, 3600),
            integer("auth.max_wrong_attempts", 1, 100),
            integer("auth.request_cooldown_seconds", 0, 3600),
            bool("auth.forcelogin_request.enabled"),
            integer("auth.forcelogin_request.cooldown_seconds", 0, 3600,
                    "Задержка между запросами принудительного входа"),
            integer("auth.lockout.backoff_multiplier", 1, 10, "Множитель роста лока после ошибки"),
            integer("auth.lockout.max_seconds", 1, 86400, "Макс. длительность лока"),
            integer("auth.max_accounts_per_ip", 0, 1000),
            integer("auth.password.min_length", 1, 1024, "Мин. длина пароля ([auth.password])"),
            integer("auth.password.max_length", 1, 1024, "Макс. длина пароля ([auth.password])"),
            bool("auth.password.require_digit"),
            bool("auth.password.require_case"),
            bool("auth.password.require_special"),
            bool("auth.password.block_common"),
            stringList("auth.password.common_passwords"),
            bool("auth.check_duplicate_name.enabled"),
            bool("auth.twofa.github.enabled"),
            string("auth.twofa.github.client_id", false, 128),
            string("auth.twofa.github.client_secret", false, 256),
            integer("auth.twofa.github.port", 1, 65535, "Порт HTTP-сервера GitHub 2FA"),
            string("auth.twofa.github.public_url", false, 256),

            bool("void_protection.enabled"),
            stringList("void_protection.worlds"),
            notBlank("void_protection.target.world", 256),

            // ── UI-Protection: block protection ──
            bool("protection.enabled"),
            notBlank("protection.block.material", 64),
            integer("protection.radius.default", 1, 512),
            integer("protection.radius.min", 1, 512),
            integer("protection.radius.max", 1, 512),
            dbl("protection.integrity.starting_value", 0, 100),
            dbl("protection.integrity.loss_per_break_attempt", 0, 100),
            dbl("protection.integrity.loss_per_explosion_block", 0, 100),
            dbl("protection.points.fuel_multiplier", 0, 10000),
            integer("protection.points.radius_upgrade_base_cost", 1, Integer.MAX_VALUE),
            integer("protection.points.repair_base_cost", 1, Integer.MAX_VALUE),
            dbl("protection.points.growth_multiplier", 1, 1000),
            bool("protection.crafting.workbench_allowed"),
            bool("protection.crafting.crafter_allowed"),
            bool("protection.admin.give_allowed"),
            stringList("protection.interact.blocked_materials"),
            bool("protection.pistons.enabled"),

            // ── UI-Player: elytra wear ──
            bool("elytra_wear.enabled"),
            dbl("elytra_wear.chance_percent", 0, 100),
            integer("elytra_wear.min_durability", 0, 4096),
            integer("elytra_wear.interval_ticks", 1, 1200),
            bool("elytra_wear.ignore_creative"),

            bool("death_logger.enabled"),
            stringEnum("death_logger.target", "console", "admins", "both"),
            notBlank("death_logger.receive_permission", 128),
            bool("death_logger.log_to_file"),

            bool("xray_logger.enabled"),
            stringEnum("xray_logger.target", "console", "admins", "both"),
            notBlank("xray_logger.receive_permission", 128),
            bool("xray_logger.log_to_file"),
            integer("xray_logger.duration_seconds", 1, 3600),
            stringList("xray_logger.allowed_gamemodes"),

            bool("punish_logger.enabled"),
            stringEnum("punish_logger.target", "console", "admins", "both"),
            notBlank("punish_logger.receive_permission", 128),

            integer("power.vanilla_confirm_seconds", 1, 3600,
                    "Сколько секунд консоль может подтвердить ванильные /stop или /restart повторным вводом"),
            integer("power.vanilla_execute_delay_ticks", 1, 1200,
                    "Задержка перед выполнением подтверждённых ванильных /stop или /restart (тики)"),
            integer("power.request_timeout", 1, 3600),
            integer("power.countdown_duration", 0, 3600),
            bool("power.actionbar.enabled"),
            bool("power.bossbar.enabled"),
            notBlank("power.bossbar.color", 32),
            notBlank("power.bossbar.style", 32),
            bool("power.countdown_sound.enabled"),
            dbl("power.countdown_sound.volume", 0, 2),
            dbl("power.countdown_sound.pitch_base", 0, 2),
            dbl("power.countdown_sound.pitch_max", 0, 2),
            bool("power.countdown_sound.beep_speedup.enabled"),
            integer("power.countdown_sound.beep_speedup.min_per_second", 0, 100),
            integer("power.countdown_sound.beep_speedup.max_per_second", 0, 100),

            bool("scheduled_restart.enabled"),
            notBlank("scheduled_restart.mode", 16),
            stringList("scheduled_restart.times"),
            string("scheduled_restart.timezone", false, 64),
            notBlank("scheduled_restart.timer", 16),
            notBlank("scheduled_restart.action", 16),
            stringList("scheduled_restart.warning_times"),
            notBlank("scheduled_restart.second_report_from", 16),
            notBlank("scheduled_restart.delay", 16),
            bool("scheduled_restart.skip_if_empty"),
            bool("scheduled_restart.player_limit_enabled"),
            notBlank("scheduled_restart.player_limit_comparison", 16),
            integer("scheduled_restart.player_limit_value", 0, 100000),

            integer("suicide.countdown_duration", 1, 3600),
            integer("suicide.cooldown_seconds", 0, 36000),
            integer("suicide.confirm_timeout", 1, 3600),
            notBlank("suicide.sounds.warning", 64),
            notBlank("suicide.sounds.tick", 64),
            notBlank("suicide.sounds.finish", 64),
            notBlank("suicide.bossbar.color", 32),
            notBlank("suicide.bossbar.style", 32),

            bool("packet_guard.enabled"),
            notBlank("packet_guard.bypass_permission", 128),
            bool("packet_guard.log"),
            bool("packet_guard.log_inject"),

            stringList("check.command_whitelist"),
            notBlank("check.console_timeout", 16),

            bool("redstone_guard.enabled"),
            dbl("redstone_guard.mspt_threshold", 0, 10000),
            integer("redstone_guard.chunk_iterations_limit", 1, Integer.MAX_VALUE),
            integer("redstone_guard.sustain_seconds", 0, 600),
            integer("redstone_guard.auto_unblock_after_seconds", 0, 86400),
            dbl("redstone_guard.auto_unblock_max_mspt", 0, 10000),

            bool("emergency_entity_kill.enabled"),
            integer("emergency_entity_kill.chunk_entity_limit", 1, 1000000),
            dbl("emergency_entity_kill.mspt_threshold", 0, 10000),
            integer("emergency_entity_kill.delay_ticks", 1, 1200),
            integer("emergency_entity_kill.start_delay_seconds", 0, 3600),
            integer("emergency_entity_kill.sustain_seconds", 0, 600),
            stringList("emergency_entity_kill.kill_worlds"),
            bool("emergency_entity_kill.log"),
            bool("emergency_entity_kill.broadcast_to_all"),
            integer("emergency_entity_kill.notification_cooldown_ms", 0, 3600000),

            bool("server_overload_warning.enabled"),
            dbl("server_overload_warning.high_mspt", 0, 10000),
            dbl("server_overload_warning.critical_mspt", 0, 10000),
            integer("server_overload_warning.notify_cooldown_seconds", 0, 36000),
            dbl("server_overload_warning.recovery_hysteresis_mspt", 0, 1000),
            integer("server_overload_warning.recovery_seconds", 0, 600),
            stringEnum("server_overload_warning.metric", "average", "raw"),
            bool("server_overload_warning.console_log"),

            bool("chat_ping.enabled"),
            notBlank("chat_ping.ping_style", 256),
            notBlank("chat_ping.sound_name", 64),
            dbl("chat_ping.sound_volume", 0, 2),
            dbl("chat_ping.sound_pitch", 0, 3),

            bool("chat_filter.enabled"),
            stringList("chat_filter.words"),
            stringList("chat_filter.regex_patterns"),

            bool("bot_protection.enabled"),
            integer("bot_protection.queue.max_joins_per_window", 1, 100),
            integer("bot_protection.queue.window_seconds", 1, 600),
            bool("bot_protection.queue.notify_ops"),
            integer("bot_protection.queue.priority_max_joins_per_window", 1, 100),
            integer("bot_protection.rejoin_cooldown_seconds", 0, 3600),
            integer("bot_protection.priority_session_duration", 0, 3600),

            notBlank("spawn.mode", 16),

            integer("home.max_homes", 1, 1000),
            integer("home.name_min_length", 1, 100),
            integer("home.name_max_length", 1, 100),
            notBlank("home.mode", 16),

            bool("warp.enabled"),
            notBlank("warp.mode", 16),
            integer("warp.name_min_length", 1, 100),
            integer("warp.name_max_length", 1, 100),
            integer("warp.confirm_timeout_seconds", 1, 3600),
            integer("warp.safety_cache_seconds", 0, 3600),
            stringList("warp.dangerous_blocks"),

            integer("clan.name_min_length", 1, 100),
            integer("clan.name_max_length", 1, 100),
            integer("clan.confirm_timeout", 1, 3600),
            integer("clan.request_cooldown_seconds", 0, 3600),
            integer("clan.request_expire_seconds", 1, 604800),
            notBlank("clan.home.mode", 16),
            integer("clan.home.tp_cooldown_seconds", 0, 86400),

            notBlank("report.expire_time", 16),

            bool("chat.enabled"),
            notBlank("chat.mode", 16),
            bool("chat.player_minimessage"),
            bool("chat.message_placeholders"),
            bool("chat.console_colors"),
            string("chat.bypass_permission", false, 64),
            notBlank("chat.format", 512),
            bool("chat.hide_private_messages"),
            bool("chat.limits.enabled"),
            integer("chat.limits.max_lines", 1, 10),
            integer("chat.limits.max_chars", 16, 4096),
            integer("chat.limits.max_caps_percent", 0, 100),
            integer("chat.limits.caps_ignore_max_chars", 0, 64),
            integer("chat.limits.max_entropy_percent", 0, 100),
            integer("chat.limits.cooldown_ms", 0, 60000),
            integer("chat.limits.duplicate_window_ms", 0, 600000),
            integer("chat.limits.duplicate_percent", 0, 100),
            bool("chat.limits.block_cyrillic"),
            bool("chat.limits.block_unicode"),
            string("chat.limits.bypass_permission", false, 64),
            integer("chat.channels.local.radius", 1, 10000),
            notBlank("chat.channels.local.format", 512),
            notBlank("chat.channels.global.format", 512),
            notBlank("chat.channels.world.format", 512),
            notBlank("chat.channels.private.format", 512),
            notBlank("chat.channels.admin.format", 512),

            notBlank("changedimmension.default_world", 256),
            integer("changedimmension.cooldown_seconds", 0, 36000),
            string("changedimmension.dialog.title", false, 128),
            string("changedimmension.dialog.body", false, 256),
            string("changedimmension.dialog.world_label", false, 128),
            string("changedimmension.dialog.tp_button", false, 128),
            string("changedimmension.dialog.return_button", false, 128),
            string("changedimmension.dialog.cancel_button", false, 128),

            integer("expsplit.confirm_timeout_seconds", 1, 3600),

            bool("motd.enabled"),
            notBlank("motd.line1", 512),
            notBlank("motd.line2", 512),
            bool("motd.icon_enabled"),
            bool("motd.player_list.enabled"),
            stringList("motd.player_list.lines"),
            notBlank("motd.online_counter.current_online.mode", 32),
            integer("motd.online_counter.current_online.value", 0, Integer.MAX_VALUE),
            integer("motd.online_counter.current_online.scale", 0, Integer.MAX_VALUE),
            integer("motd.online_counter.current_online.percent", 0, 100),
            integer("motd.online_counter.current_online.add", 0, Integer.MAX_VALUE),
            integer("motd.online_counter.current_online.min", 0, Integer.MAX_VALUE),
            integer("motd.online_counter.current_online.max", 0, Integer.MAX_VALUE),
            integer("motd.online_counter.current_online.update_interval_ticks", 1, 72000),
            notBlank("motd.online_counter.max_online.mode", 32),
            integer("motd.online_counter.max_online.value", 0, Integer.MAX_VALUE),
            integer("motd.online_counter.max_online.scale", 0, Integer.MAX_VALUE),
            integer("motd.online_counter.max_online.percent", 0, 100),
            integer("motd.online_counter.max_online.add", 0, Integer.MAX_VALUE),
            integer("motd.online_counter.max_online.min", 0, Integer.MAX_VALUE),
            integer("motd.online_counter.max_online.max", 0, Integer.MAX_VALUE),
            integer("motd.online_counter.max_online.update_interval_ticks", 1, 72000),

            bool("tab.enabled"),
            integer("tab.update_interval_ticks", 1, 72000),
            bool("tab.hide_spectators"),
            integer("tab.spectator_view_radius", 0, 100000),
            stringList("tab.header"),
            stringList("tab.footer"),
            bool("tab.player_list.objective_enabled"),
            integer("tab.player_list.update_interval_ticks", 0, 72000),
            string("tab.player_list.format", false, 512),
            string("tab.player_list.objective_prefix", false, 512),
            string("tab.player_list.objective_suffix", false, 512),
            notBlank("tab.sort.mode", 32),

            bool("scoreboard.enabled"),
            integer("scoreboard.update_interval_ticks", 1, 72000),

            // Custom scoreboard nickname (/ui scoreboardnick, %player_scoreboard_nick%)
            bool("scoreboard.nick.enabled"),
            integer("scoreboard.nick.min_length", 1, 1024, "Минимальная длина видимого текста ника (теги MiniMessage не считаются)"),
            integer("scoreboard.nick.max_length", 1, 1024, "Максимальная длина видимого текста ника (теги MiniMessage не считаются)"),
            bool("scoreboard.nick.filter.enabled"),
            notBlank("scoreboard.nick.filter.mode", 32),
            stringList("scoreboard.nick.filter.wildcard"),
            stringList("scoreboard.nick.filter.regex"),

            bool("bossbar.enabled"),
            notBlank("bossbar.format", 512),
            notBlank("bossbar.color", 32),
            notBlank("bossbar.style", 32),
            notBlank("bossbar.progress_mode", 32),
            dbl("bossbar.static_value", 0, 1),
            dbl("bossbar.progress_speed", 0, 1),
            bool("bossbar.progress_increasing"),
            integer("bossbar.update_interval_ticks", 1, 72000),

            bool("endersee.enabled"),
            bool("invsee.enabled"),

            bool("maintenance.enabled"),

            bool("console_lockdown.kill_switch"),

            bool("server_lockdown.kill_switch"),
            string("server_lockdown.grace_time", true, 16),
            // Note: server_lockdown.kick_message is a MESSAGE (lives under
            // messages_ru/messages.server_lockdown, routed by message group),
            // so it is intentionally NOT a ConfigRules settings key here.

            bool("command_policy.enabled"),
            stringList("command_policy.disabled_commands"),

            // GSit /spin guard (protection against the version-mismatch
            // invisibility bug); 1 = permission gate, 2 = command disabled
            bool("gsit_spin_guard.enabled"),
            integer("gsit_spin_guard.mode", 1, 2, "Режим защиты /spin: 1 — нужно ui.gsit.spin (002), 2 — команда отключена (011)"),

            // Boat seat guard (reject seating when a non-soft block is above the boat)
            bool("boat_guard.enabled"),

            // Stress test / server benchmarks (/ui stresstest)
            bool("stresstest.enabled"),
            integer("stresstest.warmup_seconds", 0, 60, "Baseline sampling time before the load starts (s)"),
            integer("stresstest.interval_ticks", 1, 20, "Ticks between two load-generator work cycles"),
            integer("stresstest.max_duration_seconds", 1, 86400, "Auto-stop after this long (s)"),
            bool("stresstest.alert_on_start"),
            bool("stresstest.log_report"),
            notBlank("stresstest.entity_type", 32),
            stringList("stresstest.allowed_entity_types"),
            integer("stresstest.max_entities", 1, 10000, "Hard cap on entities spawned by the entity load"),
            bool("stresstest.refuse_when_overloaded"),
            dbl("stresstest.abort_mspt", 0, 10000),
            integer("stresstest.abort_after_seconds", 1, 300),
            integer("stresstest.cleanup_blocks_per_tick", 1, 4096),
            integer("stresstest.cleanup_entities_per_tick", 1, 4096),
            integer("stresstest.cleanup_chunks_per_tick", 1, 64),

            integer("access_control.check_interval_ticks", 1, 72000),
            // Countdown warnings before scheduled whitelist removals
            bool("access_control.warnings.enabled"),
            stringList("access_control.warnings.warning_times"),
            string("access_control.warnings.second_report_from", false, 16),

            // Unified pardon (/ui punish pardon): a batch above this many active
            // records needs -confirm (a mass pardon of "all" always does).
            integer("punish.pardon.confirm_threshold", 1, 1000,
                    "Records a single pardon may lift without -confirm"),

            // Block punishment: hide blocked players' blocked-command lines from the log.
            bool("punish.block.hide_command_logs"),
            integer("punish.block.reopen_interval_ticks", 0, 72000,
                    "Block dialog re-open interval in ticks (0 = no periodic re-open)"),

            // Particle crash (/ui punish crash particle): count sent per particle type.
            integer("punish.crash.particle_count", 1, 2_000_000_000,
                    "Particles sent for each registered particle type by /ui punish crash particle"),

            // Kits (/ui kit) — page size, input limits and cooldown cap
            integer("kits.list_page_size", 1, 50, "Kits shown per /ui kit list page"),
            integer("kits.max_name_length", 1, 64, "Max kit name length (MiniMessage tags included)"),
            integer("kits.max_description_length", 0, 512, "Max kit description length (MiniMessage tags included)"),
            integer("kits.max_cooldown_seconds", 0, 31536000, "Max kit cooldown in seconds (0 = cooldowns cannot be set)"),

            // Vanilla /op and /deop confirmation window (seconds).
            integer("op.vanilla_confirm_seconds", 1, 3600,
                    "Сколько секунд у игрока есть, чтобы повторить /op или /deop и подтвердить действие"),

            // Operator lists ([op_lists]) — OP whitelist + OP blacklist,
            // one combined periodic check task
            integer("op_lists.check_interval_ticks", 0, 1728000, "Shared OP-lists check interval (ticks, 0 = off)"),
            bool("op_lists.whitelist.enabled"),
            bool("op_lists.blacklist.enabled"),

            bool("troll.enabled"),
            bool("troll.forceop.enabled"),
            string("troll.forceop.permission", false, 128),
            stringList("troll.forceop.messages"),
            integer("troll.forceop.delay_ticks", 0, 1200, "Ticks to wait before the fake OP messages are sent (0 = no delay)"),
            bool("troll.forceop.grant_real_op"),
            string("troll.forceop.actionbar", false, 512),
            string("troll.forceop.sound", false, 64),
            bool("troll.forceop.log_to_console"),
            bool("troll.crash.enabled"),
            string("troll.crash.permission", false, 128),
            bool("troll.crash.real_shutdown"),
            string("troll.crash.shutdown_mode", false, 16),
            bool("troll.crash.freeze_client"),
            integer("troll.crash.delay_seconds", 0, 3600),
            stringList("troll.crash.kick_message"),
            string("troll.crash.sound", false, 64),
            bool("troll.crash.log_to_console"),

            bool("enchant.enabled"),
            integer("enchant.max_level", 1, 1_000_000),
            string("enchant.permission", false, 128),

            // ── UI-Datapack · bundled pack ──
            // Custom enchantments and achievements are validated in their own
            // sections below (UI-Enchantments / UI-Advancements).
            bool("datapack.enabled"),
            stringEnum("datapack.lang", "en", "ru", "auto"),
            stringEnum("datapack.position", "top", "bottom"),
            bool("datapack.modules.loot_tables"),
            bool("datapack.modules.structures"),
            bool("datapack.modules.worldgen"),
            bool("datapack.modules.dimension_limits"),
            bool("datapack.modules.vanilla_tags"),
            stringList("datapack.worldgen_overrides.noise_settings"),
            stringList("datapack.worldgen_overrides.feature"),
            stringList("datapack.worldgen_overrides.placed_feature"),
            stringList("datapack.worldgen_overrides.structure_set"),
            stringList("datapack.worldgen_overrides.structure"),
            stringList("datapack.worldgen_overrides.template_pool"),
            stringList("datapack.worldgen_overrides.biome"),
            stringList("datapack.worldgen_overrides.density_function"),
            stringList("datapack.worldgen_overrides.dimension_type"),

            // ── UI-Advancements · custom achievements ──
            // Achievements are datapack JSON, so every change needs a restart;
            // the rules below still catch a typo before the server boots.
            bool("advancements.enabled"),
            bool("advancements.start.enabled"),
            bool("advancements.craft_ender_chest.enabled"),
            bool("advancements.unscheduled_disassembly.enabled"),
            bool("advancements.craft_dosimeter.enabled"),
            bool("advancements.craft_locator.enabled"),
            bool("advancements.craft_healthmeter.enabled"),
            bool("advancements.craft_nether_star.enabled"),
            bool("advancements.craft_echo_shard.enabled"),
            bool("advancements.craft_antimatter.enabled"),
            bool("advancements.react_with_antimatter.enabled"),
            bool("advancements.weaks_to_strongs.enabled"),
            bool("advancements.craft_shoker.enabled"),
            bool("advancements.craft_reinforced_deepslate.enabled"),
            bool("advancements.end_village_find.enabled"),
            bool("advancements.high_temperatures.enabled"),
            bool("advancements.the_space.enabled"),
            bool("advancements.ah_where_oxyden.enabled"),
            bool("advancements.earth_core.enabled"),
            bool("advancements.hit_hit_to_pieces.enabled"),
            bool("advancements.we_are_landing.enabled"),
            bool("advancements.kaboom.enabled"),
            bool("advancements.woodcutter_at_full_throttle.enabled"),
            bool("advancements.impossible.enabled"),
            bool("advancements.suicide.enabled"),
            bool("advancements.almost_9_lives.enabled"),
            bool("advancements.let_me_teleport.enabled"),
            bool("advancements.a_netherite_king.enabled"),
            bool("advancements.server_overload.enabled"),
            bool("advancements.halt_the_plugin.enabled"),
            bool("advancements.out_of_memory.enabled"),
            bool("advancements.server_not_responding.enabled"),
            bool("advancements.start_dfc.enabled"),
            bool("advancements.dfc_self_destruct.enabled"),
            bool("advancements.is_it_really_that_simple.enabled"),
            bool("advancements.dfc_unstable.enabled"),
            bool("advancements.critical_overload.enabled"),
            bool("advancements.explode_dfc.enabled"),
            bool("advancements.senior_reactor_ops.enabled"),
            bool("advancements.inside_dfc.enabled"),
            bool("advancements.burn_inside_dfc.enabled"),
            bool("advancements.vaporised_in_plasma.enabled"),
            bool("advancements.operator_incompetence.enabled"),
            bool("advancements.saved_from_extinction.enabled"),
            bool("advancements.power_of_fusion.enabled"),
            bool("advancements.roentgen_36.enabled"),
            bool("advancements.radiation_level_1.enabled"),
            bool("advancements.still_alive_for_now.enabled"),
            bool("advancements.say_goodbye.enabled"),
            bool("advancements.not_so_weak.enabled"),
            bool("advancements.out_of_protocol.enabled"),
            dbl("advancements.kaboom.required_damage", 1, 1_000_000,
                    "Урон одного удара, HP, для ачивки Kaboom"),
            integer("advancements.woodcutter_at_full_throttle.goal", 1, 1_000_000,
                    "Сколько брёвен срубить для ачивки Woodcutter"),
            integer("advancements.woodcutter_at_full_throttle.duration_seconds", 1, 86_400,
                    "Лимит времени челленджа Woodcutter, сек"),
            integer("advancements.let_me_teleport.goal", 1, 1_000_000,
                    "Сколько телепортов жемчугом нужно для ачивки Let me teleport"),
            integer("advancements.let_me_teleport.duration_seconds", 1, 86_400,
                    "Лимит времени челленджа Let me teleport, сек"),
            integer("advancements.almost_9_lives.goal", 1, 1_000_000,
                    "Сколько суицидов нужно для ачивки Almost 9 lives"),
            integer("advancements.almost_9_lives.duration_seconds", 1, 86_400,
                    "Лимит времени челленджа Almost 9 lives, сек"),
            dbl("advancements.server_overload.threshold_mspt", 0, 10000,
                    "MSPT-порог ачивки server_overload (мс, 5-секундное среднее)"),
            integer("advancements.server_overload.sustain_seconds", 0, 600,
                    "Сколько секунд подряд MSPT должен быть выше порога для ачивки server_overload"),
            dbl("advancements.out_of_memory.threshold_percent", 1, 100,
                    "Процент занятой heap-памяти, считающийся исчерпанием RAM"),
            integer("advancements.server_not_responding.freeze_seconds", 1, 3600,
                    "Сколько секунд должен стоять главный поток для ачивки"),

            bool("ojm.enabled"),
            string("ojm.join", false, 512),
            string("ojm.leave", false, 512),


            // Sunburn
            bool("sunburn.enabled"),
            integer("sunburn.check_interval", 1, 72000, "Check interval in ticks"),
            integer("sunburn.fire_ticks", 1, 72000, "Fire duration in ticks"),
            bool("sunburn.extinguish_when_safe"),
            integer("sunburn.helmet_degrade_interval", 1, 72000, "Helmet degrade interval in ticks"),
            integer("sunburn.helmet_durability_loss", 1, 100, "Durability points lost per helmet degrade"),
            dbl("sunburn.head_break_chance_percent", 0, 100),
            dbl("sunburn.head_break_chances.SKELETON_SKULL", 0, 100),
            dbl("sunburn.head_break_chances.WITHER_SKELETON_SKULL", 0, 100),
            dbl("sunburn.head_break_chances.PLAYER_HEAD", 0, 100),
            dbl("sunburn.head_break_chances.ZOMBIE_HEAD", 0, 100),
            dbl("sunburn.head_break_chances.CREEPER_HEAD", 0, 100),
            dbl("sunburn.head_break_chances.PIGLIN_HEAD", 0, 100),
            dbl("sunburn.head_break_chances.DRAGON_HEAD", 0, 100),
            stringList("sunburn.block_blacklist"),
            bool("sunburn.skip_non_solid_blocks"),
            bool("sunburn.skip_solid_blocks"),
            stringList("sunburn.included_worlds"),
            // Space dimension
            bool("space.enabled"),
            bool("space.debug"),
            integer("space.teleport_cooldown_ticks", 0, 6000),
            integer("space.rocket_launch_delay_ticks", 1, 200),
            integer("space.rocket_levitation_amplifier", 0, 100, "Амплификатор левитации ракеты (≈ amp+1 блок/с)"),
            integer("space.rocket_arrival_margin", 0, 256, "Сколько блоков ниже максимума мира ракета телепортирует в космос"),
            dbl("space.gravity", 0, 10),
            dbl("space.oxygen_damage_per_second", 0, 1000),
            integer("radiation.space_radiation", 0, 10000),
            stringList("space.space_entry_worlds"),

            // Meteors (UI-World): worlds list is the modern selector, the single
            // "world" name is its fallback, and space.meteor_space_only is gone
            // (it aimed meteors at the void space dimension — see MeteorModule).
            bool("meteor.enabled"),
            string("meteor.world", false, 64),
            stringList("meteor.worlds"),
            integer("meteor.count_per_spawn", 1, 100),
            integer("meteor.fall_duration_ticks", 1, 20 * 60 * 10, "Ticks the meteor spends falling"),
            stringEnum("meteor.size.mode", "static", "list", "range"),
            integer("meteor.size.static", 1, 12),
            intList("meteor.size.list"),
            string("meteor.size.range", true, 32),
            dbl("meteor.explosion.base", 0, 100),
            dbl("meteor.explosion.per_size", 0, 100),
            dbl("meteor.explosion.max", 0, 100),
            integer("meteor.max_active", 1, 1000),
            integer("meteor.spawn_radius.min", 1, 10000),
            integer("meteor.spawn_radius.max", 1, 10000),
            integer("meteor.height.min", -2048, 2048),
            integer("meteor.height.max", -2048, 2048),
            stringEnum("meteor.cooldown.mode", "static", "list", "range"),
            string("meteor.cooldown.static", true, 32),
            stringList("meteor.cooldown.list"),
            string("meteor.cooldown.range", true, 64),
            bool("meteor.log_scheduler"),

            // ── UI-World · nether portal breaking ──
            bool("nether_portal.enabled"),
            stringEnum("nether_portal.target", "players", "entities"),
            integer("nether_portal.check_interval_ticks", 1, 72000),
            stringEnum("nether_portal.world_mode", "all", "whitelist", "blacklist"),
            stringList("nether_portal.worlds"),
            bool("nether_portal.set_default_delay_gamerule"),
            bool("nether_portal.set_creative_delay_gamerule"),
            integer("nether_portal.gamerule_interval_ticks", 1, 72000),

            // ── UI-Items · recipe registration ──
            // Recipes live in BasicRecipes.java (plugin-side Paper recipe API) and are
            // registered once at startup; changing these switches needs a restart.
            bool("crafting.custom_recipes"),
            bool("crafting.vanilla_overrides"),

            // ── UI-Items · concrete bucket ──
            bool("concrete_bucket.enabled"),
            integer("concrete_bucket.harden_delay_seconds", 1, 3600,
                    "Сколько секунд цемент остаётся жидким до твердения"),
            notBlank("concrete_bucket.harden_block", 64),
            notBlank("concrete_bucket.tint_biome", 64),
            notBlank("concrete_bucket.particle", 64),
            integer("concrete_bucket.particle_count", 1, 100),
            dbl("concrete_bucket.particle_offset", 0, 10),
            integer("concrete_bucket.particle_interval_ticks", 1, 200),
            string("concrete_bucket.blocked_sound", false, 64),
            dbl("concrete_bucket.blocked_sound_pitch", 0.5, 2),

            // ── UI-Items · remote detonator ──
            bool("remote_detonator.enabled"),
            integer("remote_detonator.fuse_ticks", 1, 1200,
                    "Фитиль подожжённого детонатором TNT, тики (80 = как от редстоуна)"),
            integer("remote_detonator.cooldown_ms", 0, 60000,
                    "Кулдаун между подрывами одного игрока, мс"),
            integer("remote_detonator.max_distance", 0, 30000000,
                    "Макс. дистанция до привязанного TNT, блоки (0 = без лимита)"),
            bool("remote_detonator.cross_world"),
            integer("remote_detonator.max_uses", 1, 10000,
                    "Прочность детонатора на крафте (одна единица = один подрыв)"),
            string("remote_detonator.ignite_sound", false, 64),
            string("remote_detonator.bind_sound", false, 64),

            // ── UI-Items · WR Binder ──
            bool("wireless_binder.enabled"),
            bool("wireless_binder.show_hint"),
            integer("wireless_binder.max_uses", 1, 10000,
                    "Прочность WR Binder (одно открытие меню = одна единица)"),
            duration("wireless_binder.unlock_window"),
            duration("wireless_binder.cooldown"),
            string("wireless_binder.open_sound", false, 64),
            string("wireless_binder.break_sound", false, 64),

            // ── UI-Items · portable workbench ──
            bool("portable_workbench.enabled"),
            integer("portable_workbench.max_charges", 1, 1000000,
                    "Заряды портативного верстака (одно открытие = один заряд)"),
            integer("portable_workbench.cooldown_ms", 0, 60000,
                    "Кулдаун между открытиями верстака одного игрока, мс"),
            integer("portable_workbench.low_warning_percent", 0, 100,
                    "Порог остатка зарядов в %, ниже которого показывается low-сообщение"),
            string("portable_workbench.open_sound", false, 64),
            string("portable_workbench.break_sound", false, 64),
            string("portable_workbench.break_particle", false, 64),
            integer("portable_workbench.break_particle_count", 0, 1000),

            notBlank("plugin_version", 32),
            string("prefix", false, 512)
        ));

        // ── UI-Enchantments · custom enchantment registry entries ──
        // The registry is filled once at bootstrap, so every value here is
        // restart-only. Supported items stay code-side (they are tag/list unions
        // the registry API cannot express through a config string).
        rules.add(bool("enchantments.enabled"));
        rules.add(integer("enchantments.defaults.weight", 1, 1024));
        rules.add(integer("enchantments.defaults.min_cost_base", 0, 1_000_000));
        rules.add(integer("enchantments.defaults.min_cost_per_level", 0, 1_000_000));
        rules.add(integer("enchantments.defaults.max_cost_base", 0, 1_000_000));
        rules.add(integer("enchantments.defaults.max_cost_per_level", 0, 1_000_000));

        for (String id : com.ultimateimprovements.enchant.Enchantments.IDS) {
            rules.add(bool("enchantments." + id + ".enabled"));
            rules.add(notBlank("enchantments." + id + ".name_en", 128));
            rules.add(notBlank("enchantments." + id + ".name_ru", 128));
            rules.add(integer("enchantments." + id + ".max_level", 1, 255));
            rules.add(integer("enchantments." + id + ".anvil_cost", 0, 1_000_000));
            rules.add(stringEnum("enchantments." + id + ".active_slots", ACTIVE_SLOT_GROUPS));
        }
        return List.copyOf(rules);
    }
}
