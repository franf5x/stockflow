package stockflow;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import stockflow.dao.*;
import stockflow.web.Controller;
import stockflow.monitoring.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.io.TempDir;

/** HTTP real contra H2 en disco, con datos ficticios aislados por caso. */
class HttpSecurityTest {
 @TempDir Path folder;
 HttpServer server;String base;HttpClient client;CookieManager cookies;Metrics metrics;
 final String email="owner@demo.local",password="Prueba123!";
 @BeforeEach void start()throws Exception{
  var db=new Database("jdbc:h2:"+folder.resolve("http").toAbsolutePath());db.initialize();metrics=new Metrics(db);
  server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.createContext("/",new MonitoringHandler(new Controller(new JdbcStoreDao(db),metrics),metrics));server.start();base="http://127.0.0.1:"+server.getAddress().getPort();
  cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);client=HttpClient.newBuilder().cookieHandler(cookies).build();
  assertEquals(303,post("/registro",Map.of("nombre","Bodega","identificacion","DEMO","direccion","Demo","contacto","Demo","correo",email,"clave",password)).statusCode());
 }
 @AfterEach void stop(){if(server!=null)server.stop(0);}
 HttpResponse<String> get(String path)throws Exception{return client.send(HttpRequest.newBuilder(URI.create(base+path)).GET().build(),HttpResponse.BodyHandlers.ofString());}
 HttpResponse<String> post(String path,Map<String,String> values)throws Exception{
  String body=values.entrySet().stream().map(e->URLEncoder.encode(e.getKey(),StandardCharsets.UTF_8)+"="+URLEncoder.encode(e.getValue(),StandardCharsets.UTF_8)).reduce((a,b)->a+"&"+b).orElse("");
  return client.send(HttpRequest.newBuilder(URI.create(base+path)).header("Content-Type","application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
 }
 void login()throws Exception{assertEquals(303,post("/login",Map.of("correo",email,"clave",password)).statusCode());}
 String token()throws Exception{var matcher=java.util.regex.Pattern.compile("name='csrf' value='([^']+)'").matcher(get("/").body());assertTrue(matcher.find());return matcher.group(1);}
 void load()throws Exception{login();for(String type:List.of("productos","ventas")){var result=post("/cargas",Map.of("csrf",token(),"tipo",type,"archivo",type+"-demo.csv","csv",Files.readString(Path.of(type+"-demo.csv"))));assertEquals(200,result.statusCode(),result.body());}}
 @Test void healthAndProtectedMonitoring()throws Exception{assertEquals(200,get("/salud").statusCode());assertEquals(303,get("/metricas").statusCode());login();assertEquals(200,get("/metricas").statusCode());assertTrue(get("/monitoreo").body().contains("DISPONIBLE"));}
 @Test void malformedDateReturnsValidationNotServerError()throws Exception{login();assertEquals(400,get("/reportes?desde=not-a-date").statusCode());}
 @Test void malformedCsvReturnsValidationNotServerError()throws Exception{login();assertEquals(400,post("/cargas",Map.of("csrf",token(),"tipo","productos","archivo","bad.csv","csv","codigo,nombre,categoria,costo,stock,minimo\nX,\"unclosed,Demo,1,1,1")).statusCode());}
 @Test void csrfCannotChangeInventory()throws Exception{load();assertEquals(400,post("/inventario",Map.of("csrf","wrong","codigo","P001","minimo","999")).statusCode());assertFalse(get("/inventario").body().contains(">999<"));}
 @Test void maliciousOriginRejected()throws Exception{login();var r=client.send(HttpRequest.newBuilder(URI.create(base+"/salir")).header("Origin","https://evil.example").POST(HttpRequest.BodyPublishers.ofString("csrf="+token())).build(),HttpResponse.BodyHandlers.ofString());assertEquals(400,r.statusCode());assertEquals(200,get("/inventario").statusCode());}
 @Test void cookieAndBrowserHeaders()throws Exception{var r=post("/login",Map.of("correo",email,"clave",password));String c=r.headers().firstValue("Set-Cookie").orElseThrow();assertTrue(c.contains("HttpOnly"));assertTrue(c.contains("SameSite=Strict"));var page=get("/");assertEquals("DENY",page.headers().firstValue("X-Frame-Options").orElseThrow());assertTrue(page.headers().firstValue("X-Request-ID").isPresent());}
 @Test void sqlInjectionCannotLogin()throws Exception{assertEquals(400,post("/login",Map.of("correo","x' OR '1'='1@demo.local","clave",password)).statusCode());assertEquals(303,get("/inventario").statusCode());}
 @Test void throttleSixthAttempt()throws Exception{for(int i=0;i<5;i++)assertEquals(400,post("/login",Map.of("correo",email,"clave","incorrecta")).statusCode());assertEquals(429,post("/login",Map.of("correo",email,"clave",password)).statusCode());}
 @Test void logoutInvalidatesSession()throws Exception{login();assertEquals(303,post("/salir",Map.of("csrf",token())).statusCode());assertEquals(303,get("/inventario").statusCode());}
 @Test void viewerCannotWriteOrMonitor()throws Exception{login();assertEquals(200,post("/usuarios",Map.of("csrf",token(),"correo","view@demo.local","clave",password,"rol","ASESOR")).statusCode());post("/salir",Map.of("csrf",token()));assertEquals(303,post("/login",Map.of("correo","view@demo.local","clave",password)).statusCode());assertEquals(400,post("/inventario",Map.of("csrf",token(),"codigo","P001","minimo","50")).statusCode());assertEquals(403,get("/monitoreo").statusCode());}
 @Test void duplicateAndRollbackKeepTotals()throws Exception{load();assertEquals(400,post("/cargas",Map.of("csrf",token(),"tipo","ventas","archivo","dup.csv","csv",Files.readString(Path.of("ventas-demo.csv")))).statusCode());assertEquals(400,post("/cargas",Map.of("csrf",token(),"tipo","ventas","archivo","error.csv","csv",Files.readString(Path.of("ventas-error.csv")))).statusCode());assertTrue(get("/reportes?exportar=csv").body().contains("34.00"));}
 @Test void storedHtmlEscaped()throws Exception{login();String csv="codigo,nombre,categoria,costo,stock,minimo\nX,<script>alert(1)</script>,Demo,1,2,1";assertEquals(200,post("/cargas",Map.of("csrf",token(),"tipo","productos","archivo","x.csv","csv",csv)).statusCode());String html=get("/inventario").body();assertTrue(html.contains("&lt;script&gt;"));assertFalse(html.contains("<script>alert(1)</script>"));}
 @Test void smokeRoutesAndChart()throws Exception{load();for(String path:List.of("/","/inventario","/alertas","/reportes","/historial","/usuarios","/cargas","/monitoreo"))assertEquals(200,get(path).statusCode(),path);assertTrue(get("/reportes").body().contains("<svg"));}
 @Test void diskHttp10000Sales()throws Exception{login();assertEquals(200,post("/cargas",Map.of("csrf",token(),"tipo","productos","archivo","p.csv","csv",Files.readString(Path.of("productos-demo.csv")))).statusCode());var csv=new StringBuilder("venta,fecha,producto,cantidad,precio\n");for(int i=0;i<10000;i++)csv.append("PERF").append(i).append(",2026-09-01,P001,1,1.00\n");long begin=System.nanoTime();var r=post("/cargas",Map.of("csrf",token(),"tipo","ventas","archivo","10000.csv","csv",csv.toString()));double seconds=(System.nanoTime()-begin)/1e9;assertEquals(200,r.statusCode());begin=System.nanoTime();assertEquals(200,get("/reportes").statusCode());double query=(System.nanoTime()-begin)/1e9;System.out.printf(Locale.ROOT,"PERF_HTTP_H2_DISK import_10000=%.3f s; report_html=%.3f s%n",seconds,query);assertTrue(seconds<30,"Importación excede 30s en esta ejecución");assertTrue(query<3,"Consulta excede 3s en esta ejecución");}
}
