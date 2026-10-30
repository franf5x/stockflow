package stockflow.export;
import stockflow.service.ReportService.Result;
/** Contrato común de exportación: mismo contenido, distinto formato. */
public interface ReportExporter {
    byte[] export(Result result)throws Exception;
    String contentType();
    String filename();
}
