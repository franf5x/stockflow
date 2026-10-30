package stockflow;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import stockflow.service.StockPolicy;
/** Pruebas escritas antes de implementar la regla en la nueva arquitectura. */
class StockPolicyTest {
    @Test void stockInferiorEsCritico() { assertTrue(StockPolicy.critical(3,5)); }
    @Test void stockIgualEsCritico() { assertTrue(StockPolicy.critical(5,5)); }
    @Test void stockSuperiorNoEsCritico() { assertFalse(StockPolicy.critical(6,5)); }
    @Test void ceroEsCritico() { assertTrue(StockPolicy.critical(0,0)); }
    @Test void negativosNoSonValidos() { assertThrows(IllegalArgumentException.class,()->StockPolicy.critical(-1,5)); }
}
