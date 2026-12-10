package stockflow.service;
import stockflow.dao.JdbcStoreDao;
import stockflow.model.User;
import stockflow.security.Passwords;
import java.util.*;
/** Valida permisos de administración antes de acceder a persistencia. */
public final class AccountService {
    private final JdbcStoreDao dao;
    public AccountService(JdbcStoreDao dao){this.dao=dao;}
    public static String required(Map<String,String> m,String key){String v=m.getOrDefault(key,"").trim();if(v.isEmpty())throw new IllegalArgumentException("Complete el campo "+key);return v;}
    /** Passwords are opaque: preserve spaces while rejecting missing/blank input. */
    private static String password(Map<String,String> m){String value=m.get("clave");if(value==null||value.isBlank())throw new IllegalArgumentException("Complete el campo clave");return value;}
    private static String email(String value){value=value.toLowerCase(Locale.ROOT);if(!value.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))throw new IllegalArgumentException("Correo inválido.");return value;}
    public long register(Map<String,String> m)throws Exception {
        for(String key:List.of("nombre","identificacion","direccion","contacto","correo"))required(m,key);
        m=new HashMap<>(m);m.put("correo",email(m.get("correo")));return dao.register(m,Passwords.hash(password(m)));
    }
    public long login(Map<String,String> m)throws Exception {
        var row=dao.credentials(email(required(m,"correo")));
        if(row.isEmpty()||!Passwords.verify(password(m),row.get("CLAVE")))throw new IllegalArgumentException("Credenciales inválidas o usuario inactivo.");return Long.parseLong(row.get("ID"));
    }
    public void change(User u,Map<String,String> m)throws Exception {
        if(!u.owner())throw new IllegalArgumentException("Solo el propietario administra usuarios.");
        String role=required(m,"rol");if(!Set.of("ENCARGADO","ASESOR").contains(role))throw new IllegalArgumentException("Rol inválido.");
        if(m.containsKey("id")){long id=Long.parseLong(required(m,"id"));if(id==u.id())throw new IllegalArgumentException("No puede modificar su propia cuenta.");dao.editUser(u.negocio(),id,role,"true".equals(m.get("activo")));}
        else dao.createUser(u.negocio(),email(required(m,"correo")),Passwords.hash(password(m)),role);
    }
}
