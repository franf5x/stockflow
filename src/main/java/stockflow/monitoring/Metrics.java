package stockflow.monitoring;

import stockflow.dao.Database;
import java.util.Locale;
import java.util.concurrent.atomic.LongAccumulator;
import java.util.concurrent.atomic.LongAdder;
import static stockflow.web.Views.e;

/** Contadores del proceso; se reinician al reiniciar la aplicación. No contienen datos del negocio. */
public final class Metrics {
    private final Database database;
    private final long started=System.nanoTime();
    private final LongAdder requests=new LongAdder(), clientErrors=new LongAdder(), serverErrors=new LongAdder(), nanos=new LongAdder();
    private final LongAccumulator maximum=new LongAccumulator(Long::max,0);
    public Metrics(Database database){this.database=database;}
    public void record(int status,long elapsed){requests.increment();nanos.add(elapsed);maximum.accumulate(elapsed);if(status>=500)serverErrors.increment();else if(status>=400)clientErrors.increment();}
    public boolean healthy(){try(var c=database.open();var s=c.createStatement();var r=s.executeQuery("SELECT 1")){return r.next()&&r.getInt(1)==1;}catch(Exception ex){return false;}}
    public long requests(){return requests.sum();}
    public long serverErrors(){return serverErrors.sum();}
    public String json(){
        long count=requests();long heap=Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory();
        return String.format(Locale.ROOT,"{\"requests\":%d,\"errors4xx\":%d,\"errors5xx\":%d,\"averageMs\":%.3f,\"maxMs\":%.3f,\"uptimeSeconds\":%d,\"heapBytes\":%d,\"database\":\"%s\"}",count,clientErrors.sum(),serverErrors.sum(),count==0?0:nanos.sum()/1e6/count,maximum.get()/1e6,(System.nanoTime()-started)/1_000_000_000,heap,healthy()?"UP":"DOWN");
    }
    public String html(){
        long count=requests();
        return "<p>Salud de la base: <strong>"+(healthy()?"DISPONIBLE":"NO DISPONIBLE")+"</strong></p><p>Los contadores se reinician con el servidor.</p><table><thead><tr><th>Métrica</th><th>Valor</th></tr></thead><tbody>"
            +row("Solicitudes atendidas",count)+row("Respuestas 4xx",clientErrors.sum())+row("Errores del servidor 5xx",serverErrors.sum())
            +row("Tiempo medio",String.format(Locale.ROOT,"%.2f ms",count==0?0:nanos.sum()/1e6/count))+row("Tiempo máximo",String.format(Locale.ROOT,"%.2f ms",maximum.get()/1e6))
            +row("Tiempo activo",(System.nanoTime()-started)/1_000_000_000+" s")+row("Memoria utilizada",(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())/1048576+" MiB")
            +"</tbody></table><p>Objetivos: consultas menores a 3 s; importaciones menores a 30 s; revisar cualquier error 5xx. La media incluye todas las rutas.</p><p><a href='/monitoreo'>Actualizar</a> · <a href='/metricas'>Consultar métricas JSON</a></p>";
    }
    private static String row(String label,Object value){return "<tr><td>"+e(label)+"</td><td>"+e(value)+"</td></tr>";}
}
