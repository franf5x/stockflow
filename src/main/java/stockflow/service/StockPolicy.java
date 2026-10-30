package stockflow.service;
/** Regla de reposición RB-05, independiente de HTTP y de la base de datos. */
public final class StockPolicy {
    private StockPolicy() {}
    /** Indica si el producto requiere revisión de reposición. */
    public static boolean critical(int stock, int minimum) {
        com.google.common.base.Preconditions.checkArgument(stock>=0 && minimum>=0,"Stock y mínimo no pueden ser negativos.");
        return stock<=minimum;
    }
}
