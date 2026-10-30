package stockflow.service;
/** Regla de reposición RB-05. El primer estado permite ejecutar la prueba roja. */
public final class StockPolicy {
    private StockPolicy() {}
    /** Indica si el producto requiere revisión de reposición. */
    public static boolean critical(int stock, int minimum) { return false; }
}
