package cbdc.net;

/**
 * Constantes de acciones del protocolo CBDC.
 */
public final class Protocolo {

    private Protocolo() {}

    public static final int PUERTO = 9999;

    // Acciones del servidor (servidor → clientes)
    public static final String EMITIR_DINERO = "EMITIR_DINERO";
    public static final String ELIMINAR_DINERO = "ELIMINAR_DINERO";
    public static final String TIPO_INTERES = "TIPO_INTERES";
    public static final String APLICAR_IRPF = "APLICAR_IRPF";
    public static final String LIMITE_CO2 = "LIMITE_CO2";
    public static final String CADUCIDAD = "CADUCIDAD";
    public static final String PRESTAR = "PRESTAR";
    public static final String DEVOLVER = "DEVOLVER";
    public static final String OPERATIVIDAD = "OPERATIVIDAD";
    public static final String REGISTRAR = "REGISTRAR";
    public static final String SINCRONIZAR = "SINCRONIZAR";

    // Acciones del cliente (cliente → servidor)
    public static final String DEPOSITAR = "DEPOSITAR";
    public static final String RETIRAR = "RETIRAR";
    public static final String COMPRAR = "COMPRAR";
    public static final String TRANSFERIR = "TRANSFERIR";
    public static final String CONSULTAR_SALDO = "CONSULTAR_SALDO";
    public static final String CONSULTAR_TRANSACCIONES = "CONSULTAR_TRANSACCIONES";
}
