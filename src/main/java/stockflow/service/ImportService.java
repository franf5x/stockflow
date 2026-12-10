package stockflow.service;
import stockflow.dao.JdbcStoreDao;
import stockflow.model.User;
import org.apache.commons.csv.*;
import com.google.common.hash.Hashing;
import org.slf4j.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.*;
/** Valida el contrato CSV antes de delegar la transacción al DAO. */
public final class ImportService {
    private static final Logger LOG=LoggerFactory.getLogger(ImportService.class);
    private final JdbcStoreDao dao;
    public ImportService(JdbcStoreDao dao){this.dao=dao;}
    public int load(User u,String type,String filename,String text)throws Exception {
        if(!u.canWrite())throw new IllegalArgumentException("El asesor es de solo lectura.");
        if(!Set.of("productos","ventas").contains(type))throw new IllegalArgumentException("Tipo de archivo inválido.");
        String name=filename.replace('\\','/');name=name.substring(name.lastIndexOf('/')+1);
        if(name.isBlank())name="contenido-manual.csv";name=name.substring(0,Math.min(200,name.length()));
        text=text.replace("\uFEFF","");
        String hash=Hashing.sha256().hashString(type+text,StandardCharsets.UTF_8).toString();
        try {
            if(dao.imported(u.negocio(),hash))throw new IllegalArgumentException("Este archivo ya fue procesado.");
            List<List<String>> data;
            try{data=parse(type,text);}catch(java.io.IOException|java.io.UncheckedIOException ex){throw new IllegalArgumentException("CSV inválido: revise comillas y separadores.");}
            dao.importRows(u,type,name,hash,data);
            LOG.info("Carga procesada negocio={} usuario={} filas={}",u.negocio(),u.id(),data.size());
            return data.size();
        }catch(Exception ex){
            dao.rejected(u,type,name,hash,Objects.toString(ex.getMessage(),"Error de carga"));
            LOG.warn("Carga rechazada negocio={} usuario={} clase={}",u.negocio(),u.id(),ex.getClass().getSimpleName());throw ex;
        }
    }
    /** CSV con encabezado exacto; el número de fila corresponde al registro lógico. */
    public static List<List<String>> parse(String type,String text)throws Exception {
        List<String> header=type.equals("productos")?List.of("codigo","nombre","categoria","costo","stock","minimo"):List.of("venta","fecha","producto","cantidad","precio");
        var result=new ArrayList<List<String>>();var seen=new HashSet<String>();var dates=new HashMap<String,String>();
        try(var parser=CSVParser.parse(text,CSVFormat.DEFAULT.builder().setTrim(true).setIgnoreEmptyLines(false).get())) {
            var it=parser.iterator();if(!it.hasNext()||!it.next().toList().equals(header))throw new IllegalArgumentException("Fila 1: columnas esperadas: "+String.join(",",header));
            int line=2;
            while(it.hasNext()) {
                var a=it.next().toList();
                if(result.size()>=10000)throw new IllegalArgumentException("Máximo 10 000 registros por carga.");
                if(a.size()!=header.size())throw new IllegalArgumentException("Fila "+line+": cantidad de columnas incorrecta.");
                for(int j=0;j<a.size();j++)if(a.get(j).isBlank())throw new IllegalArgumentException("Fila "+line+", columna "+header.get(j)+": valor obligatorio.");
                try {
                    if(type.equals("productos")){money(a.get(3),"costo");number(a.get(4),"stock");number(a.get(5),"minimo");}
                    else {
                        LocalDate d;try{d=LocalDate.parse(a.get(1));}catch(Exception ex){throw new IllegalArgumentException("columna fecha: use YYYY-MM-DD.");}
                        if(d.isAfter(LocalDate.now()))throw new IllegalArgumentException("columna fecha: no se permiten ventas futuras.");
                        if(number(a.get(3),"cantidad")==0)throw new IllegalArgumentException("columna cantidad: debe ser mayor que cero.");money(a.get(4),"precio");
                        String old=dates.putIfAbsent(a.get(0),a.get(1));if(old!=null&&!old.equals(a.get(1)))throw new IllegalArgumentException("columna fecha: una venta no puede tener dos fechas.");
                    }
                    String key=type.equals("productos")?a.get(0):a.get(0)+"\t"+a.get(2);
                    if(!seen.add(key))throw new IllegalArgumentException("registro duplicado dentro del archivo.");
                }catch(IllegalArgumentException ex){throw new IllegalArgumentException("Fila "+line+", "+ex.getMessage());}
                result.add(a);line++;
            }
        }
        if(result.isEmpty())throw new IllegalArgumentException("El archivo no contiene registros.");return result;
    }
    public static int number(String s,String column){try{int n=Integer.parseInt(s);if(n<0)throw new NumberFormatException();return n;}catch(Exception ex){throw new IllegalArgumentException("columna "+column+": entero no negativo requerido.");}}
    public static BigDecimal money(String s,String column){try{var n=new BigDecimal(s);if(n.signum()<0||n.scale()>2||n.compareTo(new BigDecimal("9999999999.99"))>0)throw new NumberFormatException();return n;}catch(Exception ex){throw new IllegalArgumentException("columna "+column+": importe no negativo y máximo dos decimales.");}}
}
