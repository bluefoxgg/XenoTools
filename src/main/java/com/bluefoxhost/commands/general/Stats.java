package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.sun.management.OperatingSystemMXBean;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.awt.Color;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.text.DecimalFormat;
import java.util.concurrent.TimeUnit;

public class Stats extends Command {
    private static final DecimalFormat DECIMAL = new DecimalFormat("0.0");
    private static final DecimalFormat LOAD_DECIMAL = new DecimalFormat("0.00");

    public Stats() {
        super(Commands.slash("stats", "Get the bot's stats"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        RuntimeMXBean runtimeBean = ManagementFactory.getRuntimeMXBean();
        OperatingSystemMXBean osBean = tryGetOperatingSystemBean();
        DiskStats diskStats = readDiskStats();

        long heapUsed = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        long rssBytes = readLinuxProcessResidentBytes();
        long displayedProcessMemory = rssBytes > 0 ? rssBytes : heapUsed;

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "stats.title"))
                .setDescription(tr(event, "stats.description"))
                .setField(tr(event, "stats.section_cpu"), buildCpuSection(event, osBean), true)
                .setField(tr(event, "stats.section_memory"), buildMemorySection(event, osBean, displayedProcessMemory), true)
                .setField(tr(event, "stats.section_disk"), buildDiskSection(event, diskStats), true)
                .setField(tr(event, "stats.section_runtime"), buildRuntimeSection(event, runtimeBean, event.getJDA().getGatewayPing()), false)
                .setField(tr(event, "stats.section_host"), buildHostSection(event, osBean, diskStats.mountPath), false)
                .setColor(new Color(88, 101, 242));
        embedBuilder.setFooter(null);
        embedBuilder.setTimestamp(null);

        event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
    }

    private String buildCpuSection(SlashCommandInteractionEvent event, OperatingSystemMXBean osBean) {
        String cpuUsage = tr(event, "stats.not_available");
        if (osBean != null) {
            double systemCpuLoad = osBean.getSystemCpuLoad();
            if (systemCpuLoad >= 0) {
                cpuUsage = formatPercent(systemCpuLoad);
            }
        }

        return tr(
                event,
                "stats.cpu_value",
                inlineCode(cpuUsage),
                inlineCode(String.valueOf(Runtime.getRuntime().availableProcessors())),
                inlineCode(readLoadAverageSummary(osBean))
        );
    }

    private String buildMemorySection(SlashCommandInteractionEvent event, OperatingSystemMXBean osBean, long processMemoryBytes) {
        String hostUsage = tr(event, "stats.not_available");
        String hostFree = tr(event, "stats.not_available");
        if (osBean != null && osBean.getTotalPhysicalMemorySize() > 0) {
            long totalPhysical = osBean.getTotalPhysicalMemorySize();
            long freePhysical = Math.max(0L, osBean.getFreePhysicalMemorySize());
            long usedPhysical = Math.max(0L, totalPhysical - freePhysical);
            hostUsage = formatBytes(usedPhysical) + " / " + formatBytes(totalPhysical);
            hostFree = formatBytes(freePhysical);
        }

        return tr(
                event,
                "stats.memory_layout",
                inlineCode(hostUsage),
                inlineCode(hostFree),
                inlineCode(formatBytes(processMemoryBytes))
        );
    }

    private String buildDiskSection(SlashCommandInteractionEvent event, DiskStats diskStats) {
        return tr(
                event,
                "stats.disk_value",
                inlineCode(formatBytes(diskStats.usedBytes) + " / " + formatBytes(diskStats.totalBytes)),
                inlineCode(formatBytes(diskStats.freeBytes)),
                inlineCode(formatDiskPercent(diskStats.usedBytes, diskStats.totalBytes))
        );
    }

    private String buildRuntimeSection(SlashCommandInteractionEvent event, RuntimeMXBean runtimeBean, long gatewayPing) {
        return tr(
                event,
                "stats.runtime_value",
                inlineCode(formatDuration(runtimeBean.getUptime())),
                inlineCode(System.getProperty("java.version")),
                inlineCode(gatewayPing + "ms")
        );
    }

    private String buildHostSection(SlashCommandInteractionEvent event, OperatingSystemMXBean osBean, String mountPath) {
        String system = System.getProperty("os.name");
        if (osBean != null) {
            system = system + " " + osBean.getVersion();
        }

        return tr(
                event,
                "stats.host_value",
                inlineCode(system),
                inlineCode(System.getProperty("os.arch")),
                inlineCode(mountPath)
        );
    }

    private static OperatingSystemMXBean tryGetOperatingSystemBean() {
        java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
        if (bean instanceof OperatingSystemMXBean) {
            return (OperatingSystemMXBean) bean;
        }
        return null;
    }

    private static String readLoadAverageSummary(OperatingSystemMXBean osBean) {
        Path procLoadavg = Paths.get("/proc/loadavg");
        if (Files.isReadable(procLoadavg)) {
            try {
                String content = Files.readString(procLoadavg).trim();
                String[] parts = content.split("\\s+");
                if (parts.length >= 3) {
                    return parts[0] + " / " + parts[1] + " / " + parts[2];
                }
            } catch (IOException ignored) {
                // Fall back to the MXBean value below.
            }
        }

        if (osBean == null) {
            return "N/A";
        }

        double loadAverage = osBean.getSystemLoadAverage();
        if (loadAverage < 0) {
            return "N/A";
        }

        String formatted = LOAD_DECIMAL.format(loadAverage);
        return formatted + " / " + formatted + " / " + formatted;
    }

    private static DiskStats readDiskStats() {
        Path currentPath = Paths.get("").toAbsolutePath();
        Path rootPath = currentPath.getRoot() != null ? currentPath.getRoot() : currentPath;

        try {
            long total = Files.getFileStore(rootPath).getTotalSpace();
            long free = Files.getFileStore(rootPath).getUsableSpace();
            return new DiskStats(total, Math.max(0L, total - free), free, rootPath.toString());
        } catch (IOException ignored) {
            return new DiskStats(0L, 0L, 0L, rootPath.toString());
        }
    }

    private static long readLinuxProcessResidentBytes() {
        Path statusPath = Paths.get("/proc/self/status");
        if (!Files.isReadable(statusPath)) {
            return -1L;
        }

        try (BufferedReader reader = Files.newBufferedReader(statusPath)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("VmRSS:")) {
                    continue;
                }

                String[] parts = line.trim().split("\\s+");
                if (parts.length >= 2) {
                    return Long.parseLong(parts[1]) * 1024L;
                }
            }
        } catch (IOException | NumberFormatException ignored) {
            return -1L;
        }

        return -1L;
    }

    private static String formatPercent(double value) {
        return DECIMAL.format(value * 100) + "%";
    }

    private static String formatDiskPercent(long usedBytes, long totalBytes) {
        if (totalBytes <= 0) {
            return "N/A";
        }
        return Math.round((usedBytes * 100.0) / totalBytes) + "%";
    }

    private static String formatBytes(long bytes) {
        if (bytes <= 0) {
            return bytes == 0 ? "0.0 B" : "N/A";
        }

        double value = bytes;
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int unitIndex = 0;
        while (value >= 1024 && unitIndex < units.length - 1) {
            value /= 1024.0;
            unitIndex++;
        }
        return DECIMAL.format(value) + " " + units[unitIndex];
    }

    private static String formatDuration(long uptimeMs) {
        long days = TimeUnit.MILLISECONDS.toDays(uptimeMs);
        long hours = TimeUnit.MILLISECONDS.toHours(uptimeMs) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(uptimeMs) % 60;
        long seconds = TimeUnit.MILLISECONDS.toSeconds(uptimeMs) % 60;

        if (days > 0) {
            return days + "d " + hours + "h " + minutes + "m";
        }
        if (hours > 0) {
            return hours + "h " + minutes + "m " + seconds + "s";
        }
        return minutes + "m " + seconds + "s";
    }

    private static String inlineCode(String value) {
        return "`" + value + "`";
    }

    private static final class DiskStats {
        private final long totalBytes;
        private final long usedBytes;
        private final long freeBytes;
        private final String mountPath;

        private DiskStats(long totalBytes, long usedBytes, long freeBytes, String mountPath) {
            this.totalBytes = totalBytes;
            this.usedBytes = usedBytes;
            this.freeBytes = freeBytes;
            this.mountPath = mountPath;
        }
    }
}
