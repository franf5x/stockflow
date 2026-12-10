package stockflow.monitoring;

import com.sun.net.httpserver.*;
import org.slf4j.*;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;

/** Mide solicitudes completas y emite eventos sin query strings, cookies ni cuerpos. */
public final class MonitoringHandler implements HttpHandler {
    private static final Logger LOG=LoggerFactory.getLogger(MonitoringHandler.class);
    private static final Set<String> ROUTES=Set.of("/","/registro","/login","/salir","/cargas","/inventario","/alertas","/reportes","/historial","/usuarios","/salud","/monitoreo","/metricas");
    private final HttpHandler delegate;private final Metrics metrics;
    public MonitoringHandler(HttpHandler delegate,Metrics metrics){this.delegate=delegate;this.metrics=metrics;}
    public void handle(HttpExchange x)throws IOException {
        long started=System.nanoTime();String requestId=UUID.randomUUID().toString();MDC.put("requestId",requestId);x.getResponseHeaders().set("X-Request-ID",requestId);
        try{delegate.handle(x);}finally{
            long elapsed=System.nanoTime()-started;int status=x.getResponseCode();if(status<0)status=500;metrics.record(status,elapsed);
            String route=x.getRequestURI().getPath();if(!ROUTES.contains(route))route="unknown";
            String method=Set.of("GET","POST").contains(x.getRequestMethod())?x.getRequestMethod():"OTHER";
            if(status>=500)LOG.error("event=http_request method={} route={} status={} duration_ms={}",method,route,status,elapsed/1_000_000);
            else if(status>=400)LOG.warn("event=http_request method={} route={} status={} duration_ms={}",method,route,status,elapsed/1_000_000);
            else LOG.info("event=http_request method={} route={} status={} duration_ms={}",method,route,status,elapsed/1_000_000);
            MDC.remove("requestId");
        }
    }
}
