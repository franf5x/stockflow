package stockflow.dao;
import stockflow.model.User;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import static stockflow.dao.Database.*;
/** Persistencia JDBC. Ningún controlador contiene sentencias SQL. */
public final class JdbcStoreDao implements ReportDao {
    private final Database database;
    public JdbcStoreDao(Database database){this.database=database;}
    public long register(Map<String,String> m,String password)throws Exception {
        try(var c=database.open()) {c.setAutoCommit(false);try{
            long n=insert(c,"INSERT INTO negocio(nombre,identificacion,direccion,contacto) VALUES(?,?,?,?)",m.get("nombre"),m.get("identificacion"),m.get("direccion"),m.get("contacto"));
            long u=insert(c,"INSERT INTO usuario(negocio_id,correo,clave,rol) VALUES(?,?,?,'PROPIETARIO')",n,m.get("correo"),password);c.commit();return u;
        }catch(Exception ex){c.rollback();throw ex;}}
    }
    public Map<String,String> credentials(String email)throws Exception {
        try(var c=database.open()){var r=rows(c,"SELECT id,clave FROM usuario WHERE correo=? AND activo=TRUE",email);return r.isEmpty()?Map.of():r.get(0);}
    }
    public User user(long id)throws Exception {
        try(var c=database.open()){var r=rows(c,"SELECT negocio_id,rol FROM usuario WHERE id=? AND activo=TRUE",id);return r.isEmpty()?null:new User(id,Long.parseLong(r.get(0).get("NEGOCIO_ID")),r.get(0).get("ROL"));}
    }
    public List<Map<String,String>> inventory(long n)throws Exception {
        try(var c=database.open()){return rows(c,"SELECT p.codigo,p.nombre,ca.nombre AS categoria,p.costo,p.stock,p.minimo FROM producto p JOIN categoria ca ON ca.id=p.categoria_id WHERE p.negocio_id=? ORDER BY p.codigo",n);}
    }
    public void minimum(long n,String code,int value)throws Exception {
        try(var c=database.open()){if(update(c,"UPDATE producto SET minimo=? WHERE negocio_id=? AND codigo=?",value,n,code)==0)throw new IllegalArgumentException("Producto no encontrado.");}
    }
    public List<Map<String,String>> history(long n)throws Exception {
        try(var c=database.open()){return rows(c,"SELECT c.id,c.fecha,c.archivo,u.correo,c.tipo,c.estado,c.registros,c.detalle FROM carga c JOIN usuario u ON u.id=c.usuario_id WHERE c.negocio_id=? ORDER BY c.id DESC",n);}
    }
    public List<Map<String,String>> users(long n)throws Exception {
        try(var c=database.open()){return rows(c,"SELECT id,correo,rol,activo FROM usuario WHERE negocio_id=? ORDER BY id",n);}
    }
    public void createUser(long n,String email,String password,String role)throws Exception {
        try(var c=database.open()){insert(c,"INSERT INTO usuario(negocio_id,correo,clave,rol) VALUES(?,?,?,?)",n,email,password,role);}
    }
    public void editUser(long n,long id,String role,boolean active)throws Exception {
        try(var c=database.open()){if(update(c,"UPDATE usuario SET rol=?,activo=? WHERE negocio_id=? AND id=? AND rol<>'PROPIETARIO'",role,active,n,id)==0)throw new IllegalArgumentException("Usuario no encontrado o propietario protegido.");}
    }
    @Override public List<Map<String,String>> report(long n,LocalDate from,LocalDate to,String cat,String code)throws Exception {
        try(var c=database.open()){return rows(c,"SELECT p.codigo,p.nombre,ca.nombre AS categoria,p.stock,p.minimo,p.costo*p.stock AS valor_inventario,COALESCE(SUM(CASE WHEN v.fecha BETWEEN ? AND ? THEN d.cantidad ELSE 0 END),0) AS unidades,COALESCE(SUM(CASE WHEN v.fecha BETWEEN ? AND ? THEN d.cantidad*d.precio ELSE 0 END),0) AS ventas FROM producto p JOIN categoria ca ON ca.id=p.categoria_id LEFT JOIN detalle_venta d ON d.producto_id=p.id LEFT JOIN venta v ON v.id=d.venta_id WHERE p.negocio_id=? AND (?='' OR ca.nombre=?) AND (?='' OR p.codigo=?) GROUP BY p.id,ca.nombre ORDER BY unidades DESC,p.codigo",from,to,from,to,n,cat,cat,code,code);}
    }
    @Override public long transactions(long n,LocalDate from,LocalDate to,String cat,String code)throws Exception {
        try(var c=database.open()){return id(c,"SELECT COUNT(DISTINCT v.id) FROM venta v JOIN detalle_venta d ON d.venta_id=v.id JOIN producto p ON p.id=d.producto_id JOIN categoria ca ON ca.id=p.categoria_id WHERE v.negocio_id=? AND v.fecha BETWEEN ? AND ? AND (?='' OR ca.nombre=?) AND (?='' OR p.codigo=?)",n,from,to,cat,cat,code,code);}
    }
    @Override public List<Map<String,String>> dailySales(long n,LocalDate from,LocalDate to,String cat,String code)throws Exception {
        try(var c=database.open()){return rows(c,"SELECT v.fecha AS fecha,SUM(d.cantidad*d.precio) AS ventas,SUM(d.cantidad) AS unidades,COUNT(DISTINCT v.id) AS transacciones FROM venta v JOIN detalle_venta d ON d.venta_id=v.id AND d.negocio_id=v.negocio_id JOIN producto p ON p.id=d.producto_id AND p.negocio_id=v.negocio_id JOIN categoria ca ON ca.id=p.categoria_id WHERE v.negocio_id=? AND v.fecha BETWEEN ? AND ? AND (?='' OR ca.nombre=?) AND (?='' OR p.codigo=?) GROUP BY v.fecha ORDER BY v.fecha",n,from,to,cat,cat,code,code);}
    }
    public boolean imported(long n,String hash)throws Exception {
        try(var c=database.open()){return id(c,"SELECT COUNT(*) FROM carga WHERE negocio_id=? AND huella=? AND estado='PROCESADA'",n,hash)>0;}
    }
    public void rejected(User u,String type,String filename,String hash,String detail)throws Exception {
        try(var c=database.open()){insert(c,"INSERT INTO carga(negocio_id,usuario_id,tipo,archivo,huella,estado,registros,detalle) VALUES(?,?,?,?,?,'RECHAZADA',0,?)",u.negocio(),u.id(),type,filename,hash,detail.substring(0,Math.min(1900,detail.length())));}
    }
    /** Confirma todas las filas o revierte todo; el historial de rechazo se registra después. */
    public void importRows(User u,String type,String filename,String hash,List<List<String>> data)throws Exception {
        try(var c=database.open()) {c.setAutoCommit(false);int line=2;
            try {
                long load=insert(c,"INSERT INTO carga(negocio_id,usuario_id,tipo,archivo,huella,estado,registros) VALUES(?,?,?,?,?,'PROCESADA',?)",u.negocio(),u.id(),type,filename,hash,data.size());
                var tickets=new HashMap<String,Long>();
                for(var a:data){
                    if(type.equals("productos")) {
                        long category=id(c,"SELECT id FROM categoria WHERE negocio_id=? AND nombre=?",u.negocio(),a.get(2));
                        if(category==0)category=insert(c,"INSERT INTO categoria(negocio_id,nombre) VALUES(?,?)",u.negocio(),a.get(2));
                        update(c,"MERGE INTO producto(negocio_id,categoria_id,codigo,nombre,costo,stock,minimo) KEY(negocio_id,codigo) VALUES(?,?,?,?,?,?,?)",u.negocio(),category,a.get(0),a.get(1),new java.math.BigDecimal(a.get(3)),Integer.parseInt(a.get(4)),Integer.parseInt(a.get(5)));
                    } else {
                        long product=id(c,"SELECT id FROM producto WHERE negocio_id=? AND codigo=?",u.negocio(),a.get(2));
                        if(product==0)throw new IllegalArgumentException("columna producto: código inexistente.");
                        if(!tickets.containsKey(a.get(0)))tickets.put(a.get(0),insert(c,"INSERT INTO venta(negocio_id,codigo,fecha,carga_id) VALUES(?,?,?,?)",u.negocio(),a.get(0),LocalDate.parse(a.get(1)),load));
                        insert(c,"INSERT INTO detalle_venta(negocio_id,venta_id,producto_id,cantidad,precio) VALUES(?,?,?,?,?)",u.negocio(),tickets.get(a.get(0)),product,Integer.parseInt(a.get(3)),new java.math.BigDecimal(a.get(4)));
                    }line++;
                }c.commit();
            }catch(Exception ex){c.rollback();throw new IllegalArgumentException("Fila "+line+": "+(ex instanceof SQLException?"registro duplicado o longitud fuera del esquema.":ex.getMessage()),ex);}
        }
    }
}
