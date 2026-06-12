package cbdc.model;

/**
 * Producto que puede ser comprado con CBDC.
 * Tiene un precio, huella de carbono y nombre.
 */
public class Producto {

    private int id;
    private double precio;
    private double huellaCarbono;
    private String nombre;
    private String empresa;

    public Producto() {}

    public Producto(double precio, double huellaCarbono, String nombre) {
        this.precio = precio;
        this.huellaCarbono = huellaCarbono;
        this.nombre = nombre;
    }

    public Producto(double precio, double huellaCarbono, String nombre, String empresa) {
        this(precio, huellaCarbono, nombre);
        this.empresa = empresa;
    }

    // Getters y Setters
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public double getPrecio() { return precio; }
    public void setPrecio(double precio) { this.precio = precio; }

    public double getHuellaCarbono() { return huellaCarbono; }
    public void setHuellaCarbono(double huellaCarbono) { this.huellaCarbono = huellaCarbono; }

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    public String getEmpresa() { return empresa; }
    public void setEmpresa(String empresa) { this.empresa = empresa; }

    @Override
    public String toString() {
        return nombre + " — " + String.format("%.2f€", precio) + " (CO₂: " + huellaCarbono + ")";
    }
}
