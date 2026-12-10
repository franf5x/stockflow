package stockflow;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import stockflow.dao.Database;
import stockflow.monitoring.Metrics;
class MonitoringTest {
 @Test void countsStatusAndLatency(){var m=new Metrics(new Database("jdbc:h2:mem:monitor"));m.record(200,2_000_000);m.record(400,4_000_000);m.record(503,6_000_000);assertEquals(3,m.requests());assertEquals(1,m.serverErrors());assertTrue(m.json().contains("\"averageMs\":4.000"));assertTrue(m.json().contains("\"errors4xx\":1"));assertTrue(m.healthy());}
 @Test void unavailableDatabaseReported(){var m=new Metrics(new Database("jdbc:unknown:invalid"));assertFalse(m.healthy());assertTrue(m.json().contains("DOWN"));}
}
