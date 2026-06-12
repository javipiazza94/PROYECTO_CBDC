package cbdc.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Representa una transacción en el sistema CBDC.
 * Cada movimiento financiero genera una transacción con un ID único.
 */
public class Transaccion {

    private String id;
    private String cuentaIban;
    private TipoTransaccion tipo;
    private double importe;
    private String descripcion;
    private LocalDateTime fecha;

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    public Transaccion() {
        this.id = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        this.fecha = LocalDateTime.now();
    }

    public Transaccion(String cuentaIban, TipoTransaccion tipo, double importe, String descripcion) {
        this();
        this.cuentaIban = cuentaIban;
        this.tipo = tipo;
        this.importe = importe;
        this.descripcion = descripcion;
    }

    // Getters y Setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getCuentaIban() { return cuentaIban; }
    public void setCuentaIban(String cuentaIban) { this.cuentaIban = cuentaIban; }

    public TipoTransaccion getTipo() { return tipo; }
    public void setTipo(TipoTransaccion tipo) { this.tipo = tipo; }

    public double getImporte() { return importe; }
    public void setImporte(double importe) { this.importe = importe; }

    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }

    public LocalDateTime getFecha() { return fecha; }
    public void setFecha(LocalDateTime fecha) { this.fecha = fecha; }

    public String getFechaFormateada() {
        return fecha != null ? fecha.format(FMT) : "";
    }

    @Override
    public String toString() {
        return String.format("[%s] %s | %s | %.2f€ | %s",
                id, getFechaFormateada(), tipo.getDescripcion(), importe,
                descripcion != null ? descripcion : "");
    }
}
