package stockflow;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import stockflow.export.CsvExporter;
import org.apache.commons.csv.*;
import java.io.StringWriter;

class CsvSecurityTest {
    @Test void formulasWithLineBreaksAndLeadingWhitespaceArePrefixed(){
        for(String prefix:new String[]{"=","+","-","@"})
            for(String leading:new String[]{""," ","\t","\r\n","\u2003"})
                for(String ending:new String[]{"value","value\nnext","value\rnext","value\r\nnext"}){
                    String value=leading+prefix+ending;
                    assertEquals("'"+value,CsvExporter.safe(value));
                }
    }
    @Test void benignMultilineValuesRemainUnchanged(){
        for(String value:new String[]{""," \t\n","plain","plain\n=next","already '=text","' =1","text,\"quoted\""})
            assertEquals(value,CsvExporter.safe(value));
    }
    @Test void csvQuotingPreservesPrefixAndOriginalMultilineContent()throws Exception{
        String input="\t=SUM(1,2)\r\n\"next\"";
        var out=new StringWriter();
        try(var printer=new CSVPrinter(out,CSVFormat.DEFAULT)){printer.printRecord(CsvExporter.safe(input),"normal");}
        try(var parser=CSVParser.parse(out.toString(),CSVFormat.DEFAULT)){
            var records=parser.getRecords();assertEquals(1,records.size());
            assertEquals("'"+input,records.get(0).get(0));assertEquals("normal",records.get(0).get(1));
        }
    }
}
