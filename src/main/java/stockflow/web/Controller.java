package stockflow.web;
import com.sun.net.httpserver.*;
import stockflow.dao.JdbcStoreDao;
import stockflow.model.User;
import stockflow.security.Sessions;
import stockflow.security.LoginThrottle;
import stockflow.service.*;
import stockflow.export.*;
import stockflow.monitoring.Metrics;
import java.util.*;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.slf4j.*;
import static stockflow.web.Views.*;
import static stockflow.service.AccountService.required;
/** Controlador MVC: recibe HTTP, verifica sesión y coordina servicios/vistas. */
public final class Controller implements HttpHandler {
    private static final Logger LOG=LoggerFactory.getLogger(Controller.class);
    private final JdbcStoreDao dao;
    private final ImportService importer;
    private final ReportService reports;
    private final AccountService accounts;
    private final Metrics metrics;
    private final Sessions sessions=new Sessions();
    private final LoginThrottle loginThrottle=new LoginThrottle();
    private final Map<String,ReportExporter> exporters=Map.of("csv",new CsvExporter(),"xlsx",new ExcelExporter(),"1",new CsvExporter());
    public Controller(JdbcStoreDao dao){this(dao,null);}
    public Controller(JdbcStoreDao dao,Metrics metrics){this.dao=dao;this.metrics=metrics;importer=new ImportService(dao);reports=new ReportService(dao);accounts=new AccountService(dao);}
    public void handle(HttpExchange x){User u=null;String sid=cookie(x);String csrfToken="";try {
        String path=x.getRequestURI().getPath();boolean post=x.getRequestMethod().equals("POST");
        if(!post&&!x.getRequestMethod().equals("GET")){send(x,405,"text/plain","Método no permitido");return;}
        String host=x.getRequestHeaders().getFirst("Host");
        if(host==null||!host.matches("(127\\.0\\.0\\.1|localhost)(:[0-9]+)?")){send(x,403,"text/plain","Host no autorizado");return;}
        if(!post&&path.equals("/salud")){boolean ok=metrics!=null&&metrics.healthy();send(x,ok?200:503,"application/json",ok?"{\"status\":\"UP\"}":"{\"status\":\"DOWN\"}");return;}
        byte[] bytes=post?x.getRequestBody().readNBytes(8_000_001):new byte[0];if(bytes.length>8_000_000)throw new IllegalArgumentException("Máximo 8 MB por solicitud.");
        var m=params(post?new String(bytes,StandardCharsets.UTF_8):x.getRequestURI().getRawQuery());Long id=sessions.find(sid);u=id==null?null:dao.user(id);csrfToken=Objects.toString(sessions.csrf(sid),"");
        if(post){String origin=x.getRequestHeaders().getFirst("Origin");if(origin!=null&&!origin.equals("http://"+host))throw new IllegalArgumentException("Origen no autorizado.");}
        if(path.equals("/registro")){if(post){accounts.register(m);redirect(x,"/login");return;}send(x,200,"text/html",page("Registrar negocio",register(),null,""));return;}
        if(path.equals("/login")){if(post){String key=m.getOrDefault("correo","").trim().toLowerCase(Locale.ROOT);if(!loginThrottle.tryAcquire(key)){x.getResponseHeaders().set("Retry-After","300");send(x,429,"text/html",page("Espere unos minutos","<p>Se alcanzó el límite de intentos. Vuelva a intentar en cinco minutos.</p>",null,""));return;}long userId=accounts.login(m);sessions.remove(sid);sid=sessions.create(userId);x.getResponseHeaders().add("Set-Cookie","sid="+sid+"; HttpOnly; SameSite=Strict; Path=/; Max-Age=1800");redirect(x,"/");return;}send(x,200,"text/html",page("Ingresar",login(),null,""));return;}
        if(u==null){redirect(x,"/login");return;}
        if(post&&!sessions.validCsrf(sid,m.get("csrf")))throw new IllegalArgumentException("Formulario vencido. Recargue la página.");
        if(path.equals("/salir")&&post){sessions.remove(sid);x.getResponseHeaders().add("Set-Cookie","sid=; HttpOnly; SameSite=Strict; Path=/; Max-Age=0");redirect(x,"/login");return;}
        if(post&&!u.canWrite())throw new IllegalArgumentException("El asesor tiene acceso de solo lectura.");
        String title,content;
        switch(path){
            case "/monitoreo", "/metricas" -> {if(!u.owner()){send(x,403,"text/plain","Solo el propietario consulta el monitoreo.");return;}if(post){send(x,405,"text/plain","Solo GET");return;}if(path.equals("/metricas")){send(x,200,"application/json",metrics.json());return;}title="Monitoreo del sistema";content=metrics.html();}
            case "/cargas" -> {title="Cargar datos";String message="";if(post){int count=importer.load(u,required(m,"tipo"),m.getOrDefault("archivo","contenido-manual.csv"),required(m,"csv"));message="<p class='note'>Carga procesada: "+count+" registros.</p>";}content=message+load(csrfToken);}
            case "/inventario" -> {title="Inventario";if(post)dao.minimum(u.negocio(),required(m,"codigo"),ImportService.number(required(m,"minimo"),"minimo"));content=(post?"<p class='note'>Stock mínimo actualizado.</p>":"")+inventory(dao.inventory(u.negocio()),u,csrfToken,m.getOrDefault("orden","codigo"));}
            case "/alertas" -> {title="Alertas de reposición";var rows=dao.inventory(u.negocio()).stream().filter(r->StockPolicy.critical(Integer.parseInt(r.get("STOCK")),Integer.parseInt(r.get("MINIMO")))).toList();content="<p>Stock menor o igual al mínimo. El propietario decide qué reponer.</p>"+table(rows);}
            case "/historial" -> {title="Historial de cargas";content=table(dao.history(u.negocio()));}
            case "/usuarios" -> {if(!u.owner())throw new IllegalArgumentException("Solo el propietario administra usuarios.");title="Usuarios";if(post)accounts.change(u,m);content=users(dao.users(u.negocio()),csrfToken);}
            case "/", "/reportes" -> {title=path.equals("/")?"Dashboard":"Reportes";var result=reports.query(u.negocio(),m);
                if(m.containsKey("exportar")){var exporter=exporters.get(m.get("exportar"));if(exporter==null)throw new IllegalArgumentException("Formato inválido.");x.getResponseHeaders().set("Content-Disposition","attachment; filename="+exporter.filename());send(x,200,exporter.contentType(),exporter.export(result));return;}
                content=report(result,m);
            }
            default -> {send(x,404,"text/plain","Página no encontrada");return;}
        }
        send(x,200,"text/html",page(title,content,u,csrfToken));
    }catch(Exception ex){boolean validation=ex instanceof IllegalArgumentException || ex instanceof java.sql.SQLException sql && sql.getSQLState()!=null && sql.getSQLState().startsWith("23");if(validation)LOG.warn("event=request_rejected exception={}",ex.getClass().getSimpleName());else LOG.error("event=request_failed exception={}",ex.getClass().getSimpleName());try{String msg=validation?(ex instanceof java.sql.SQLException?"Operación rechazada: revise duplicados y longitudes.":Objects.toString(ex.getMessage(),"Error de validación")):"Error interno. Revise el identificador de solicitud en el registro técnico.";send(x,validation?400:500,"text/html",page("Revisar datos","<p class='error'>"+e(msg)+"</p><a href='/'>Volver al inicio</a>",u,csrfToken));}catch(Exception ignored){x.close();}}}
    private static String cookie(HttpExchange x){String c=x.getRequestHeaders().getFirst("Cookie");if(c!=null)for(String s:c.split(";"))if(s.trim().startsWith("sid=")){String value=s.trim().substring(4);return value.startsWith("\"")&&value.endsWith("\"")&&value.length()>1?value.substring(1,value.length()-1):value;}return "";}
    private static Map<String,String> params(String s){var m=new HashMap<String,String>();if(s!=null)for(String part:s.split("&")){var a=part.split("=",2);m.put(URLDecoder.decode(a[0],StandardCharsets.UTF_8),a.length>1?URLDecoder.decode(a[1],StandardCharsets.UTF_8):"");}return m;}
    private static void redirect(HttpExchange x,String dest)throws Exception{x.getResponseHeaders().set("Location",dest);x.sendResponseHeaders(303,-1);x.close();}
    private static void send(HttpExchange x,int status,String type,String text)throws Exception {send(x,status,type+(type.startsWith("text/")?"; charset=utf-8":""),text.getBytes(StandardCharsets.UTF_8));}
    private static void send(HttpExchange x,int status,String type,byte[] bytes)throws Exception {
        x.getResponseHeaders().set("Content-Type",type);x.getResponseHeaders().set("X-Content-Type-Options","nosniff");x.getResponseHeaders().set("Cache-Control","no-store");x.getResponseHeaders().set("X-Frame-Options","DENY");x.sendResponseHeaders(status,bytes.length);x.getResponseBody().write(bytes);x.close();
    }
}
