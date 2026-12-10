package stockflow.maintenance;

import stockflow.dao.Database;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.ZipFile;

/** Local administrative API; never expose through an HTTP endpoint. */
public final class MaintenanceService implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(MaintenanceService.class);
    public static final int RETENTION_COUNT = 7;
    private static final String BACKUP_PATTERN = "stockflow-[0-9]{13}-[0-9a-f-]{36}\\.zip";
    private final Database database;
    private final Path backupDir;
    private ScheduledExecutorService scheduler;
    private boolean closed;

    public MaintenanceService(Database database, Path backupDir) throws IOException {
        this.database = Objects.requireNonNull(database);
        this.backupDir = safePath(backupDir);
        Files.createDirectories(this.backupDir);
        if (!Files.isDirectory(this.backupDir, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Backup destination must be a directory");
    }

    /** Uses H2's transaction-consistent online backup, not a live file copy. */
    public synchronized Path backupNow() throws IOException, SQLException {
        try {
            return createBackup();
        } catch (IOException | SQLException | RuntimeException e) {
            LOG.error("event=backup_failed exception={}", e.getClass().getSimpleName());
            throw e;
        }
    }

    private Path createBackup() throws IOException, SQLException {
        if (closed) throw new IllegalStateException("Maintenance is closed");
        safePath(backupDir);
        String name = "stockflow-" + System.currentTimeMillis() + "-" + UUID.randomUUID();
        Path partial = Files.createTempFile(backupDir, name, ".partial");
        Path complete = backupDir.resolve(name + ".zip");
        try {
            try (var connection = database.open(); var statement = connection.createStatement()) {
                statement.execute("BACKUP TO '" + partial.toString().replace("'", "''") + "'");
            }
            validateArchive(partial);
            Files.move(partial, complete);
            retainBackups(backupDir);
            LOG.info("event=backup_completed file={} bytes={}", complete.getFileName(), Files.size(complete));
            return complete;
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    /** Idempotent. First run is after the interval, never during startup. */
    public synchronized void start() {
        if (closed) throw new IllegalStateException("Maintenance is closed");
        if (scheduler != null) return;
        long seconds = Long.parseLong(System.getProperty("stockflow.backup.seconds", "86400"));
        if (seconds <= 0) throw new IllegalArgumentException("stockflow.backup.seconds must be positive");
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "stockflow-backup");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(() -> {
            try { backupNow(); }
            catch (Exception e) { /* backupNow logs a sanitized failure; next interval retries. */ }
        }, seconds, seconds, TimeUnit.SECONDS);
    }

    /** Keeps seven newest owned archives; never recurses or follows links. */
    public static void retainBackups(Path directory) throws IOException {
        Path root = safePath(directory);
        List<Path> archives;
        try (var files = Files.list(root)) {
            archives = files.filter(p -> p.getFileName().toString().matches(BACKUP_PATTERN))
                .filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                .toList();
        }
        for (int i = RETENTION_COUNT; i < archives.size(); i++) {
            safePath(root);
            Path file = archives.get(i);
            if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) Files.delete(file);
        }
    }

    /** Restores a single H2 database into a directory that MUST NOT exist. */
    public static Path restore(Path archive, Path newDestination) throws IOException {
        Path source = safePath(archive);
        String entryName = validateArchive(source);
        Path destination = safePath(newDestination);
        // createDirectory is intentionally exclusive, even for an existing empty directory.
        Files.createDirectory(destination);
        Path databaseFile = destination.resolve(entryName);
        try (var zip = new ZipFile(source.toFile())) {
            try (var in = zip.getInputStream(zip.getEntry(entryName));
                 var out = Files.newOutputStream(databaseFile, StandardOpenOption.CREATE_NEW)) {
                in.transferTo(out);
            }
            return databaseFile;
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(databaseFile);
            Files.deleteIfExists(destination);
            throw e;
        }
    }

    private static String validateArchive(Path archive) throws IOException {
        try (var zip = new ZipFile(archive.toFile())) {
            var entries = zip.entries();
            if (!entries.hasMoreElements()) throw new IOException("Empty backup");
            var entry = entries.nextElement();
            String name = entry.getName();
            if (entries.hasMoreElements() || entry.isDirectory() || !name.endsWith(".mv.db")
                    || name.contains("/") || name.contains("\\") || name.contains(":")
                    || name.equals(".mv.db"))
                throw new IOException("Expected one flat H2 .mv.db archive entry");
            return name;
        }
    }

    private static Path safePath(Path path) throws IOException {
        Path absolute = Objects.requireNonNull(path).toAbsolutePath().normalize();
        for (Path current = absolute; current != null; current = current.getParent()) {
            if (Files.isSymbolicLink(current) || (Files.exists(current, LinkOption.NOFOLLOW_LINKS)
                    && Files.readAttributes(current, java.nio.file.attribute.BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS).isOther()))
                throw new IOException("Links/reparse points are not allowed: " + current);
        }
        return absolute;
    }

    @Override public synchronized void close() {
        closed = true;
        if (scheduler != null) scheduler.shutdownNow();
    }
}
