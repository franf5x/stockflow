package stockflow;
import stockflow.dao.*;
import stockflow.web.Controller;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.*;
import stockflow.monitoring.*;
import stockflow.maintenance.MaintenanceService;
import java.util.concurrent.*;
/** Punto de entrada; construye dependencias y escucha solo en esta computadora. */
public final class App {
    private App() {}
    public static void main(String[] args)throws Exception {
        Files.createDirectories(Path.of("datos"));
        var database=new Database(System.getProperty("stockflow.db","jdbc:h2:./datos/stockflow"));database.initialize();
        int port=args.length==0?8080:Integer.parseInt(args[0]);
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),0);
        var metrics=new Metrics(database);
        var maintenance=new MaintenanceService(database,Path.of(System.getProperty("stockflow.backup.dir","respaldos")));
        var workers=new ThreadPoolExecutor(4,4,0L,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(32),new ThreadPoolExecutor.CallerRunsPolicy());
        server.setExecutor(workers);
        server.createContext("/",new MonitoringHandler(new Controller(new JdbcStoreDao(database),metrics),metrics));
        maintenance.start();server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(()->{server.stop(1);maintenance.close();workers.shutdown();},"stockflow-stop"));
        org.slf4j.LoggerFactory.getLogger(App.class).info("event=server_started version=1.0.0 host=127.0.0.1 port={}",port);
        System.out.println("StockFlow 1.0.0: http://127.0.0.1:"+port+" (Ctrl+C para detener)");
    }
}
