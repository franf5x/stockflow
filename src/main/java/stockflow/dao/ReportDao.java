package stockflow.dao;
import java.util.*;
import java.time.LocalDate;
/** Contrato pequeño de consulta; permite sustituir JDBC por un doble de prueba. */
public interface ReportDao {
    /** Daily totals under the same filters; legacy implementations may omit history. */
    default List<Map<String,String>> dailySales(long business,LocalDate from,LocalDate to,String category,String product)throws Exception {return List.of();}
    List<Map<String,String>> report(long business,LocalDate from,LocalDate to,String category,String product)throws Exception;
    long transactions(long business,LocalDate from,LocalDate to,String category,String product)throws Exception;
}
