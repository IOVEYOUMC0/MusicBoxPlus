package com.huidu.musicboxplus.core.backup;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Builds a zip of the user-owned parts of the plugin data folder.
 *
 * Pure JDK and static on purpose: the backup contract must be testable without a running
 * server, and none of its inputs come from the plugin singleton.
 */
public final class BackupService {
    private static final String ARCHIVE_PREFIX = "musicbox-backup-";
    private static final String ARCHIVE_SUFFIX = ".zip";
    private static final Pattern ARCHIVE_NAME = Pattern.compile(
            "musicbox-backup-(\\d{8}-\\d{6})(?:-(\\d{1,18}))?\\.zip");
    private static final DateTimeFormatter ARCHIVE_TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);
    private static final long MAX_FILE_BYTES = 512L * 1024L * 1024L;
    private static final String EXTERNAL_PUBLISHED_PREFIX = "_external/published-music/";

    private BackupService() {
    }

    /**
     * Creates one archive and applies the retention limit. keep is the number of archives to retain,
     * or a non-positive value to disable pruning.
     */
    public static BackupResult create(
            File dataFolder, File backupDir, File publishedFolder, Path sqliteSnapshot, int keep) throws IOException {
        Objects.requireNonNull(dataFolder, "dataFolder");
        Objects.requireNonNull(backupDir, "backupDir");

        Path dataRoot = resolveDataRoot(dataFolder);
        Path backupRoot = resolveBackupRoot(backupDir);
        Path backupRealRoot = backupRoot.toRealPath();
        // If the destination is the data root itself, excluding that whole subtree would produce
        // an empty archive. The whitelist already keeps .zip archives out in that layout.
        Path excludedBackupRoot = backupRealRoot.startsWith(dataRoot)
                && !backupRealRoot.equals(dataRoot) ? backupRealRoot : null;

        List<String> skipped = new ArrayList<>();
        List<ArchiveFile> files = collectFiles(dataRoot, excludedBackupRoot, publishedFolder, skipped);
        if (sqliteSnapshot != null) {
            if (!Files.isRegularFile(sqliteSnapshot, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("SQLite snapshot is missing: " + sqliteSnapshot);
            }
            files.add(new ArchiveFile(sqliteSnapshot, "data.db"));
        }

        if (!skipped.isEmpty()) {
            throw new IOException("Incomplete backup, cannot archive " + skipped.size() + " file(s), first: " + skipped.getFirst());
        }

        // Only completed backups have names that participate in retention. A crash during
        // compression or verification can leave a .part, never a seemingly usable .zip.
        Path pending = Files.createTempFile(backupRoot, ".musicbox-", ".part");
        Path archive;
        try {
            writeArchive(pending, files);
            int verified = checkArchive(pending, sqliteSnapshot != null);
            if (verified != files.size()) {
                throw new IOException("Unexpected entry count in the new backup");
            }
            archive = publishArchive(backupRoot, pending, LocalDateTime.now(ZoneId.systemDefault()));
        } catch (IOException | RuntimeException failure) {
            deleteAfterFailure(pending, failure);
            throw failure;
        }

        long bytes = Files.size(archive);
        int pruned = prune(backupRoot, archive, keep);
        return new BackupResult(
                archive, bytes, files.size(), sqliteSnapshot != null, skipped, pruned);
    }

    /** Reads a named backup (or the most recent one) without extracting or modifying it. */
    public static Path verify(Path backupDir, String fileName, boolean requireSqlite) throws IOException {
        Path archive;
        if (fileName == null) {
            try (Stream<Path> files = Files.list(backupDir)) {
                archive = files.filter(path -> isArchiveName(path.getFileName().toString()))
                        .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                        .max(Comparator.comparing(BackupService::archiveSortKey))
                        .orElseThrow(() -> new IOException("No backup in " + backupDir));
            }
        } else {
            if (!isArchiveName(fileName)) {
                throw new IOException("Expected a MusicBox backup file name");
            }
            archive = backupDir.resolve(fileName);
        }
        checkArchive(archive, requireSqlite);
        return archive;
    }

    private static int checkArchive(Path archive, boolean requireSqlite) throws IOException {
        if (!Files.isRegularFile(archive, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Backup is missing: " + archive);
        }
        Set<String> names = new HashSet<>();
        byte[] buffer = new byte[32 * 1024];
        // Opening the central directory alone does not check entry payloads. ZipFile also
        // does not compare CRCs on read, so verify every entry explicitly.
        try (ZipFile zip = new ZipFile(archive.toFile(), StandardCharsets.UTF_8)) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.isBlank() || name.startsWith("/") || name.contains("\\") || name.contains(":")
                        || List.of(name.split("/")).contains("..") || !names.add(name)) {
                    throw new IOException("Invalid or duplicate backup entry: " + name);
                }
                CRC32 crc = new CRC32();
                long read = 0;
                try (InputStream input = zip.getInputStream(entry)) {
                    for (int count; (count = input.read(buffer)) != -1; ) {
                        crc.update(buffer, 0, count);
                        read += count;
                    }
                }
                if (read != entry.getSize() || crc.getValue() != entry.getCrc()
                        || (read == 0 && ("config.yml".equals(name) || "data.db".equals(name)))) {
                    throw new IOException("Damaged or empty backup entry: " + name);
                }
            }
        }
        if (!names.contains("config.yml") || (requireSqlite && !names.contains("data.db"))) {
            throw new IOException("Missing " + (names.contains("config.yml") ? "data.db" : "config.yml"));
        }
        return names.size();
    }

    private static Path resolveDataRoot(File dataFolder) throws IOException {
        // Resolve the root once so walked paths and archive entry names share one spelling.
        Path root = dataFolder.toPath().toAbsolutePath().normalize().toRealPath();
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Data folder is not a directory: " + root);
        }
        return root;
    }

    private static Path resolveBackupRoot(File backupDir) throws IOException {
        Path root = backupDir.toPath().toAbsolutePath().normalize();
        Files.createDirectories(root);
        // Keep the caller's spelling for the returned archive path; the canonical form is used
        // only for the "is this folder inside the data folder" comparison.
        return root;
    }

    private static List<ArchiveFile> collectFiles(Path dataRoot, Path excludedBackupRoot,
                                                  File publishedFolder, List<String> skipped) throws IOException {
        Set<Path> seen = new HashSet<>();
        List<Path> localFiles = new ArrayList<>();
        collectTopLevelData(dataRoot, excludedBackupRoot, seen, localFiles, skipped);
        collectTree(dataRoot.resolve("lang"), dataRoot, excludedBackupRoot, seen, localFiles, skipped);
        collectTree(dataRoot.resolve("songs"), dataRoot, excludedBackupRoot, seen, localFiles, skipped);
        collectTree(dataRoot.resolve("favorites"), dataRoot, excludedBackupRoot, seen, localFiles, skipped);
        collectTree(dataRoot.resolve("purchase-journal"), dataRoot, excludedBackupRoot, seen, localFiles, skipped);

        List<ArchiveFile> external = new ArrayList<>();
        if (publishedFolder != null) {
            Path root = publishedFolder.toPath().toAbsolutePath().normalize();
            if (Files.isSymbolicLink(root)) {
                throw new IOException("Published music directory is a symbolic link: " + root);
            }
            if (!Files.notExists(root)) {
                root = root.toRealPath();
                boolean local = root.startsWith(dataRoot);
                List<Path> publishedFiles = local ? localFiles : new ArrayList<>();
                List<String> publishedSkipped = local ? skipped : new ArrayList<>();
                try (Stream<Path> authorFolders = Files.list(root)) {
                    for (Path author : authorFolders.filter(BackupService::isAuthorFolder).toList()) {
                        collectTree(author, local ? dataRoot : root, excludedBackupRoot,
                                seen, publishedFiles, publishedSkipped);
                    }
                }
                if (!local) {
                    for (Path file : publishedFiles) {
                        external.add(new ArchiveFile(file, EXTERNAL_PUBLISHED_PREFIX + entryName(root, file)));
                    }
                    for (String name : publishedSkipped) {
                        skipped.add(EXTERNAL_PUBLISHED_PREFIX + name);
                    }
                }
            }
        }

        List<ArchiveFile> files = new ArrayList<>();
        for (Path file : localFiles) {
            files.add(new ArchiveFile(file, entryName(dataRoot, file)));
        }
        files.addAll(external);
        return files;
    }

    private static boolean isAuthorFolder(Path path) {
        try {
            UUID.fromString(path.getFileName().toString());
            return !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private record ArchiveFile(Path file, String entryName) {
    }

    private static void collectTopLevelData(
            Path dataRoot,
            Path excludedBackupRoot,
            Set<Path> seen,
            List<Path> files,
            List<String> skipped) throws IOException {
        Files.walkFileTree(dataRoot, Set.of(), 1, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                String name = file.getFileName().toString();
                if (name.endsWith(".yml") || name.equals("song-identities.json")) {
                    acceptFile(file, attributes, dataRoot, excludedBackupRoot, seen, files, skipped);
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void collectTree(
            Path start,
            Path dataRoot,
            Path excludedBackupRoot,
            Set<Path> seen,
            List<Path> files,
            List<String> skipped) throws IOException {
        // NOFOLLOW_LINKS is the walkFileTree default: a linked directory is visited as a file and
        // never descended into, so a link cannot pull data from outside the data folder.
        if (Files.notExists(start, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        if (!Files.isDirectory(start, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Cannot back up directory: " + start);
        }
        Files.walkFileTree(start, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(
                    Path directory, BasicFileAttributes attributes) {
                Path absolute = directory.toAbsolutePath().normalize();
                if (excludedBackupRoot != null && absolute.startsWith(excludedBackupRoot)) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                acceptFile(file, attributes, dataRoot, excludedBackupRoot, seen, files, skipped);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static boolean acceptFile(
            Path file,
            BasicFileAttributes attributes,
            Path dataRoot,
            Path excludedBackupRoot,
            Set<Path> seen,
            List<Path> files,
            List<String> skipped) {
        // Symlinks are reported by NOFOLLOW attributes; never archive their target.
        if (!attributes.isRegularFile() || attributes.isSymbolicLink()) {
            skipped.add(entryName(dataRoot, file));
            return false;
        }
        Path absolute = file.toAbsolutePath().normalize();
        if (excludedBackupRoot != null && absolute.startsWith(excludedBackupRoot)) {
            return false;
        }
        if (!seen.add(absolute)) {
            return false;
        }
        if (attributes.size() > MAX_FILE_BYTES) {
            // Report the limit before any output is written or older backups are pruned.
            skipped.add(entryName(dataRoot, absolute));
            return false;
        }
        files.add(absolute);
        return true;
    }

    private static synchronized Path publishArchive(Path backupRoot, Path pending, LocalDateTime now) throws IOException {
        String timestamp = ARCHIVE_TIMESTAMP.format(now);
        for (int sequence = 1; ; sequence++) {
            String suffix = sequence == 1 ? "" : "-" + sequence;
            Path candidate = backupRoot.resolve(
                    ARCHIVE_PREFIX + timestamp + suffix + ARCHIVE_SUFFIX);
            try {
                // Same directory rename, without replacing any previously completed archive.
                return Files.move(pending, candidate);
            } catch (FileAlreadyExistsException ignored) {
                // A same-second archive already owns this name; try the next suffix.
            }
        }
    }

    private static void writeArchive(Path archive, List<ArchiveFile> files) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(
                new BufferedOutputStream(Files.newOutputStream(
                        archive, StandardOpenOption.WRITE)),
                StandardCharsets.UTF_8)) {
            for (ArchiveFile file : files) {
                BasicFileAttributes before = Files.readAttributes(file.file(), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                zip.putNextEntry(new ZipEntry(file.entryName()));
                long copied;
                try (InputStream input = new BufferedInputStream(Files.newInputStream(file.file(), LinkOption.NOFOLLOW_LINKS))) {
                    copied = input.transferTo(zip);
                }
                zip.closeEntry();
                BasicFileAttributes after = Files.readAttributes(file.file(), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (copied != before.size() || copied != after.size()
                        || !before.lastModifiedTime().equals(after.lastModifiedTime())
                        || !Objects.equals(before.fileKey(), after.fileKey())) {
                    throw new IOException("File changed while being backed up: " + file.entryName());
                }
            }
        }
    }

    private static String entryName(Path dataRoot, Path file) {
        StringBuilder name = new StringBuilder();
        for (Path part : dataRoot.relativize(file)) {
            if (name.length() > 0) {
                name.append('/');
            }
            name.append(part);
        }
        return name.toString();
    }

    private static void deleteAfterFailure(Path archive, Throwable failure) {
        try {
            Files.deleteIfExists(archive);
        } catch (IOException cleanupFailure) {
            // Keep the original write failure primary; the leftover path is still useful.
            failure.addSuppressed(cleanupFailure);
        }
    }

    private static int prune(Path backupRoot, Path created, int keep) throws IOException {
        if (keep <= 0) {
            return 0;
        }
        List<Path> archives;
        try (Stream<Path> listing = Files.list(backupRoot)) {
            archives = listing
                    // A clock adjustment must not immediately prune the new backup.
                    .filter(path -> !path.equals(created) && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    // Only archives this service names are candidates; other zips in the folder
                    // are not ours to delete.
                    .filter(path -> isArchiveName(path.getFileName().toString()))
                    // A plain string sort puts "-2.zip" before ".zip" ('-' < '.'), so compare
                    // the timestamp and the numeric same-second suffix separately.
                    .sorted(Comparator.comparing(BackupService::archiveSortKey))
                    .toList();
        }
        int excess = archives.size() + 1 - keep;
        if (excess <= 0) {
            return 0;
        }
        for (int index = 0; index < excess; index++) {
            Files.delete(archives.get(index));
        }
        return excess;
    }

    private static boolean isArchiveName(String name) {
        return ARCHIVE_NAME.matcher(name).matches();
    }

    private static String archiveSortKey(Path path) {
        Matcher matcher = ARCHIVE_NAME.matcher(path.getFileName().toString());
        if (!matcher.matches()) {
            return path.getFileName().toString();
        }
        long sequence = matcher.group(2) == null ? 1L : Long.parseLong(matcher.group(2));
        // Fixed width makes the whole key sortable while preserving numeric suffix order.
        return matcher.group(1) + "-" + String.format(Locale.ROOT, "%018d", sequence);
    }

    /** Immutable result of one backup run. */
    public record BackupResult(
            Path archive,
            long bytes,
            int entries,
            boolean databaseFileIncluded,
            List<String> skipped,
            int pruned) {
        public BackupResult {
            archive = Objects.requireNonNull(archive, "archive");
            skipped = List.copyOf(skipped);
        }
    }
}
