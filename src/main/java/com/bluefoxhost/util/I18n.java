package com.bluefoxhost.util;

import java.text.MessageFormat;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class I18n {
    public static final String DEFAULT_LANGUAGE = "en";
    private static final Map<String, Map<String, String>> TRANSLATIONS = new HashMap<>();

    static {
        Map<String, String> en = new HashMap<>();
        en.put("common.error", "Error");
        en.put("common.success", "Success");
        en.put("common.none", "None");
        en.put("common.unknown", "Unknown");
        en.put("error.guild_only", "This command can only be used in a server.");
        en.put("error.no_permission_admin", "You must have Administrator permissions to use this command.");
        en.put("error.bot_manage_messages", "I need the 'Manage Messages' permission in this channel to delete messages.");
        en.put("error.amount_range", "Amount must be between 1 and 100.");
        en.put("help.title", "Help");
        en.put("help.category.general", "General");
        en.put("help.category.admin", "Admin");
        en.put("help.category.other", "Other");
        en.put("ping.title", "Latency");
        en.put("ping.value", "{0} ms");
        en.put("about.title", "About");
        en.put("about.description", "General information about this bot.");
        en.put("about.version", "Version");
        en.put("about.java", "Java");
        en.put("about.guild_count", "Guild Count");
        en.put("about.ping", "Ping");
        en.put("about.uptime", "Uptime");
        en.put("stats.title", "Bot Statistics");
        en.put("stats.uptime", "Uptime");
        en.put("stats.guild_count", "Guild Count");
        en.put("stats.memory_usage", "Memory Usage");
        en.put("stats.memory_value", "{0} MB");
        en.put("stats.uptime_value", "{0} days, {1} hours, {2} minutes, {3} seconds");
        en.put("server_info.title", "Server Information");
        en.put("server_info.desc", "**ID**: {0}\n**Name**: {1}\n**Description**: {2}\n**Owner**: {3}\n**Members**: {4}\n**Boosts**: {5}\n**Boost Role**: {6}\n**Creation**: {7}\n");
        en.put("user_info.title", "User Information");
        en.put("user_info.desc", "**ID**: {0}\n**Name**: {1}\n**Creation**: {2}\n**Bot**: {3}");
        en.put("user_info.yes", "yes");
        en.put("user_info.no", "no");
        en.put("premium.title", "Premium");
        en.put("premium.enabled", "This server has premium");
        en.put("premium.disabled", "This server does not have premium");
        en.put("premium.counter_limits_title", "Counter Limits");
        en.put("premium.counter_limits_value", "Free: {0} | Premium: {1}");
        en.put("premium.expires_title", "Premium Expires");
        en.put("premium.expires_never", "Never (permanent)");
        en.put("premium.expires_not_active", "Not active");
        en.put("premium.exclusive_counters_title", "Premium Counter Types");
        en.put("premium.exclusive_counters_value", "`uptime`, `server_age`");
        en.put("premium.trial_started_title", "Premium Trial Started");
        en.put("premium.trial_started_desc", "Premium trial enabled for {0} day(s). Expires: {1}");
        en.put("premium.unknown_subcommand", "Unknown premium subcommand.");
        en.put("purge.deleted", "Deleted {0} messages.");
        en.put("counter.limit_title", "Limit Reached");
        en.put("counter.limit_free", "You have reached the maximum amount of counters for this server. To access more counters, you can upgrade to our premium plan, which allows for up to {0} counters.");
        en.put("counter.limit_premium", "You have reached the maximum amount of counters for this server.");
        en.put("counter.created_title", "Counter Created");
        en.put("counter.created_desc", "A new counter has been created. This counter voice channel will update every 10 minutes approximately.");
        en.put("counter.prefix.members", "Members");
        en.put("counter.prefix.roles", "Roles");
        en.put("counter.prefix.channels", "Channels");
        en.put("counter.prefix.boosts", "Boosts");
        en.put("counter.prefix.uptime", "Uptime");
        en.put("counter.prefix.bans", "Bans");
        en.put("counter.prefix.server_age", "Server Age");
        en.put("counter.list_title", "Counters");
        en.put("counter.list_empty", "This server has no configured counters.");
        en.put("counter.list_item", "Type: **{0}** | Channel: {1}");
        en.put("counter.backup_title", "Counter Backup");
        en.put("counter.backup_ready", "Backup generated with {0} counters.");
        en.put("counter.import_invalid_payload", "Invalid backup payload. Expected JSON object with a `counters` array.");
        en.put("counter.import_empty", "Backup contains no counters.");
        en.put("counter.import_limit", "Import exceeds this server limit ({0}). Current: {1}, Requested: {2}.");
        en.put("counter.import_result", "Import complete. Created: {0}, Skipped invalid: {1}, Skipped premium-only: {2}.");
        en.put("counter.clear_title", "Counters Cleared");
        en.put("counter.clear_result", "Removed {0} counters from this server.");
        en.put("counter.clear_empty", "There are no counters to clear.");
        en.put("counter.type_invalid", "Invalid counter type: {0}");
        en.put("counter.premium_required", "Counter type `{0}` requires premium.");
        en.put("counter.goal_invalid", "Goal type/target is invalid. Supported goal types: `members`, `boosts`; target must be >= 1.");
        en.put("counter.goal_set", "Set goal for `{0}` to **{1}**.");
        en.put("counter.goal_cleared", "Cleared goal for `{0}`.");
        en.put("counter.goal_list_title", "Counter Goals");
        en.put("counter.goal_empty", "No goals configured.");
        en.put("counter.goal_item", "`{0}` -> **{1}**");
        en.put("counter.goal_progress", "{0}: {1}/{2} ({3}%)");
        en.put("counter.goal_progress_complete", "{0}: {1}/{2} ({3})");
        en.put("counter.goal_complete", "complete");
        en.put("counter.unknown_subcommand", "Unknown counter subcommand.");
        en.put("ownership.denied", "This command is restricted to the configured bot owner.");
        en.put("ownership.grant_title", "Premium Granted");
        en.put("ownership.grant_desc", "Premium enabled for guild `{0}`.");
        en.put("ownership.remove_title", "Premium Removed");
        en.put("ownership.remove_desc", "Premium disabled for guild `{0}`.");
        en.put("ownership.ban_title", "Guild Banned");
        en.put("ownership.ban_desc", "Guild `{0}` has been banned from using the bot.");
        en.put("ownership.unban_title", "Guild Unbanned");
        en.put("ownership.unban_desc", "Guild `{0}` has been unbanned.");
        en.put("ownership.guild_info_title", "Guild Info");
        en.put("ownership.guild_info_desc", "Details for guild `{0}`.");
        en.put("ownership.guild_info_name", "Name");
        en.put("ownership.guild_info_members", "Members");
        en.put("ownership.guild_info_boosts", "Boosts");
        en.put("ownership.guild_info_counters", "Counters");
        en.put("ownership.guild_info_premium", "Premium");
        en.put("ownership.guild_info_banned", "Banned");
        en.put("ownership.guild_info_language", "Language");
        en.put("ownership.guild_info_expires", "Premium Expires");
        en.put("ownership.guild_list_title", "Top Guilds");
        en.put("ownership.guild_list_total", "Guilds Total");
        en.put("ownership.guild_list_sort", "Sorted By");
        en.put("ownership.guild_list_limit", "Limit");
        en.put("ownership.guild_list_members", "Members");
        en.put("ownership.guild_list_boosts", "Boosts");
        en.put("ownership.guild_list_counters", "Counters");
        en.put("ownership.guild_list_premium", "Premium");
        en.put("ownership.guild_list_empty", "No guilds found.");
        en.put("ownership.unknown_subcommand", "Unknown ownership subcommand.");
        en.put("reload.title", "Reload");
        en.put("reload.success", "Reloaded caches and background systems.");
        en.put("reload.failed", "Reload failed. Check bot logs for details.");
        en.put("ip_lookup.title", "IP Lookup");
        en.put("ip_lookup.desc", "**IP**: {0}\n**Hostname**: {1}\n**Anycast**: {2}\n**City**: {3}\n**Region**: {4}\n**Country**: {5}\n**Location**: {6}\n**Organization**: {7}\n**Postal Code**: {8}\n**Timezone**: {9}\n");
        en.put("ip_lookup.failed", "Failed to fetch information for IP: {0}");
        en.put("mc.title", "Minecraft Server Status");
        en.put("mc.desc", "**Online**: {0}\n**Host**: {1}\n**Port**: {2}\n**Version**: {3}\n**Players**: {4}/{5}\n**MOTD**: ```{6}```");
        en.put("mc.failed", "Failed to fetch minecraft server information for: {0}:{1}");
        en.put("language.current_title", "Language");
        en.put("language.current_desc", "Current language: **{0}**\nSupported: {1}");
        en.put("language.updated_title", "Language Updated");
        en.put("language.updated_desc", "Server language set to **{0}**.");
        en.put("language.invalid", "Unsupported language code. Supported: {0}");

        Map<String, String> es = new HashMap<>();
        es.put("common.error", "Error");
        es.put("common.success", "Exito");
        es.put("common.none", "Ninguno");
        es.put("common.unknown", "Desconocido");
        es.put("error.guild_only", "Este comando solo se puede usar en un servidor.");
        es.put("error.no_permission_admin", "Debes tener permisos de Administrador para usar este comando.");
        es.put("error.bot_manage_messages", "Necesito el permiso 'Manage Messages' en este canal para borrar mensajes.");
        es.put("error.amount_range", "La cantidad debe estar entre 1 y 100.");
        es.put("help.title", "Ayuda");
        es.put("help.category.general", "General");
        es.put("help.category.admin", "Administracion");
        es.put("help.category.other", "Otros");
        es.put("ping.title", "Latencia");
        es.put("ping.value", "{0} ms");
        es.put("about.title", "Acerca de");
        es.put("about.description", "Informacion general sobre este bot.");
        es.put("about.version", "Version");
        es.put("about.java", "Java");
        es.put("about.guild_count", "Cantidad de servidores");
        es.put("about.ping", "Ping");
        es.put("about.uptime", "Tiempo activo");
        es.put("stats.title", "Estadisticas del Bot");
        es.put("stats.uptime", "Tiempo activo");
        es.put("stats.guild_count", "Cantidad de servidores");
        es.put("stats.memory_usage", "Uso de memoria");
        es.put("stats.memory_value", "{0} MB");
        es.put("stats.uptime_value", "{0} dias, {1} horas, {2} minutos, {3} segundos");
        es.put("server_info.title", "Informacion del Servidor");
        es.put("server_info.desc", "**ID**: {0}\n**Nombre**: {1}\n**Descripcion**: {2}\n**Owner**: {3}\n**Miembros**: {4}\n**Boosts**: {5}\n**Rol de Boost**: {6}\n**Creacion**: {7}\n");
        es.put("user_info.title", "Informacion de Usuario");
        es.put("user_info.desc", "**ID**: {0}\n**Nombre**: {1}\n**Creacion**: {2}\n**Bot**: {3}");
        es.put("user_info.yes", "si");
        es.put("user_info.no", "no");
        es.put("premium.title", "Premium");
        es.put("premium.enabled", "Este servidor tiene premium");
        es.put("premium.disabled", "Este servidor no tiene premium");
        es.put("premium.counter_limits_title", "Limites de Contadores");
        es.put("premium.counter_limits_value", "Gratis: {0} | Premium: {1}");
        es.put("premium.expires_title", "Expira Premium");
        es.put("premium.expires_never", "Nunca (permanente)");
        es.put("premium.expires_not_active", "No activo");
        es.put("premium.exclusive_counters_title", "Tipos de Contador Premium");
        es.put("premium.exclusive_counters_value", "`uptime`, `server_age`");
        es.put("premium.trial_started_title", "Prueba Premium Iniciada");
        es.put("premium.trial_started_desc", "Prueba premium activada por {0} dia(s). Expira: {1}");
        es.put("premium.unknown_subcommand", "Subcomando de premium desconocido.");
        es.put("purge.deleted", "Se eliminaron {0} mensajes.");
        es.put("counter.limit_title", "Limite Alcanzado");
        es.put("counter.limit_free", "Has alcanzado la cantidad maxima de contadores para este servidor. Para tener mas contadores, puedes actualizar al plan premium, que permite hasta {0} contadores.");
        es.put("counter.limit_premium", "Has alcanzado la cantidad maxima de contadores para este servidor.");
        es.put("counter.created_title", "Contador Creado");
        es.put("counter.created_desc", "Se ha creado un nuevo contador. Este canal de voz se actualizara aproximadamente cada 10 minutos.");
        es.put("counter.prefix.members", "Miembros");
        es.put("counter.prefix.roles", "Roles");
        es.put("counter.prefix.channels", "Canales");
        es.put("counter.prefix.boosts", "Boosts");
        es.put("counter.prefix.uptime", "Tiempo activo");
        es.put("counter.prefix.bans", "Baneos");
        es.put("counter.prefix.server_age", "Edad del Servidor");
        es.put("counter.list_title", "Contadores");
        es.put("counter.list_empty", "Este servidor no tiene contadores configurados.");
        es.put("counter.list_item", "Tipo: **{0}** | Canal: {1}");
        es.put("counter.backup_title", "Respaldo de Contadores");
        es.put("counter.backup_ready", "Respaldo generado con {0} contadores.");
        es.put("counter.import_invalid_payload", "Payload de respaldo invalido. Se espera un objeto JSON con un arreglo `counters`.");
        es.put("counter.import_empty", "El respaldo no contiene contadores.");
        es.put("counter.import_limit", "La importacion excede el limite del servidor ({0}). Actual: {1}, Solicitado: {2}.");
        es.put("counter.import_result", "Importacion completada. Creados: {0}, Omitidos invalidos: {1}, Omitidos por premium: {2}.");
        es.put("counter.clear_title", "Contadores Eliminados");
        es.put("counter.clear_result", "Se eliminaron {0} contadores de este servidor.");
        es.put("counter.clear_empty", "No hay contadores para eliminar.");
        es.put("counter.type_invalid", "Tipo de contador invalido: {0}");
        es.put("counter.premium_required", "El tipo de contador `{0}` requiere premium.");
        es.put("counter.goal_invalid", "Tipo/objetivo de meta invalido. Tipos compatibles: `members`, `boosts`; el objetivo debe ser >= 1.");
        es.put("counter.goal_set", "Meta para `{0}` establecida en **{1}**.");
        es.put("counter.goal_cleared", "Meta eliminada para `{0}`.");
        es.put("counter.goal_list_title", "Metas de Contadores");
        es.put("counter.goal_empty", "No hay metas configuradas.");
        es.put("counter.goal_item", "`{0}` -> **{1}**");
        es.put("counter.goal_progress", "{0}: {1}/{2} ({3}%)");
        es.put("counter.goal_progress_complete", "{0}: {1}/{2} ({3})");
        es.put("counter.goal_complete", "completado");
        es.put("counter.unknown_subcommand", "Subcomando de contador desconocido.");
        es.put("ownership.denied", "Este comando esta restringido al owner configurado del bot.");
        es.put("ownership.grant_title", "Premium Activado");
        es.put("ownership.grant_desc", "Premium habilitado para el servidor `{0}`.");
        es.put("ownership.remove_title", "Premium Desactivado");
        es.put("ownership.remove_desc", "Premium deshabilitado para el servidor `{0}`.");
        es.put("ownership.ban_title", "Servidor Baneado");
        es.put("ownership.ban_desc", "El servidor `{0}` fue baneado del bot.");
        es.put("ownership.unban_title", "Servidor Desbaneado");
        es.put("ownership.unban_desc", "El servidor `{0}` fue desbaneado.");
        es.put("ownership.guild_info_title", "Informacion del Servidor");
        es.put("ownership.guild_info_desc", "Detalles del servidor `{0}`.");
        es.put("ownership.guild_info_name", "Nombre");
        es.put("ownership.guild_info_members", "Miembros");
        es.put("ownership.guild_info_boosts", "Boosts");
        es.put("ownership.guild_info_counters", "Contadores");
        es.put("ownership.guild_info_premium", "Premium");
        es.put("ownership.guild_info_banned", "Baneado");
        es.put("ownership.guild_info_language", "Idioma");
        es.put("ownership.guild_info_expires", "Expira Premium");
        es.put("ownership.guild_list_title", "Top Servidores");
        es.put("ownership.guild_list_total", "Total de Servidores");
        es.put("ownership.guild_list_sort", "Ordenado Por");
        es.put("ownership.guild_list_limit", "Limite");
        es.put("ownership.guild_list_members", "Miembros");
        es.put("ownership.guild_list_boosts", "Boosts");
        es.put("ownership.guild_list_counters", "Contadores");
        es.put("ownership.guild_list_premium", "Premium");
        es.put("ownership.guild_list_empty", "No se encontraron servidores.");
        es.put("ownership.unknown_subcommand", "Subcomando de ownership desconocido.");
        es.put("reload.title", "Recargar");
        es.put("reload.success", "Se recargaron las caches y sistemas en segundo plano.");
        es.put("reload.failed", "La recarga fallo. Revisa los logs del bot para mas detalles.");
        es.put("ip_lookup.title", "Busqueda de IP");
        es.put("ip_lookup.desc", "**IP**: {0}\n**Hostname**: {1}\n**Anycast**: {2}\n**Ciudad**: {3}\n**Region**: {4}\n**Pais**: {5}\n**Ubicacion**: {6}\n**Organizacion**: {7}\n**Codigo Postal**: {8}\n**Zona Horaria**: {9}\n");
        es.put("ip_lookup.failed", "No se pudo obtener informacion para la IP: {0}");
        es.put("mc.title", "Estado del Servidor de Minecraft");
        es.put("mc.desc", "**Online**: {0}\n**Host**: {1}\n**Puerto**: {2}\n**Version**: {3}\n**Jugadores**: {4}/{5}\n**MOTD**: ```{6}```");
        es.put("mc.failed", "No se pudo obtener informacion del servidor de minecraft: {0}:{1}");
        es.put("language.current_title", "Idioma");
        es.put("language.current_desc", "Idioma actual: **{0}**\nCompatibles: {1}");
        es.put("language.updated_title", "Idioma Actualizado");
        es.put("language.updated_desc", "El idioma del servidor se establecio en **{0}**.");
        es.put("language.invalid", "Codigo de idioma no compatible. Compatibles: {0}");

        TRANSLATIONS.put("en", Collections.unmodifiableMap(en));
        TRANSLATIONS.put("es", Collections.unmodifiableMap(es));
    }

    private I18n() {
    }

    public static String t(String language, String key, Object... args) {
        String normalizedLanguage = normalizeLanguage(language);
        Map<String, String> languageMap = TRANSLATIONS.get(normalizedLanguage);
        String template = languageMap.get(key);
        if (template == null) {
            template = TRANSLATIONS.get(DEFAULT_LANGUAGE).getOrDefault(key, key);
        }
        return MessageFormat.format(template, args);
    }

    public static String normalizeLanguage(String language) {
        if (language == null) {
            return DEFAULT_LANGUAGE;
        }
        String normalized = language.toLowerCase(Locale.ROOT).trim();
        if (TRANSLATIONS.containsKey(normalized)) {
            return normalized;
        }
        return DEFAULT_LANGUAGE;
    }

    public static boolean isSupported(String language) {
        if (language == null) {
            return false;
        }
        return TRANSLATIONS.containsKey(language.toLowerCase(Locale.ROOT).trim());
    }

    public static Set<String> supportedLanguages() {
        return Collections.unmodifiableSet(TRANSLATIONS.keySet());
    }
}
