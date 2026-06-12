package cbdc.net;

/**
 * Mensaje JSON intercambiado entre servidor y cliente.
 */
public class Mensaje {

    private String accion;
    private boolean exito;
    private String datos; // JSON serializado del payload
    private String error;

    public Mensaje() {
    }

    public Mensaje(String accion) {
        this.accion = accion;
    }

    public static Mensaje exito(String accion, String datos) {
        Mensaje m = new Mensaje(accion);
        m.exito = true;
        m.datos = datos;
        return m;
    }

    public static Mensaje error(String accion, String errorMsg) {
        Mensaje m = new Mensaje(accion);
        m.exito = false;
        m.error = errorMsg;
        return m;
    }

    /**
     * Crea una petición con acción y datos (helper para reducir boilerplate).
     */
    public static Mensaje peticion(String accion, String datos) {
        Mensaje m = new Mensaje(accion);
        m.datos = datos;
        return m;
    }

    // Getters y Setters
    public String getAccion() {
        return accion;
    }

    public void setAccion(String accion) {
        this.accion = accion;
    }

    public boolean isExito() {
        return exito;
    }

    public void setExito(boolean exito) {
        this.exito = exito;
    }

    public String getDatos() {
        return datos;
    }

    public void setDatos(String datos) {
        this.datos = datos;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }
}
