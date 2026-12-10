package stockflow.export;
import stockflow.service.ReportService.Result;
import org.apache.commons.csv.*;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
/** Commons CSV escapa separadores; se neutralizan posibles fórmulas. */
public final class CsvExporter implements ReportExporter {
    public static String safe(String value){
        String significant=value.stripLeading();
        return !significant.isEmpty()&&"=+@-".indexOf(significant.charAt(0))>=0?"'"+value:value;
    }
    public byte[] export(Result r)throws Exception {
        var w=new StringWriter();try(var p=new CSVPrinter(w,CSVFormat.DEFAULT)){
            p.printRecord("Periodo",r.from(),r.to());p.printRecord("Generado",LocalDateTime.now());
            p.printRecord("Ventas PEN",r.sales(),"Unidades",r.units(),"Transacciones",r.transactions());
            p.printRecord("Inventario PEN",r.value(),"Criticos",r.critical(),"Sin ventas",r.idle());
            if(!r.rows().isEmpty()){p.printRecord(r.rows().get(0).keySet());for(var row:r.rows())p.printRecord(row.values().stream().map(CsvExporter::safe).toList());}
        }return w.toString().getBytes(StandardCharsets.UTF_8);
    }
    public String contentType(){return "text/csv; charset=utf-8";}
    public String filename(){return "stockflow-reporte.csv";}
}
