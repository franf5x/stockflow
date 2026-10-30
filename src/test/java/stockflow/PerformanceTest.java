package stockflow;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import stockflow.dao.*;
import stockflow.service.*;
import java.util.*;
/** Medición local orientativa; no es una prueba de carga concurrente ni de producción. */
class PerformanceTest {
    @Test void diezMilVentas()throws Exception {
        var db=new Database("jdbc:h2:mem:perf"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1");db.initialize();var dao=new JdbcStoreDao(db);
        long id=dao.register(Map.of("nombre","Rendimiento","identificacion","PERF","direccion","Demo","contacto","Demo","correo","perf@demo.local"),"no-login-test");var u=dao.user(id);var service=new ImportService(dao);
        service.load(u,"productos","p.csv","codigo,nombre,categoria,costo,stock,minimo\nP001,Arroz,Abarrotes,3,20,5");
        var csv=new StringBuilder("venta,fecha,producto,cantidad,precio\n");for(int i=0;i<10000;i++)csv.append("V").append(i).append(",2026-09-01,P001,1,4.50\n");
        long start=System.nanoTime();assertEquals(10000,service.load(u,"ventas","10k.csv",csv.toString()));double importSeconds=(System.nanoTime()-start)/1e9;
        start=System.nanoTime();var r=new ReportService(dao).query(u.negocio(),Map.of());double querySeconds=(System.nanoTime()-start)/1e9;
        assertEquals(10000,r.transactions());assertEquals(10000,r.units());
        System.out.printf(Locale.ROOT,"PERF_LOCAL_H2_MEM import_10000=%.3f s; consulta=%.3f s%n",importSeconds,querySeconds);
        assertTrue(importSeconds<30,"Objetivo local de importación");assertTrue(querySeconds<3,"Objetivo local de consulta");
    }
}
