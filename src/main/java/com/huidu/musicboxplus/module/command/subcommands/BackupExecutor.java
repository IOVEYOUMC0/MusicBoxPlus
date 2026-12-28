package com.huidu.musicboxplus.module.command.subcommands;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.common.Permissions;
import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.common.utils.AsyncTaskManager;
import com.huidu.musicboxplus.common.utils.LogLocale;
import com.huidu.musicboxplus.common.utils.MessageUtils;
import com.huidu.musicboxplus.common.utils.scheduler.Scheduler;
import com.huidu.musicboxplus.core.backup.BackupService;
import com.huidu.musicboxplus.core.db.DatabaseLoader;
import com.huidu.musicboxplus.module.command.SubCommand;
import com.huidu.musicboxplus.module.edit.publish.PublishedMusicManager;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * /musicboxplus backup: zip the data folder (config, language files, songs, and the SQLite
 * database) into backups/ and prune old archives.
 *
 * This exists because the only copy of a player's library is the live data folder. Until now the
 * recovery path for a bad edit or a failed upgrade was "restore the server backup, if there is one".
 *
 * The zip is built off the server thread: walking a large songs tree and compressing it is
 * seconds of I/O, and on Folia blocking a region thread for that long stalls every player in it.
 */
public class BackupExecutor implements SubCommand {

    /** Keeps the directory from growing without bound; arbitrary but generous for a private server. */
    private static final int KEEP = 10;

    private final AtomicBoolean running = new AtomicBoolean();

    @Override
    public void execute(CommandSender sender, String[] args) {
        MusicBox plugin = MusicBox.getInstance();
        boolean verify = args.length > 0 && args[0].equalsIgnoreCase("verify");
        if (args.length > 2 || (args.length > 0 && !verify)) {
            sender.sendMessage(Component.text("/musicbox backup [verify [musicbox-backup-YYYYMMDD-HHMMSS.zip]]"));
            return;
        }
        if (!running.compareAndSet(false, true)) {
            MessageUtils.send(sender, Lang.BACKUP_RUNNING);
            return;
        }
        if (!verify) {
            MessageUtils.send(sender, Lang.BACKUP_STARTED);
        }

        AsyncTaskManager.runAsync(() -> {
            try {
                var database = DatabaseLoader.getBase();
                File dataFolder = plugin.getDataFolder();
                File backupDir = new File(dataFolder, "backups");
                if (verify) {
                    boolean mysql = database.isMySQL();
                    Path verified = BackupService.verify(backupDir.toPath(), args.length == 2 ? args[1] : null, !mysql);
                    respond(sender, () -> {
                        String message = LogLocale.text(plugin, "Verified backup ZIP ", "已校验备份压缩包 ");
                        sender.sendMessage(Component.text(message + verified.getFileName()));
                        if (mysql) {
                            MessageUtils.send(sender, Lang.BACKUP_MYSQL_NOTE);
                        }
                    });
                    return;
                }
                File publishedFolder = PublishedMusicManager.resolvePublishedFolder(plugin);
                BackupService.BackupResult result;
                if (database.isMySQL()) {
                    result = BackupService.create(dataFolder, backupDir, publishedFolder, null, KEEP);
                } else {
                    Files.createDirectories(backupDir.toPath());
                    Path scratch = Files.createTempDirectory(backupDir.toPath(), ".sqlite-snapshot-");
                    Path snapshot = scratch.resolve("data.db");
                    try {
                        database.snapshotSqlite(snapshot);
                        result = BackupService.create(dataFolder, backupDir, publishedFolder, snapshot, KEEP);
                    } finally {
                        try {
                            Files.deleteIfExists(snapshot);
                            Files.deleteIfExists(scratch);
                        } catch (java.io.IOException cleanupFailure) {
                            plugin.getLogger().log(java.util.logging.Level.WARNING,
                                    "Could not clean up the SQLite backup snapshot", cleanupFailure);
                        }
                    }
                }
                respond(sender, () -> report(sender, result));
            } catch (Exception failure) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Backup failed", failure);
                respond(sender, () -> MessageUtils.send(sender, Lang.BACKUP_FAILED,
                        "{error}", String.valueOf(failure.getMessage())));
            } finally {
                running.set(false);
            }
        }, () -> {
            running.set(false);
            respond(sender, () -> MessageUtils.send(sender, Lang.BACKUP_QUEUE_FULL));
        });
    }

    private static void respond(CommandSender sender, Runnable action) {
        if (sender instanceof org.bukkit.entity.Player player) {
            Scheduler.entity(player, action);
        } else {
            Scheduler.global(action);
        }
    }

    private void report(CommandSender sender,
                        BackupService.BackupResult result) {
        double megabytes = result.bytes() / (1024.0 * 1024.0);
        MessageUtils.send(sender, Lang.BACKUP_CREATED,
                "{path}", String.valueOf(result.archive()),
                "{size}", String.format(java.util.Locale.ROOT, "%.1f", megabytes),
                "{files}", String.valueOf(result.entries()));
        if (!result.databaseFileIncluded()) {
            MessageUtils.send(sender, Lang.BACKUP_MYSQL_NOTE);
        }
        if (!result.skipped().isEmpty()) {
            MessageUtils.send(sender, Lang.BACKUP_SKIPPED,
                    "{count}", String.valueOf(result.skipped().size()));
        }
        if (result.pruned() > 0) {
            MessageUtils.send(sender, Lang.BACKUP_PRUNED,
                    "{count}", String.valueOf(result.pruned()));
        }
    }

    @Override
    public boolean canExecute(CommandSender sender) {
        return sender.hasPermission(Permissions.ADMIN) || sender.hasPermission(Permissions.RELOAD);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        return args.length == 1 && "verify".startsWith(args[0].toLowerCase(java.util.Locale.ROOT))
                ? List.of("verify") : List.of();
    }
}
