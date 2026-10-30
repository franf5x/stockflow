package stockflow;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import stockflow.dao.ReportDao;
import stockflow.service.ReportService;
import java.time.LocalDate;
import java.util.*;
/** Prueba de servicio sin H2: demuestra inversión de dependencias y sustitución. */
class ReportServiceTest {
    @Test void consultaUsaContratoSinBaseReal()throws Exception {
        ReportDao fake=new ReportDao(){
            public List<Map<String,String>> report(long n,LocalDate f,LocalDate t,String c,String p){return List.of(new LinkedHashMap<>(Map.of("VENTAS","10.00","VALOR_INVENTARIO","6.00","UNIDADES","2","STOCK","2","MINIMO","3")));}
            public long transactions(long n,LocalDate f,LocalDate t,String c,String p){return 1;}
        };
        var r=new ReportService(fake).query(1,Map.of());assertEquals(2,r.units());assertEquals(1,r.critical());assertEquals(1,r.transactions());
    }
}
