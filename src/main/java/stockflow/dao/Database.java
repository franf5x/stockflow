package stockflow.dao;
import java.sql.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
/** Fábrica de conexiones y utilidades JDBC internas de la capa DAO. */
public final class Database {
    private final String url;
    public Database(String url) { this.url=url; }
    public Connection open() throws SQLException { return DriverManager.getConnection(url,"sa",""); }
    public void initialize() throws Exception {
        try(var in=getClass().getResourceAsStream("/schema.sql");var c=open()) {
            String sql=new String(Objects.requireNonNull(in).readAllBytes(),StandardCharsets.UTF_8);
            for(String statement:sql.split(";")) if(!statement.isBlank()) try(var s=c.createStatement()){s.execute(statement);}
        }
    }
    static PreparedStatement ps(Connection c,String sql,Object...args)throws SQLException {
        var p=c.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS);
        for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]); return p;
    }
    static long insert(Connection c,String sql,Object...args)throws SQLException {
        try(var p=ps(c,sql,args)){p.executeUpdate();try(var r=p.getGeneratedKeys()){return r.next()?r.getLong(1):0;}}
    }
    static int update(Connection c,String sql,Object...args)throws SQLException {try(var p=ps(c,sql,args)){return p.executeUpdate();}}
    static List<Map<String,String>> rows(Connection c,String sql,Object...args)throws SQLException {
        var out=new ArrayList<Map<String,String>>();
        try(var p=ps(c,sql,args);var r=p.executeQuery()){
            while(r.next()){var row=new LinkedHashMap<String,String>();for(int i=1;i<=r.getMetaData().getColumnCount();i++)row.put(r.getMetaData().getColumnLabel(i),Objects.toString(r.getObject(i),""));out.add(row);}
        }return out;
    }
    static long id(Connection c,String sql,Object...args)throws SQLException {var r=rows(c,sql,args);return r.isEmpty()?0:Long.parseLong(r.get(0).values().iterator().next());}
}
