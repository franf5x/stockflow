package stockflow;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import stockflow.dao.*;
import stockflow.model.User;
import stockflow.service.ReportService;
import stockflow.web.Views;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

class ReportHistoryAndInventoryTest {
    private static final LocalDate FROM=LocalDate.of(2026,1,1), TO=LocalDate.of(2026,1,3);

    private User register(JdbcStoreDao dao,String email)throws Exception {
        long id=dao.register(Map.of("nombre","Test","identificacion","1","direccion","Local","contacto","Local","correo",email),"unused-test-password");
        return dao.user(id);
    }

    @Test void dailyHistoryFiltersDatesCategoryProductAndBusiness()throws Exception {
        var db=new Database("jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1");db.initialize();
        var dao=new JdbcStoreDao(db);
        User owner=register(dao,"one@test.local"),other=register(dao,"two@test.local");
        var products=List.of(List.of("A","Alpha","Food","2","10","1"),List.of("B","Beta","Other","3","0","1"));
        for(User u:List.of(owner,other))dao.importRows(u,"productos","products.csv","products",products);
        dao.importRows(owner,"ventas","sales.csv","sales",List.of(
            List.of("V0","2025-12-31","A","9","2"),
            List.of("V1","2026-01-01","A","2","2"),
            List.of("V1","2026-01-01","B","3","3"),
            List.of("V2","2026-01-03","A","1","2"),
            List.of("V3","2026-01-04","A","9","2")));
        dao.importRows(other,"ventas","other.csv","other",List.of(List.of("V1","2026-01-01","A","99","2")));
        var all=dao.dailySales(owner.negocio(),FROM,TO,"","");
        assertEquals(List.of("2026-01-01","2026-01-03"),all.stream().map(r->r.get("FECHA")).toList());
        assertEquals(0,new BigDecimal("13").compareTo(new BigDecimal(all.get(0).get("VENTAS"))));
        assertEquals("1",all.get(0).get("TRANSACCIONES"));
        var service=new ReportService(dao);
        for(var filter:List.of(Map.of("categoria","Food"),Map.of("producto","A"),Map.of("categoria","Food","producto","A"))){
            var params=new HashMap<>(filter);params.put("desde",FROM.toString());params.put("hasta",TO.toString());
            var result=service.query(owner.negocio(),params);
            assertEquals(3,result.units());assertEquals(2,result.dailySales().size());
            assertEquals(0,result.sales().compareTo(result.dailySales().stream().map(r->new BigDecimal(r.get("VENTAS"))).reduce(BigDecimal.ZERO,BigDecimal::add)));
            assertEquals("0.30",result.rows().get(0).get("UNIDADES_VENDIDAS / STOCK_ACTUAL"));
        }
        assertTrue(dao.dailySales(owner.negocio(),FROM,TO,"Food","B").isEmpty());
        assertEquals(1,dao.dailySales(owner.negocio(),FROM,FROM,"","").size());
    }

    @Test void snapshotIndicatorHandlesZeroAndDoesNotMutateDaoRows()throws Exception {
        var original=Map.of("VENTAS","4","VALOR_INVENTARIO","0","UNIDADES","2","STOCK","0","MINIMO","1");
        ReportDao fake=new ReportDao(){
            public List<Map<String,String>> report(long n,LocalDate f,LocalDate t,String c,String p){return List.of(original);}
            public long transactions(long n,LocalDate f,LocalDate t,String c,String p){return 1;}
        };
        var result=new ReportService(fake).query(1,Map.of("desde",FROM.toString(),"hasta",TO.toString()));
        assertEquals("N/D (stock cero)",result.rows().get(0).get("UNIDADES_VENDIDAS / STOCK_ACTUAL"));
        assertFalse(original.containsKey("ALERTA"));assertTrue(result.dailySales().isEmpty());
        String html=Views.report(result,Map.of());
        assertTrue(html.contains("inventario promedio"));assertTrue(html.contains("Sin historial diario"));
    }

    private Map<String,String> product(String code,String stock,String cost){
        var row=new LinkedHashMap<String,String>();row.put("CODIGO",code);row.put("STOCK",stock);row.put("COSTO",cost);return row;
    }

    @Test void inventorySortIsNumericDeterministicAndDoesNotMutateInput(){
        var rows=List.of(product("A","10","2.50"),product("B","2","10.00"),product("C","2","1.00"));
        var reader=new User(1,1,"ASESOR");
        String ascending=Views.inventory(rows,reader,"","stock");
        assertTrue(ascending.indexOf("<td>B</td>")<ascending.indexOf("<td>C</td>"));
        assertTrue(ascending.indexOf("<td>C</td>")<ascending.indexOf("<td>A</td>"));
        String descending=Views.inventory(rows,reader,"","costo_desc");
        assertTrue(descending.indexOf("<td>B</td>")<descending.indexOf("<td>A</td>"));
        assertTrue(descending.contains("value='costo_desc' selected"));
        assertFalse(descending.contains("Guardar mínimo"));
        assertEquals("A",rows.get(0).get("CODIGO"));
        assertEquals(Views.inventory(rows,reader,""),Views.inventory(rows,reader,"","<script>"));
    }

    @Test void chartSupportsSingleZeroValueDayAndEscapesUserLabels(){
        var daily=List.of(Map.of("FECHA",FROM.toString(),"VENTAS","0.00","UNIDADES","1","TRANSACCIONES","1"));
        var result=new ReportService.Result(FROM,FROM,List.of(Map.of("NOMBRE","<script>bad</script>")),BigDecimal.ZERO,1,1,BigDecimal.ZERO,0,0,daily);
        String html=Views.report(result,Map.of("categoria","'><script>bad</script>"));
        assertTrue(html.contains("<svg"));assertTrue(html.contains("2026-01-01: 0.00 PEN"));
        assertTrue(html.contains("Ver valores diarios exactos"));
        assertFalse(html.contains("NaN"));assertFalse(html.contains("Infinity"));
        assertFalse(html.contains("<script>"));assertTrue(html.contains("&lt;script&gt;"));
        var legacy=new ReportService.Result(FROM,TO,List.of(),BigDecimal.ZERO,0,0,BigDecimal.ZERO,0,0);
        assertTrue(legacy.dailySales().isEmpty());
    }

    @Test void monitoringLinkIsOwnerOnlyAndPageShowsFinalVersion(){
        assertTrue(Views.page("Test","",new User(1,1,"PROPIETARIO"),"").contains("href='/monitoreo'"));
        for(String role:List.of("ENCARGADO","ASESOR"))assertFalse(Views.page("Test","",new User(1,1,role),"").contains("href='/monitoreo'"));
        String anonymous=Views.page("Test","",null,"");
        assertFalse(anonymous.contains("href='/monitoreo'"));
        assertTrue(anonymous.contains("<footer>Proyecto final · 1.0.0"));
        assertFalse(anonymous.contains("Avance 03"));
    }
}
