package stockflow.maintenance;

import java.nio.file.Path;
import stockflow.dao.Database;

/** Command line only. Exceptions intentionally produce a nonzero process exit. */
public final class MaintenanceCli {
    private MaintenanceCli() { }
    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException(
            "backup <existing JDBC H2 URL> <backup directory> | restore <zip> <NEW directory>");
        switch (args[0]) {
            case "backup" -> {
                if (!args[1].startsWith("jdbc:h2:")) throw new IllegalArgumentException("H2 URL required");
                // Never silently create an empty database when an operator mistypes a path.
                try (var service = new MaintenanceService(new Database(args[1] + ";IFEXISTS=TRUE"), Path.of(args[2]))) {
                    System.out.println(service.backupNow());
                }
            }
            case "restore" -> System.out.println(MaintenanceService.restore(Path.of(args[1]), Path.of(args[2])));
            default -> throw new IllegalArgumentException("Unknown maintenance command");
        }
    }
}
