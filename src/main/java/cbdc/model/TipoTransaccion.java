package cbdc.model;

/**
 * Tipos de transacción registrados en el sistema CBDC.
 */
public enum TipoTransaccion {
    EMISION("Emisión de dinero"),
    RETIRO("Retiro de dinero"),
    DEPOSITO("Depósito"),
    TRANSFERENCIA("Transferencia"),
    COMPRA("Compra de producto"),
    PRESTAMO("Préstamo concedido"),
    DEVOLUCION("Devolución de préstamo"),
    IRPF("Aplicación IRPF"),
    INTERES("Aplicación tipo de interés"),
    CADUCIDAD("Penalización por caducidad"),
    ELIMINACION("Eliminación de dinero");

    private final String descripcion;

    TipoTransaccion(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getDescripcion() {
        return descripcion;
    }
}
