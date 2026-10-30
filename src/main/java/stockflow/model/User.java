package stockflow.model;
/** Identidad autenticada; negocio se obtiene del servidor, no del formulario. */
public record User(long id, long negocio, String rol) {
    public boolean owner() { return "PROPIETARIO".equals(rol); }
    public boolean canWrite() { return !"ASESOR".equals(rol); }
}
