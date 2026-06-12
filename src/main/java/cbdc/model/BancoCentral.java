package cbdc.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Banco Central Europeo — Controla todas las cuentas CBDC.
 * Gestiona la política monetaria: tipos de interés, emisión, préstamos, IRPF,
 * etc.
 */
public class BancoCentral {

    private double tipoInteres;
    private final List<CuentaBancaria> cuentas;
    private final Map<String, CuentaBancaria> indicePorIBAN;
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
        this.indicePorIBAN = new HashMap<>();
        this.baseMonetaria = 0;
        this.coeficienteReserva = coeficienteReserva;
        this.multiplicadorMonetario = 1.0 / coeficienteReserva;
    }

    // ======================== INDICADORES MONETARIOS ========================

    public double getBaseMonetaria() {
        return baseMonetaria;
    }

    public double getCoeficienteReserva() {
        return coeficienteReserva;
    }

    public double getTipoInteres() {
        return tipoInteres;
    }

    public double getMultiplicadorMonetario() {
        return multiplicadorMonetario;
    }

    public double getOfertaMonetaria() {
        return baseMonetaria * multiplicadorMonetario;
    }

    public List<CuentaBancaria> getCuentas() {
        return cuentas;
    }

    // ======================== GESTIÓN DE CUENTAS ========================

    public void crearCuenta(CuentaBancaria cuenta) {
        if (cuenta == null)
            return;
        cuentas.add(cuenta);
        if (cuenta.getNumeroIBAN() != null) {
            indicePorIBAN.put(cuenta.getNumeroIBAN().toUpperCase(), cuenta);
        }
    }

    public void eliminarCuenta(CuentaBancaria cuenta) {
        if (cuenta == null)
            return;
        cuentas.remove(cuenta);
        if (cuenta.getNumeroIBAN() != null) {
            indicePorIBAN.remove(cuenta.getNumeroIBAN().toUpperCase());
        }
    }

    /**
     * Búsqueda O(1) por IBAN usando índice HashMap.
     */
    public CuentaBancaria buscarPorIBAN(String iban) {
        if (iban == null)
            return null;
        return indicePorIBAN.get(iban.toUpperCase());
    }

    public CuentaBancaria buscarPorDNI(String dni) {
        if (dni == null)
            return null;
        return cuentas.stream()
                .filter(c -> c.getDni() != null && c.getDni().equalsIgnoreCase(dni))
                .findFirst().orElse(null);
    }

    public CuentaBancaria buscarPorNombre(String nombre) {
        if (nombre == null)
            return null;
        return cuentas.stream()
                .filter(c -> c.getNombreTitular() != null && c.getNombreTitular().equalsIgnoreCase(nombre))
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
        cuenta.actualizarEstadoOperativo();
    }

    /**
     * Aplica el tipo de interés actual a todas las cuentas.
     * 
     * @return mapa con el IBAN y la cantidad de interés abonada
     */
    public Map<String, Double> aplicarInteresTotal() {
        Map<String, Double> resultados = new HashMap<>();
        for (CuentaBancaria c : cuentas) {
            double abonado = c.aplicarTipoInteres();
            if (abonado > 0) {
                resultados.put(c.getNumeroIBAN(), abonado);
                baseMonetaria += abonado;
            }
        }
        return resultados;
    }

    // ======================== IRPF ========================

    public void aplicarIRPFTotal() {
        for (CuentaBancaria c : cuentas) {
            double impuesto = c.calcularIRPF();
            c.retirar(impuesto);
        }
    }

    public void aplicarIRPFCuenta(CuentaBancaria cuenta) {
        double impuesto = cuenta.calcularIRPF();
        cuenta.retirar(impuesto);
    }

    // ======================== HUELLA DE CARBONO ========================

    public void establecerLimiteHuellaTotal(double limite) {
        for (CuentaBancaria c : cuentas) {
            c.setLimiteHuellaCarbono(limite);
            c.actualizarEstadoOperativo();
        }
    }

    public void establecerLimiteHuellaCuenta(CuentaBancaria cuenta, double limite) {
        cuenta.setLimiteHuellaCarbono(limite);
        cuenta.actualizarEstadoOperativo();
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

    /**
     * Establece caducidad a una cuenta. Si ya expiró, aplica penalización del 50%
     * usando retirar() para mantener consistencia con establecerCaducidadTotal().
     */
    public void establecerCaducidadCuenta(CuentaBancaria cuenta, LocalDate fecha) {
        cuenta.setCaducidad(fecha);
        if (fecha.isBefore(LocalDate.now())) {
            double penalizacion = cuenta.getSaldo() / 2.0;
            cuenta.retirar(penalizacion);
        }
    }

    // ======================== OPERATIVIDAD ========================

    public void cambiarOperatividad(CuentaBancaria cuenta, boolean operativa) {
        cuenta.setBloqueadaBCE(!operativa);
    }

    public void cambiarOperatividadTotal(boolean operativa) {
        for (CuentaBancaria c : cuentas) {
            c.setBloqueadaBCE(!operativa);
        }
    }

    // ======================== PRÉSTAMOS ========================

    /**
     * Concede un préstamo si la cuenta es operativa y está dentro de la oferta
     * monetaria.
     *
     * @return cantidad prestada, o 0 si no se concedió
     */
    public double prestarDinero(CuentaBancaria cuenta, double cantidad, LocalDate plazoEntrega) {
        if (cantidad <= 0 || cantidad > getOfertaMonetaria())
            return 0;
        if (!cuenta.isOperativa() || cuenta.getSaldo() < 0)
            return 0;
        if (plazoEntrega == null || plazoEntrega.isBefore(LocalDate.now()))
            return 0;

        cuenta.depositar(cantidad);
        cuenta.setEsPrestado(true);
        baseMonetaria += cantidad;
        return cantidad;
    }

    /**
     * Recupera un préstamo con intereses aplicados.
     *
     * @return cantidad total devuelta (principal + intereses), o 0 si no procede
     */
    public double recuperarPrestamo(CuentaBancaria cuenta, double cantidad, LocalDate plazoEntrega) {
        if (!cuenta.isEsPrestado())
            return 0;
        if (plazoEntrega == null || plazoEntrega.isAfter(LocalDate.now()))
            return 0;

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
