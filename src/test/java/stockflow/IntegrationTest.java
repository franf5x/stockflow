package stockflow;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import stockflow.dao.*;
import stockflow.service.*;
import stockflow.model.User;
import stockflow.security.Passwords;
import stockflow.export.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.ByteArrayInputStream;
import java.util.*;
import java.math.BigDecimal;
/** Pruebas de regresión e integración; no se atribuyen retroactivamente a TDD. */
class IntegrationTest {
    JdbcStoreDao dao;ImportService importer;ReportService reports;User owner;
    final String products="codigo,nombre,categoria,costo,stock,minimo\nP001,Arroz,Abarrotes,3,20,5\nP002,Leche,Lacteos,4,3,5\nP003,Aceite,Abarrotes,7,0,4\nP004,Galletas,Snacks,1,12,3";
    final String sales="venta,fecha,producto,cantidad,precio\nV001,2026-09-01,P001,2,4.50\nV001,2026-09-01,P002,1,5.50\nV002,2026-09-02,P001,3,4.50\nV003,2026-09-03,P004,4,1.50";
    @BeforeEach void setup()throws Exception {
        var db=new Database("jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1");db.initialize();dao=new JdbcStoreDao(db);importer=new ImportService(dao);reports=new ReportService(dao);
        long id=dao.register(Map.of("nombre","Prueba","identificacion","DEMO","direccion","Demo","contacto","Demo","correo","owner@demo.local"),Passwords.hash("Prueba123!"));owner=dao.user(id);
    }
    void load()throws Exception{importer.load(owner,"productos","productos.csv",products);importer.load(owner,"ventas","ventas.csv",sales);}
    @Test void indicadoresExactos()throws Exception{load();var r=reports.query(owner.negocio(),Map.of());assertEquals(0,new BigDecimal("34.00").compareTo(r.sales()));assertEquals(10,r.units());assertEquals(3,r.transactions());assertEquals(2,r.critical());assertEquals(1,r.idle());assertEquals(0,new BigDecimal("84.00").compareTo(r.value()));}
    @Test void duplicadoRegistraRechazo()throws Exception{load();assertThrows(Exception.class,()->importer.load(owner,"ventas","repetido.csv",sales));assertEquals("RECHAZADA",dao.history(owner.negocio()).get(0).get("ESTADO"));assertEquals("repetido.csv",dao.history(owner.negocio()).get(0).get("ARCHIVO"));}
    @Test void rollbackNoDejaVentaParcial()throws Exception{load();String bad="venta,fecha,producto,cantidad,precio\nV004,2026-09-04,P001,2,4.50\nV005,2026-09-04,NOEXISTE,1,2.00";assertThrows(Exception.class,()->importer.load(owner,"ventas","error.csv",bad));assertEquals(3,reports.query(owner.negocio(),Map.of()).transactions());}
    @Test void errorDeCabeceraSeConserva()throws Exception{assertThrows(Exception.class,()->importer.load(owner,"productos","mal.csv","a,b\n1,2"));assertEquals("RECHAZADA",dao.history(owner.negocio()).get(0).get("ESTADO"));}
    @Test void errorIndicaColumna() {var ex=assertThrows(Exception.class,()->ImportService.parse("productos",products.replace("3,20,5","3,-1,5")));assertTrue(ex.getMessage().contains("columna stock"));}
    @Test void fechaFuturaSeRechaza(){assertThrows(Exception.class,()->ImportService.parse("ventas",sales.replace("2026-09-01","2099-01-01")));}
    @Test void camposConComaSonValidos()throws Exception{var r=ImportService.parse("productos",products.replace("Arroz","\"Arroz, extra\""));assertEquals("Arroz, extra",r.get(0).get(1));}
    @Test void duplicadosInternosSeRechazan(){assertThrows(Exception.class,()->ImportService.parse("productos",products+"\nP001,Otro,Abarrotes,1,1,1"));}
    @Test void negocioAislado()throws Exception{load();long id=dao.register(Map.of("nombre","Otro","identificacion","2","direccion","Demo","contacto","Demo","correo","other@demo.local"),Passwords.hash("Prueba123!"));assertTrue(dao.inventory(dao.user(id).negocio()).isEmpty());}
    @Test void asesorNoCarga()throws Exception{assertThrows(Exception.class,()->importer.load(new User(owner.id(),owner.negocio(),"ASESOR"),"productos","p.csv",products));}
    @Test void rolesYDesactivacion()throws Exception{var s=new AccountService(dao);s.change(owner,new HashMap<>(Map.of("correo","a@demo.local","clave","Prueba123!","rol","ASESOR")));long id=Long.parseLong(dao.users(owner.negocio()).get(1).get("ID"));s.change(owner,Map.of("id",""+id,"rol","ENCARGADO","activo","true"));assertEquals("ENCARGADO",dao.user(id).rol());s.change(owner,Map.of("id",""+id,"rol","ASESOR","activo","false"));assertNull(dao.user(id));assertThrows(Exception.class,()->s.login(Map.of("correo","a@demo.local","clave","Prueba123!")));}
    @Test void claveNoEsTextoPlano()throws Exception{String h=Passwords.hash("Prueba123!");assertNotEquals("Prueba123!",h);assertTrue(Passwords.verify("Prueba123!",h));assertFalse(Passwords.verify("OtraClave",h));}
    @Test void filtroPorProducto()throws Exception{load();var r=reports.query(owner.negocio(),Map.of("producto","P001"));assertEquals(5,r.units());assertEquals(2,r.transactions());}
    @Test void fechasInvertidasSeRechazan(){assertThrows(Exception.class,()->reports.query(owner.negocio(),Map.of("desde","2026-10-01","hasta","2026-09-01")));}
    @Test void exportadoresSonSustituibles()throws Exception{load();var result=reports.query(owner.negocio(),Map.of());for(ReportExporter exporter:List.of(new CsvExporter(),new ExcelExporter()))assertTrue(exporter.export(result).length>0);try(var book=new XSSFWorkbook(new ByteArrayInputStream(new ExcelExporter().export(result)))){assertEquals("Reporte",book.getSheetAt(0).getSheetName());assertEquals("P001",book.getSheetAt(0).getRow(5).getCell(0).getStringCellValue());}}
    @Test void formulaCSVSeNeutraliza(){assertEquals("'=1+1",CsvExporter.safe("=1+1"));assertTrue(CsvExporter.safe("  =1+1").startsWith("'"));}
    @Test void minimoActualizaAlertas()throws Exception{load();dao.minimum(owner.negocio(),"P001",20);assertEquals(3,reports.query(owner.negocio(),Map.of()).critical());}
}
