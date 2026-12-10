package stockflow;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import stockflow.dao.*;
import stockflow.service.AccountService;
import stockflow.model.User;
import java.util.*;

/** Actual account flows against an isolated in-memory database; no DAO edits. */
class AccountSecurityTest {
    Database db;AccountService accounts;JdbcStoreDao dao;User owner;
    @BeforeEach void setup()throws Exception{
        db=new Database("jdbc:h2:mem:security"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1");
        db.initialize();dao=new JdbcStoreDao(db);accounts=new AccountService(dao);
        owner=dao.user(accounts.register(registration("owner@example.local"," owner password ")));
    }
    @AfterEach void close()throws Exception{try(var c=db.open();var s=c.createStatement()){s.execute("SHUTDOWN");}}
    private static Map<String,String> registration(String email,String password){
        return new HashMap<>(Map.of("nombre","Test","identificacion",UUID.randomUUID().toString(),
            "direccion","Local","contacto","Test","correo",email,"clave",password));
    }
    @Test void registeredPasswordPreservesSurroundingSpaces()throws Exception{
        assertEquals(owner.id(),accounts.login(Map.of("correo","owner@example.local","clave"," owner password ")));
        assertThrows(IllegalArgumentException.class,()->accounts.login(Map.of("correo","owner@example.local","clave","owner password")));
    }
    @Test void createdUserPasswordPreservesSpacesAndTabs()throws Exception{
        String password="\t user password \t";
        accounts.change(owner,Map.of("correo","user@example.local","clave",password,"rol","ASESOR"));
        long id=accounts.login(Map.of("correo","user@example.local","clave",password));
        assertEquals("ASESOR",dao.user(id).rol());
        assertThrows(IllegalArgumentException.class,()->accounts.login(Map.of("correo","user@example.local","clave",password.trim())));
    }
    @Test void passwordLengthCountsPreservedSpaces()throws Exception{
        String password=" 123456 ";
        long id=accounts.register(registration("bounds@example.local",password));
        assertEquals(id,accounts.login(Map.of("correo","bounds@example.local","clave",password)));
        assertThrows(IllegalArgumentException.class,()->accounts.register(registration("long@example.local"," "+"x".repeat(127)+" ")));
    }
    @Test void missingNullAndBlankPasswordsRejectedInAllFlows(){
        for(String password:new String[]{null,"","        ","\t\n  "}){
            var register=registration("invalid@example.local","placeholder");register.put("clave",password);
            var login=new HashMap<>(Map.of("correo","owner@example.local"));login.put("clave",password);
            var create=new HashMap<>(Map.of("correo","invalid@example.local","rol","ASESOR"));create.put("clave",password);
            assertThrows(IllegalArgumentException.class,()->accounts.register(register));
            assertThrows(IllegalArgumentException.class,()->accounts.login(login));
            assertThrows(IllegalArgumentException.class,()->accounts.change(owner,create));
            register.remove("clave");login.remove("clave");create.remove("clave");
            assertThrows(IllegalArgumentException.class,()->accounts.register(register));
            assertThrows(IllegalArgumentException.class,()->accounts.login(login));
            assertThrows(IllegalArgumentException.class,()->accounts.change(owner,create));
        }
    }
}
