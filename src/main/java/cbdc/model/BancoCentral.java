package cbdc.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Banco Central Europeo — Controla todas las cuentas CBDC.
 * Gestiona la política monetaria: tipos de interés, emisión, préstamos, IRPF, etc.
 */
public class BancoCentral {

    private double tipoInteres;
    private List<CuentaBancaria> cuentas;
    private double baseMonetaria;
    private double coeficienteReserva;
    private double multiplicadorMonetario;

    public BancoCentral(double coeficienteReserva) {
        if (coeficienteReserva <= 0 || coeficienteReserva >= 1) {
            throw new IllegalArgumentException(
                "El coeficiente de caja debe estar entre 0 y 1 (exclusivo). Valor recibido: " + coeficienteReserva);
        }
        this.tipoInteres = 0;
        this.cuentas = new ArrayList<>();
        this.baseMonetaria = 0;
        this.coeficienteReserva = coeficienteReserva;
        this.multiplicadorMonetario = 1.0 / coeficienteReserva;
    }

    // ======================== INDICADORES MONETARIOS ========================

    public double getBaseMonetaria() { return baseMonetaria; }
    public double getCoeficienteReserva() { return coeficienteReserva; }
    public double getTipoInteres() { return tipoInteres; }
    public double getMultiplicadorMonetario() { return multiplicadorMonetario; }

    public double getOfertaMonetaria() {
        return baseMonetaria * multiplicadorMonetario;
    }

    public List<CuentaBancaria> getCuentas() { return cuentas; }

    // ======================== GESTIÓN DE CUENTAS ========================

    public void crearCuenta(CuentaBancaria cuenta) {
        cuentas.add(cuenta);
    }

    public void eliminarCuenta(CuentaBancaria cuenta) {
        cuentas.remove(cuenta);
    }

    public CuentaBancaria buscarPorIBAN(String iban) {
        return cuentas.stream()
                .filter(c -> c.getNumeroIBAN().equalsIgnoreCase(iban))
                .findFirst().orElse(null);
    }

    public CuentaBancaria buscarPorDNI(String dni) {
        return cuentas.stream()
                .filter(c -> c.getDni().equalsIgnoreCase(dni))
                .findFirst().orElse(null);
    }

    public CuentaBancaria buscarPorNombre(String nombre) {
        return cuentas.stream()
                .filter(c -> c.getNombreTitular().equalsIgnoreCase(nombre))
                .findFirst().orElse(null);
    }

    // ======================== EMISIÓN / ELIMINACIÓN ========================

    public void emitirDineroTotal(double cantidad) {
        for (CuentaBancaria c : cuentas) {
            c.depositar(cantidad);
            baseMonetaria += cantidad;
        }
    }

    public void emitirDineroCuenta(CuentaBancaria cuenta, double cantidad) {
        cuenta.depositar(cantidad);
        baseMonetaria += cantidad;
    }

    public void eliminarDineroTotal(double cantidad) {
        for (CuentaBancaria c : cuentas) {
            c.retirar(cantidad);
            baseMonetaria -= cantidad;
        }
    }

    public void eliminarDineroCuenta(CuentaBancaria cuenta, double cantidad) {
        cuenta.retirar(cantidad);
        baseMonetaria -= cantidad;
    }

    // ======================== TIPO DE INTERÉS ========================

    public void establecerTipoInteres(double nuevoInteres) {
        this.tipoInteres = nuevoInteres;
        for (CuentaBancaria c : cuentas) {
            c.setTipoInteres(nuevoInteres);
        }
    }

    public void modificarInteresCuenta(CuentaBancaria cuenta, double interes) {
        cuenta.setTipoInteres(interes);
    }

    // ======================== IRPF ========================

    public void aplicarIRPFTotal() {
        for (CuentaBancaria c : cuentas) {
            c.calcularIRPF();
        }
    }

    public void aplicarIRPFCuenta(CuentaBancaria cuenta) {
        cuenta.calcularIRPF();
    }

    // ======================== HUELLA DE CARBONO ========================

    public void establecerLimiteHuellaTotal(double limite) {
        for (CuentaBancaria c : cuentas) {
            c.setLimiteHuellaCarbono(limite);
        }
    }

    public void establecerLimiteHuellaCuenta(CuentaBancaria cuenta, double limite) {
        cuenta.setLimiteHuellaCarbono(limite);
    }

    // ======================== CADUCIDAD ========================

    public void establecerCaducidadTotal(LocalDate fecha) {
        LocalDate hoy = LocalDate.now();
        for (CuentaBancaria c : cuentas) {
            c.setCaducidad(fecha);
            if (fecha.isBefore(hoy)) {
                double penalizacion = c.getSaldo() / 2.0;
                c.retirar(penalizacion);
            }
        }
    }

    public void establecerCaducidadCuenta(CuentaBancaria cuenta, LocalDate fecha) {
        cuenta.setCaducidad(fecha);
        if (fecha.isBefore(LocalDate.now())) {
            cuenta.setSaldo(cuenta.getSaldo() / 2.0);
        }
    }

    // ======================== OPERATIVIDAD ========================

    public void cambiarOperatividad(CuentaBancaria cuenta, boolean operativa) {
        cuenta.setOperativa(operativa);
    }

    public void cambiarOperatividadTotal(boolean operativa) {
        for (CuentaBancaria c : cuentas) {
            c.setOperativa(operativa);
        }
    }

    // ======================== PRÉSTAMOS ========================

    /**
     * Concede un préstamo si la cuenta es operativa y está dentro de la oferta monetaria.
     * @return cantidad prestada, o 0 si no se concedió
     */
    public double prestarDinero(CuentaBancaria cuenta, double cantidad, LocalDate plazoEntrega) {
        if (cantidad <= 0 || cantidad > getOfertaMonetaria()) return 0;
        if (!cuenta.isOperativa() || cuenta.getSaldo() < 0) return 0;
        if (plazoEntrega == null || plazoEntrega.isBefore(LocalDate.now())) return 0;

        cuenta.depositar(cantidad);
        cuenta.setEsPrestado(true);
        baseMonetaria += cantidad;
        return cantidad;
    }

    /**
     * Recupera un préstamo con intereses aplicados.
     * @return cantidad total devuelta (principal + intereses)
     */
    public double recuperarPrestamo(CuentaBancaria cuenta, double cantidad, LocalDate plazoEntrega) {
        LocalDate hoy = LocalDate.now();
        if (!cuenta.isEsPrestado()) return 0;
        if (plazoEntrega.isAfter(hoy)) return 0;

        double total = cantidad + (cantidad * (tipoInteres / 100.0));
        cuenta.retirar(total);
        return total;
    }

    // ======================== COEFICIENTE DE RESERVA ========================

    public void modificarCoeficienteReserva(double nuevoCoeficiente) {
        if (nuevoCoeficiente <= 0 || nuevoCoeficiente >= 1) {
            throw new IllegalArgumentException("El coeficiente debe estar entre 0 y 1");
        }
        this.coeficienteReserva = nuevoCoeficiente;
        this.multiplicadorMonetario = 1.0 / nuevoCoeficiente;
    }

    // ======================== POLÍTICAS SOCIALES ========================

    public void aplicarPerspectivaGenero(double factorExtra) {
        for (CuentaBancaria c : cuentas) {
            if (c.getSexo() == 'm') {
                c.depositar(c.getSaldo() * factorExtra);
            }
        }
    }

    public void aplicarMulticulturalidad(double factorExtra) {
        for (CuentaBancaria c : cuentas) {
            if (c.isComunitario()) {
                c.depositar(c.getSaldo() * factorExtra);
            }
        }
    }

    @Override
    public String toString() {
        return String.format(
            "BCE [Interés=%.2f%%, Base Monetaria=%.2f, Reserva=%.4f, Oferta Monetaria=%.2f, Cuentas=%d]",
            tipoInteres, baseMonetaria, coeficienteReserva, getOfertaMonetaria(), cuentas.size());
    }
}
