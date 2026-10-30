package stockflow.export;
import stockflow.service.ReportService.Result;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
/** Apache POI genera XLSX; los datos se escriben como texto, nunca como fórmulas. */
public final class ExcelExporter implements ReportExporter {
    public byte[] export(Result r)throws Exception {
        try(var book=new XSSFWorkbook();var out=new ByteArrayOutputStream()){
            var sheet=book.createSheet("Reporte");int n=0;
            var meta=sheet.createRow(n++);meta.createCell(0).setCellValue("Periodo: "+r.from()+" a "+r.to());
            sheet.createRow(n++).createCell(0).setCellValue("Generado: "+LocalDateTime.now());
            sheet.createRow(n++).createCell(0).setCellValue("Ventas PEN: "+r.sales()+"; unidades: "+r.units()+"; transacciones: "+r.transactions());
            sheet.createRow(n++).createCell(0).setCellValue("Inventario PEN: "+r.value()+"; críticos: "+r.critical()+"; sin ventas: "+r.idle());
            if(!r.rows().isEmpty()){
                var head=sheet.createRow(n++);int c=0;for(String key:r.rows().get(0).keySet())head.createCell(c++).setCellValue(key);
                for(var data:r.rows()){var row=sheet.createRow(n++);c=0;for(String value:data.values())row.createCell(c++).setCellValue(value);}
                for(int j=0;j<r.rows().get(0).size();j++)sheet.setColumnWidth(j,22*256);
            }sheet.createFreezePane(0,5);book.write(out);return out.toByteArray();
        }
    }
    public String contentType(){return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";}
    public String filename(){return "stockflow-reporte.xlsx";}
}
