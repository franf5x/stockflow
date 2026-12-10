package stockflow.maintenance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import stockflow.dao.Database;
import java.nio.file.*;
import java.util.UUID;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class MaintenanceServiceTest {
    @TempDir Path temp;
    Database database() throws Exception {
        Database db = new Database("jdbc:h2:" + temp.resolve("source").toAbsolutePath());
        try (var c = db.open(); var s = c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS sample(id INT PRIMARY KEY, name VARCHAR)");
            s.execute("MERGE INTO sample VALUES(1, 'confidential row')");
        }
        return db;
    }

    @Test void onlineBackupRestoresActualCommittedRowsOnDisk() throws Exception {
        Database db = database();
        Path archive;
        // Leave a live connection open while the backup runs.
        try (var live = db.open(); var service = new MaintenanceService(db, temp.resolve("backups'quoted"))) {
            live.setAutoCommit(false);
            try (var s = live.createStatement()) { s.execute("INSERT INTO sample VALUES(2, 'uncommitted')"); }
            archive = service.backupNow();
            live.rollback();
        }
        Path restored = MaintenanceService.restore(archive, temp.resolve("restored"));
        assertTrue(Files.size(restored) > 0);
        String base = restored.toString().replaceFirst("\\.mv\\.db$", "");
        Database copy = new Database("jdbc:h2:" + base + ";IFEXISTS=TRUE");
        try (var c = copy.open(); var s = c.createStatement(); var r = s.executeQuery("SELECT * FROM sample ORDER BY id")) {
            assertTrue(r.next()); assertEquals(1, r.getInt("id"));
            assertEquals("confidential row", r.getString("name")); assertFalse(r.next());
        }
        assertThrows(FileAlreadyExistsException.class, () -> MaintenanceService.restore(archive, temp.resolve("restored")));
        assertThrows(FileAlreadyExistsException.class, () -> MaintenanceService.restore(archive, temp));
    }

    @Test void retentionOnlyRemovesOwnedFilesInBackupDirectory() throws Exception {
        Path root = Files.createDirectory(temp.resolve("backups"));
        Path unrelated = Files.writeString(root.resolve("important.zip"), "keep");
        Path outside = Files.writeString(temp.resolve("stockflow-1000000000000-" + UUID.randomUUID() + ".zip"), "keep");
        Path nested = Files.createDirectory(root.resolve("nested"));
        Path nestedFile = Files.writeString(nested.resolve(outside.getFileName()), "keep");
        Path oldest = null;
        for (int i = 0; i < 10; i++) {
            Path file = Files.writeString(root.resolve("stockflow-" + (1000000000000L + i) + "-" + UUID.randomUUID() + ".zip"), "test");
            if (i == 0) oldest = file;
        }
        MaintenanceService.retainBackups(root);
        assertFalse(Files.exists(oldest));
        try (var files = Files.list(root)) { assertEquals(7, files.filter(p -> p.getFileName().toString().startsWith("stockflow-")).count()); }
        assertTrue(Files.exists(unrelated)); assertTrue(Files.exists(outside)); assertTrue(Files.exists(nestedFile));
    }

    @Test void rejectsTraversalAndMultipleEntriesWithoutCreatingDestination() throws Exception {
        for (String name : new String[]{"../escape.mv.db", "dir/data.mv.db", "C:escape.mv.db"}) {
            Path zip = temp.resolve(UUID.randomUUID() + ".zip");
            try (var out = new ZipOutputStream(Files.newOutputStream(zip))) {
                out.putNextEntry(new ZipEntry(name)); out.write(1); out.closeEntry();
            }
            assertThrows(java.io.IOException.class, () -> MaintenanceService.restore(zip, temp.resolve("new")));
            assertFalse(Files.exists(temp.resolve("new")));
        }
        Path zip = temp.resolve("multiple.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (String name : new String[]{"a.mv.db", "b.mv.db"}) { out.putNextEntry(new ZipEntry(name)); out.write(1); out.closeEntry(); }
        }
        assertThrows(java.io.IOException.class, () -> MaintenanceService.restore(zip, temp.resolve("new")));
    }

    @Test @ResourceLock("stockflow.backup.seconds")
    void schedulerDelaysFirstBackupAndCloses() throws Exception {
        String previous = System.getProperty("stockflow.backup.seconds");
        System.setProperty("stockflow.backup.seconds", "1");
        Path root = temp.resolve("scheduled");
        try (var service = new MaintenanceService(database(), root)) {
            service.start(); service.start();
            try (var files = Files.list(root)) { assertEquals(0, files.count()); }
            long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
            boolean found = false;
            while (System.nanoTime() < deadline) {
                try (var files = Files.list(root)) { found = files.anyMatch(p -> p.toString().endsWith(".zip")); }
                if (found) break;
                Thread.sleep(50);
            }
            assertTrue(found, "scheduled backup should complete");
            service.close();
            assertThrows(IllegalStateException.class, service::backupNow);
            assertThrows(IllegalStateException.class, service::start);
        } finally {
            if (previous == null) System.clearProperty("stockflow.backup.seconds");
            else System.setProperty("stockflow.backup.seconds", previous);
        }
    }

    @Test @ResourceLock("stockflow.backup.seconds")
    void invalidIntervalRejectedAndFailedBackupLeavesNoArchive() throws Exception {
        String previous = System.getProperty("stockflow.backup.seconds");
        Path root = temp.resolve("failed");
        try (var service = new MaintenanceService(new Database("jdbc:h2:" + temp.resolve("missing") + ";IFEXISTS=TRUE"), root)) {
            System.setProperty("stockflow.backup.seconds", "0");
            assertThrows(IllegalArgumentException.class, service::start);
            assertThrows(java.sql.SQLException.class, service::backupNow);
            try (var files = Files.list(root)) { assertEquals(0, files.count()); }
        } finally {
            if (previous == null) System.clearProperty("stockflow.backup.seconds"); else System.setProperty("stockflow.backup.seconds", previous);
        }
    }
}
