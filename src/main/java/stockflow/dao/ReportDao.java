package stockflow.dao;
import java.util.*;
import java.time.LocalDate;
/** Contrato pequeño de consulta; permite sustituir JDBC por un doble de prueba. */
public interface ReportDao {
    List<Map<String,String>> report(long business,LocalDate from,LocalDate to,String category,String product)throws Exception;
    long transactions(long business,LocalDate from,LocalDate to,String category,String product)throws Exception;
}
