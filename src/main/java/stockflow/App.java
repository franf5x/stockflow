package stockflow;
import stockflow.dao.*;
import stockflow.web.Controller;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.*;
/** Punto de entrada; construye dependencias y escucha solo en esta computadora. */
public final class App {
    private App() {}
    public static void main(String[] args)throws Exception {
        Files.createDirectories(Path.of("datos"));
        var database=new Database(System.getProperty("stockflow.db","jdbc:h2:./datos/stockflow"));database.initialize();
        int port=args.length==0?8080:Integer.parseInt(args[0]);
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),0);
        server.createContext("/",new Controller(new JdbcStoreDao(database)));server.start();
        org.slf4j.LoggerFactory.getLogger(App.class).info("Servidor local iniciado puerto={}",port);
        System.out.println("StockFlow APF3: http://127.0.0.1:"+port+" (Ctrl+C para detener)");
    }
}
