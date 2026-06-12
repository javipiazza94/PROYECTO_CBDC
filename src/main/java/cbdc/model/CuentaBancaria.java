package cbdc.model;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cuenta bancaria CBDC controlada por el Banco Central.
 * Separada de la lógica de UI (MVC).
 */
public class CuentaBancaria {

    private String numeroCuenta;
    private String numeroIBAN;
    private String nombreTitular;
    private String dni;
    private char sexo;
    private boolean comunitaria; // Antes comunitario
    private boolean esPrestado;
    private boolean operativa;
    private boolean bloqueadaBCE; // Nuevo: bloqueo manual desde el servidor
    private double saldo;
    private double irpf;
    private double saldoPreIRPF;
    private double tipoInteres;
    private double limiteHuellaCarbono;
    private LocalDate caducidad;
    private List<Transaccion> transacciones;
    private List<Producto> compras;

    private static final Set<String> numerosUtilizados = ConcurrentHashMap.newKeySet();
    private static final SecureRandom random = new SecureRandom();
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public CuentaBancaria() {
        this.transacciones = new ArrayList<>();
        this.compras = new ArrayList<>();
    }

    public CuentaBancaria(String nombreTitular, char sexo, double saldoInicial) {
        this();
        if (nombreTitular == null || nombreTitular.trim().isEmpty()) {
            throw new IllegalArgumentException("El nombre del titular no puede ser nulo ni vacío");
        }
        this.numeroCuenta = generarNumeroCuenta();
        this.nombreTitular = nombreTitular;
        this.dni = generarDNI();
        this.sexo = normalizarSexo(sexo);
        this.saldo = saldoInicial;
        this.irpf = 0;
        this.tipoInteres = 0;
        this.limiteHuellaCarbono = 0;
        this.operativa = true;
        this.bloqueadaBCE = false;
        this.comunitaria = true;
        this.esPrestado = false;
        this.caducidad = LocalDate.now().plusYears(5);
        this.numeroIBAN = generarIBAN();
    }

    // ======================== GENERADORES ========================

    private String generarNumeroCuenta() {
        String num;
        do {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                sb.append(random.nextInt(10));
            }
            num = sb.toString();
        } while (numerosUtilizados.contains(num));
        numerosUtilizados.add(num);
        return num;
    }

    private String generarIBAN() {
        int extra = random.nextInt(1000) + 1;
        int check = 98 - modulo97(numeroCuenta + extra);
        return String.format("ES%02d%s%d", check, numeroCuenta, extra);
    }

    private int modulo97(String numero) {
        int m = 0;
        for (int i = 0; i < numero.length(); i++) {
            m = (m * 10 + (numero.charAt(i) - '0')) % 97;
        }
        return m;
    }

    public static String generarDNI() {
        int num = random.nextInt(100000000);
        String letras = "TRWAGMYFPDXBNJZSQVHLCKE";
        char letra = letras.charAt(num % 23);
        return String.format("%08d%c", num, letra);
    }

    private char normalizarSexo(char s) {
        return (s == 'h' || s == 'H') ? 'h' : 'm';
    }

    // ======================== OPERACIONES ========================

    public void depositar(double cantidad) {
        if (cantidad <= 0)
            return;
        this.saldo += cantidad;
        actualizarEstadoOperativo();
    }

    public void retirar(double cantidad) {
        if (cantidad <= 0)
            return;
        this.saldo -= cantidad;
        actualizarEstadoOperativo();
    }

    /**
     * Centraliza la lógica de si una cuenta puede operar.
     * Considera saldo, huella CO2, caducidad y bloqueo manual.
     */
    public void actualizarEstadoOperativo() {
        boolean saldoOk = this.saldo >= 0;
        boolean co2Ok = (limiteHuellaCarbono <= 0) || (calcularHuellaCarbonoTotal() <= limiteHuellaCarbono);
        boolean fechaOk = (caducidad == null) || !caducidad.isBefore(LocalDate.now());

        this.operativa = saldoOk && co2Ok && fechaOk && !bloqueadaBCE;
    }

    public boolean validarRetiro(double cantidad) {
        return cantidad > 0 && cantidad <= this.saldo && this.operativa;
    }

    public void realizarCompra(Producto producto) {
        if (producto == null) {
            throw new IllegalArgumentException("El producto no puede ser nulo");
        }
        if (!operativa) {
            throw new IllegalStateException("La cuenta no está operativa");
        }
        if (saldo < producto.getPrecio()) {
            throw new IllegalStateException("Saldo insuficiente para la compra");
        }
        double huellaTotal = calcularHuellaCarbonoTotal() + producto.getHuellaCarbono();
        if (limiteHuellaCarbono > 0 && huellaTotal > limiteHuellaCarbono) {
            operativa = false;
            throw new IllegalStateException("Compra excede el límite de huella de carbono");
        }
        retirar(producto.getPrecio());
        this.compras.add(producto);
    }

    public void transferir(double cantidad, CuentaBancaria destino) {
        if (!operativa)
            throw new IllegalStateException("Cuenta no operativa");
        if (cantidad <= 0 || cantidad > saldo)
            throw new IllegalArgumentException("Saldo insuficiente");
        this.saldo -= cantidad;
        destino.depositar(cantidad);
    }

    public double calcularHuellaCarbonoTotal() {
        return compras.stream().mapToDouble(Producto::getHuellaCarbono).sum();
    }

    public boolean verificarLimiteHuella() {
        actualizarEstadoOperativo();
        return this.operativa;
    }

    /**
     * Aplica tipo de interés al saldo.
     * 
     * @return nuevo saldo después de aplicar interés
     */
    public double aplicarTipoInteres() {
        if (operativa && tipoInteres != 0) {
            double interes = saldo * (tipoInteres / 100.0);
            saldo += interes;
            return interes;
        }
        return 0;
    }

    /**
     * Calcula el IRPF por tramos.
     * 
     * @return importe total de IRPF
     */
    public double calcularIRPF() {
        double irpfTotal = 0;
        double base = this.saldo;
        if (base <= 0)
            return 0;

        double saldoPreIRPF = base;

        // Tramos de mayor a menor para cálculo correcto
        if (base > 300000) {
            irpfTotal += (base - 300000) * 0.47;
            base = 300000;
        }
        if (base > 60000) {
            irpfTotal += (base - 60000) * 0.45;
            base = 60000;
        }
        if (base > 35200) {
            irpfTotal += (base - 35200) * 0.37;
            base = 35200;
        }
        if (base > 20200) {
            irpfTotal += (base - 20200) * 0.30;
            base = 20200;
        }
        if (base > 12750) {
            irpfTotal += (base - 12750) * 0.24;
            base = 12750;
        }
        if (base > 0) {
            irpfTotal += base * 0.19;
        }

        this.irpf = irpfTotal;
        this.saldoPreIRPF = saldoPreIRPF;
        return irpfTotal;
    }

    /**
     * Porcentaje efectivo de IRPF sobre el saldo previo a la deducción.
     */
    public double calcularPorcentajeIRPF() {
        if (saldoPreIRPF <= 0)
            return 0;
        return (irpf / saldoPreIRPF) * 100;
    }

    // ======================== GETTERS / SETTERS ========================

    public String getNumeroCuenta() {
        return numeroCuenta;
    }

    public void setNumeroCuenta(String v) {
        this.numeroCuenta = v;
    }

    public String getNumeroIBAN() {
        return numeroIBAN;
    }

    public void setNumeroIBAN(String v) {
        this.numeroIBAN = v;
    }

    public String getNombreTitular() {
        return nombreTitular;
    }

    public void setNombreTitular(String v) {
        this.nombreTitular = v;
    }

    public String getDni() {
        return dni;
    }

    public void setDni(String v) {
        this.dni = v;
    }

    public char getSexo() {
        return sexo;
    }

    public void setSexo(char v) {
        this.sexo = v;
    }

    public boolean isComunitario() {
        return comunitaria;
    }

    public void setComunitario(boolean v) {
        this.comunitaria = v;
    }

    public boolean isBloqueadaBCE() {
        return bloqueadaBCE;
    }

    public void setBloqueadaBCE(boolean v) {
        this.bloqueadaBCE = v;
        actualizarEstadoOperativo();
    }

    public boolean isEsPrestado() {
        return esPrestado;
    }

    public void setEsPrestado(boolean v) {
        this.esPrestado = v;
    }

    public boolean isOperativa() {
        return operativa;
    }

    public void setOperativa(boolean v) {
        this.operativa = v;
    }

    public double getSaldo() {
        return saldo;
    }

    public void setSaldo(double v) {
        this.saldo = v;
    }

    public double getIrpf() {
        return irpf;
    }

    public void setIrpf(double v) {
        this.irpf = v;
    }

    public double getTipoInteres() {
        return tipoInteres;
    }

    public void setTipoInteres(double v) {
        this.tipoInteres = v;
    }

    public double getLimiteHuellaCarbono() {
        return limiteHuellaCarbono;
    }

    public void setLimiteHuellaCarbono(double v) {
        this.limiteHuellaCarbono = v;
    }

    public LocalDate getCaducidad() {
        return caducidad;
    }

    public void setCaducidad(LocalDate v) {
        this.caducidad = v;
    }

    public String getCaducidadFormateada() {
        return caducidad != null ? caducidad.format(FMT) : "";
    }

    public List<Transaccion> getTransacciones() {
        return transacciones;
    }

    public void setTransacciones(List<Transaccion> v) {
        this.transacciones = v;
    }

    public List<Producto> getCompras() {
        return compras;
    }

    public void setCompras(List<Producto> v) {
        this.compras = v;
    }

    public String getSexoTexto() {
        return sexo == 'h' ? "Hombre" : "Mujer";
    }

    public String getOperatividadTexto() {
        return operativa ? "SÍ" : "NO";
    }

    @Override
    public String toString() {
        return String.format("%s (%s) — Saldo: %.2f€", nombreTitular, numeroIBAN, saldo);
    }
}
