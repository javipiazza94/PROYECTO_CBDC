package cbdc.client;

import cbdc.model.*;
import cbdc.net.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/**
 * Cliente CBDC — Interfaz de cuenta bancaria.
 * Se conecta al servidor BCE por TCP/JSON. Toda la lógica reside en el
 * servidor.
 */
public class ClienteCBDC extends JFrame {

    private static final Color FONDO = new Color(22, 27, 34);
    private static final Color PANEL = new Color(30, 37, 46);
    private static final Color BORDE = new Color(48, 54, 61);
    private static final Color VERDE = new Color(63, 185, 80);
    private static final Color ROJO = new Color(248, 81, 73);
    private static final Color BCE_AZUL = new Color(0, 51, 153);
    private static final Color ORO = new Color(255, 215, 0);
    private static final Color TEXTO = new Color(230, 237, 243);
    private static final Color TEXTO_SEC = new Color(139, 148, 158);
    private static final Font FUENTE = new Font("Segoe UI", Font.PLAIN, 13);
    private static final Font FUENTE_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    private static final Font FUENTE_SALDO = new Font("Segoe UI", Font.BOLD, 36);
    private static final Font FUENTE_TITULO = new Font("Segoe UI", Font.BOLD, 20);

    private CuentaBancaria cuenta;
    private Gson gson = GsonFactory.crear();

    // UI
    private JLabel lblSaldo, lblNombre, lblIBAN, lblDNI, lblInteres, lblCO2, lblOperativa;
    private JLabel lblSexo, lblComunitario, lblCaducidad, lblIRPF, lblDeuda;
    private JLabel lblEstadoConexion;
    private JTextField txtIngresar, txtRetirar;
    private DefaultTableModel modeloTransacciones;

    // Conexión al servidor
    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private volatile boolean conectado = false;

    public static void main(String[] args) {
        FlatDarkLaf.setup();
        UIManager.put("Button.arc", 8);
        UIManager.put("Component.arc", 8);
        UIManager.put("TextComponent.arc", 8);

        SwingUtilities.invokeLater(() -> {
            ClienteCBDC cliente = new ClienteCBDC();
            cliente.setVisible(true);
        });
    }

    public ClienteCBDC() {
        // Pedir datos de la cuenta
        String[] datos = pedirDatosCuenta();
        if (datos == null)
            System.exit(0);

        String nombre = datos[0];
        char sexo = datos[1].charAt(0);
        double saldo = Double.parseDouble(datos[2]);

        // Conectarse al servidor y registrar la cuenta
        conectarAlServidor();

        if (conectado) {
            cuenta = registrarEnServidor(nombre, sexo, saldo);
            if (cuenta == null) {
                JOptionPane.showMessageDialog(null,
                        "Error al registrar la cuenta en el servidor.",
                        "Error", JOptionPane.ERROR_MESSAGE);
                System.exit(1);
            }
        } else {
            JOptionPane.showMessageDialog(null,
                    "No se pudo conectar al servidor BCE.\nAsegúrate de que el servidor está arrancado primero.",
                    "Error de conexión", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }

        configurarFrame();
        construirUI();
        actualizarUI();

        // Hilo de sincronización periódica
        iniciarSincronizacionPeriodica();
    }

    private String[] pedirDatosCuenta() {
        while (true) {
            try {
                String nombre = JOptionPane.showInputDialog(null,
                        "Introduce el nombre del beneficiario:",
                        "Nueva Cuenta CBDC", JOptionPane.QUESTION_MESSAGE);
                if (nombre == null || nombre.trim().isEmpty())
                    return null;

                String sexoStr = JOptionPane.showInputDialog(null,
                        "Sexo del beneficiario (h/m):",
                        "Nueva Cuenta CBDC", JOptionPane.QUESTION_MESSAGE);
                if (sexoStr == null)
                    return null;
                char sexo = sexoStr.trim().isEmpty() ? 'h' : sexoStr.trim().charAt(0);

                String saldoStr = JOptionPane.showInputDialog(null,
                        "Saldo inicial de la cuenta:",
                        "Nueva Cuenta CBDC", JOptionPane.QUESTION_MESSAGE);
                if (saldoStr == null)
                    return null;
                Double.parseDouble(saldoStr.replace(",", ".")); // validar

                return new String[] { nombre.trim(), String.valueOf(sexo), saldoStr.replace(",", ".") };
            } catch (NumberFormatException e) {
                JOptionPane.showMessageDialog(null, "Datos inválidos. Inténtalo de nuevo.",
                        "Error", JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    // ======================== CONEXIÓN TCP ========================

    private void conectarAlServidor() {
        try {
            socket = new Socket("localhost", Protocolo.PUERTO);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
            conectado = true;
            System.out.println("[CLIENTE] Conectado al servidor BCE en puerto " + Protocolo.PUERTO);
        } catch (IOException e) {
            conectado = false;
            System.out.println("[CLIENTE] No se pudo conectar al servidor: " + e.getMessage());
        }
    }

    private CuentaBancaria registrarEnServidor(String nombre, char sexo, double saldo) {
        try {
            // Crear un objeto temporal con los datos
            CuentaBancaria temp = new CuentaBancaria(nombre, sexo, saldo);
            Mensaje peticion = new Mensaje(Protocolo.REGISTRAR);
            peticion.setDatos(gson.toJson(temp));

            out.println(gson.toJson(peticion));

            String respuestaStr = in.readLine();
            if (respuestaStr != null) {
                Mensaje respuesta = gson.fromJson(respuestaStr, Mensaje.class);
                if (respuesta.isExito()) {
                    CuentaBancaria registrada = gson.fromJson(respuesta.getDatos(), CuentaBancaria.class);
                    System.out.println("[CLIENTE] Cuenta registrada: " + registrada.getNumeroIBAN());
                    return registrada;
                } else {
                    System.err.println("[CLIENTE] Error registro: " + respuesta.getError());
                }
            }
        } catch (IOException e) {
            System.err.println("[CLIENTE] Error comunicación: " + e.getMessage());
            conectado = false;
        }
        return null;
    }

    private final Object socketLock = new Object();

    private Mensaje enviarPeticion(Mensaje peticion) {
        if (!conectado)
            return Mensaje.error(peticion.getAccion(), "No conectado");
        synchronized (socketLock) {
            try {
                out.println(gson.toJson(peticion));
                String respuestaStr = in.readLine();
                if (respuestaStr != null) {
                    return gson.fromJson(respuestaStr, Mensaje.class);
                }
            } catch (IOException e) {
                conectado = false;
                System.err.println("[CLIENTE] Error comunicación: " + e.getMessage());
            }
        }
        return Mensaje.error(peticion.getAccion(), "Sin respuesta");
    }

    private void sincronizarConServidor() {
        if (!conectado)
            return;
        Mensaje peticion = new Mensaje(Protocolo.SINCRONIZAR);
        peticion.setDatos(cuenta.getNumeroIBAN());
        Mensaje resp = enviarPeticion(peticion);
        if (resp.isExito()) {
            CuentaBancaria actual = gson.fromJson(resp.getDatos(), CuentaBancaria.class);
            cuenta.setSaldo(actual.getSaldo());
            cuenta.setTipoInteres(actual.getTipoInteres());
            cuenta.setOperativa(actual.isOperativa());
            cuenta.setLimiteHuellaCarbono(actual.getLimiteHuellaCarbono());
            cuenta.setIrpf(actual.getIrpf());
            cuenta.setCaducidad(actual.getCaducidad());
            cuenta.setEsPrestado(actual.isEsPrestado());
            SwingUtilities.invokeLater(this::actualizarUI);
        }
    }

    private void iniciarSincronizacionPeriodica() {
        Thread syncThread = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(5000); // Cada 5 segundos
                    if (!conectado) {
                        // Intentar reconectar
                        System.out.println("[CLIENTE] Intentando reconectar...");
                        conectarAlServidor();
                        if (conectado) {
                            System.out.println("[CLIENTE] Reconectado exitosamente");
                        }
                    }
                    if (conectado) {
                        sincronizarConServidor();
                    }
                } catch (InterruptedException e) {
                    break;
                }
            }
        }, "CBDC-Sync");
        syncThread.setDaemon(true);
        syncThread.start();
    }

    private void desconectar() {
        conectado = false;
        try {
            if (socket != null)
                socket.close();
        } catch (IOException ignored) {
        }
    }

    // ======================== FRAME ========================

    private void configurarFrame() {
        setTitle("💳 Cuenta CBDC — " + cuenta.getNombreTitular());
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(900, 650);
        setMinimumSize(new Dimension(800, 600));
        setLocationRelativeTo(null);
        getContentPane().setBackground(FONDO);

        try {
            var iconUrl = getClass().getResource("/images/euro.png");
            if (iconUrl != null)
                setIconImage(new ImageIcon(iconUrl).getImage());
        } catch (Exception ignored) {
        }

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                desconectar();
            }
        });
    }

    private void construirUI() {
        setLayout(new BorderLayout(0, 0));
        add(crearHeader(), BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBackground(FONDO);
        content.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Izquierda: Saldo + Operaciones + Info
        JPanel datosPanel = new JPanel();
        datosPanel.setLayout(new BoxLayout(datosPanel, BoxLayout.Y_AXIS));
        datosPanel.setBackground(FONDO);
        datosPanel.setPreferredSize(new Dimension(320, 0));

        // Saldo
        JPanel saldoPanel = crearSeccion("");
        lblSaldo = new JLabel(String.format("%.2f €", cuenta.getSaldo()));
        lblSaldo.setFont(FUENTE_SALDO);
        lblSaldo.setForeground(ORO);
        lblSaldo.setHorizontalAlignment(SwingConstants.CENTER);
        lblSaldo.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel lblSaldoTit = new JLabel("SALDO DISPONIBLE");
        lblSaldoTit.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        lblSaldoTit.setForeground(TEXTO_SEC);
        lblSaldoTit.setHorizontalAlignment(SwingConstants.CENTER);
        lblSaldoTit.setAlignmentX(Component.CENTER_ALIGNMENT);
        saldoPanel.add(lblSaldoTit);
        saldoPanel.add(Box.createVerticalStrut(5));
        saldoPanel.add(lblSaldo);
        datosPanel.add(saldoPanel);
        datosPanel.add(Box.createVerticalStrut(10));

        // Operaciones
        JPanel opsPanel = crearSeccion("Operaciones");
        txtIngresar = crearCampoTexto("Cantidad a ingresar");
        JButton btnIngresar = crearBoton("💰 Ingresar", VERDE);
        btnIngresar.addActionListener(e -> accionIngresar());
        opsPanel.add(txtIngresar);
        opsPanel.add(Box.createVerticalStrut(5));
        opsPanel.add(btnIngresar);
        opsPanel.add(Box.createVerticalStrut(8));

        txtRetirar = crearCampoTexto("Cantidad a retirar");
        JButton btnRetirar = crearBoton("💸 Retirar", ROJO);
        btnRetirar.addActionListener(e -> accionRetirar());
        opsPanel.add(txtRetirar);
        opsPanel.add(Box.createVerticalStrut(5));
        opsPanel.add(btnRetirar);
        opsPanel.add(Box.createVerticalStrut(8));

        JButton btnComprar = crearBoton("🛒 Comprar Producto", BCE_AZUL);
        btnComprar.addActionListener(e -> accionComprar());
        opsPanel.add(btnComprar);
        opsPanel.add(Box.createVerticalStrut(8));

        JButton btnSync = crearBoton("🔄 Sincronizar con BCE", new Color(130, 80, 223));
        btnSync.addActionListener(e -> {
            sincronizarConServidor();
            actualizarTransacciones();
        });
        opsPanel.add(btnSync);

        datosPanel.add(opsPanel);
        datosPanel.add(Box.createVerticalStrut(10));

        // Info
        JPanel infoPanel = crearSeccion("Datos de la Cuenta");
        lblNombre = addInfo(infoPanel, "Cliente", cuenta.getNombreTitular());
        lblIBAN = addInfo(infoPanel, "IBAN", cuenta.getNumeroIBAN());
        lblDNI = addInfo(infoPanel, "DNI", cuenta.getDni());
        lblSexo = addInfo(infoPanel, "Sexo", cuenta.getSexoTexto());
        lblInteres = addInfo(infoPanel, "Tipo interés", String.format("%.2f%%", cuenta.getTipoInteres()));
        lblCO2 = addInfo(infoPanel, "Huella CO₂", "0.0");
        lblOperativa = addInfo(infoPanel, "Operativa", cuenta.getOperatividadTexto());
        lblComunitario = addInfo(infoPanel, "Comunitario", cuenta.isComunitario() ? "SÍ" : "NO");
        lblCaducidad = addInfo(infoPanel, "Caducidad", cuenta.getCaducidadFormateada());
        lblIRPF = addInfo(infoPanel, "IRPF", "0.00 €");
        lblDeuda = addInfo(infoPanel, "Deudas", cuenta.isEsPrestado() ? "SÍ" : "NO");
        datosPanel.add(infoPanel);

        // Derecha: Transacciones
        JPanel transPanel = crearTablaTransacciones();

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        split.setDividerLocation(340);
        split.setBorder(null);

        JScrollPane scrollDatos = new JScrollPane(datosPanel);
        scrollDatos.setBorder(null);
        scrollDatos.getVerticalScrollBar().setUnitIncrement(16);

        split.setLeftComponent(scrollDatos);
        split.setRightComponent(transPanel);

        content.add(split, BorderLayout.CENTER);
        add(content, BorderLayout.CENTER);
    }

    private JPanel crearHeader() {
        JPanel header = new JPanel(new BorderLayout(15, 0));
        header.setBackground(new Color(13, 17, 23));
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDE),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));

        JPanel leftPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        leftPanel.setOpaque(false);

        try {
            var logoUrl = getClass().getResource("/images/BANCO EURO.png");
            if (logoUrl != null) {
                ImageIcon logo = new ImageIcon(logoUrl);
                Image scaled = logo.getImage().getScaledInstance(60, 40, Image.SCALE_SMOOTH);
                leftPanel.add(new JLabel(new ImageIcon(scaled)));
            }
        } catch (Exception ignored) {
        }

        JLabel titulo = new JLabel("Cuenta Bancaria CBDC");
        titulo.setFont(FUENTE_TITULO);
        titulo.setForeground(TEXTO);
        leftPanel.add(titulo);
        header.add(leftPanel, BorderLayout.WEST);

        lblEstadoConexion = new JLabel("● Conectado al BCE");
        lblEstadoConexion.setFont(FUENTE_BOLD);
        lblEstadoConexion.setForeground(VERDE);
        header.add(lblEstadoConexion, BorderLayout.EAST);

        return header;
    }

    private JPanel crearTablaTransacciones() {
        String[] cols = { "Tipo", "Importe", "Descripción", "Fecha" };
        modeloTransacciones = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };

        JTable tabla = new JTable(modeloTransacciones);
        tabla.setFont(FUENTE);
        tabla.setRowHeight(28);
        tabla.getTableHeader().setFont(FUENTE_BOLD);
        tabla.setSelectionBackground(BCE_AZUL);

        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBackground(FONDO);
        panel.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));

        JLabel titulo = new JLabel("📋 Historial de Transacciones");
        titulo.setFont(FUENTE_BOLD);
        titulo.setForeground(TEXTO);

        JButton btnRefresh = crearBoton("🔄 Actualizar", BCE_AZUL);
        btnRefresh.setMaximumSize(new Dimension(140, 30));
        btnRefresh.setPreferredSize(new Dimension(140, 30));
        btnRefresh.addActionListener(e -> actualizarTransacciones());

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        top.setOpaque(false);
        top.add(titulo);
        top.add(btnRefresh);

        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(tabla), BorderLayout.CENTER);

        actualizarTransacciones();
        return panel;
    }

    // ======================== ACCIONES ========================

    private void accionIngresar() {
        try {
            double cantidad = parseInput(txtIngresar);
            Mensaje pet = new Mensaje(Protocolo.DEPOSITAR);
            pet.setDatos(gson.toJson(new OpDatos(cuenta.getNumeroIBAN(), cantidad)));
            Mensaje resp = enviarPeticion(pet);
            if (resp.isExito()) {
                cuenta = gson.fromJson(resp.getDatos(), CuentaBancaria.class);
                actualizarUI();
            } else {
                mostrarError(resp.getError());
            }
        } catch (Exception e) {
            mostrarError("Error: " + e.getMessage());
        }
    }

    private void accionRetirar() {
        try {
            double cantidad = parseInput(txtRetirar);
            Mensaje pet = new Mensaje(Protocolo.RETIRAR);
            pet.setDatos(gson.toJson(new OpDatos(cuenta.getNumeroIBAN(), cantidad)));
            Mensaje resp = enviarPeticion(pet);
            if (resp.isExito()) {
                cuenta = gson.fromJson(resp.getDatos(), CuentaBancaria.class);
                actualizarUI();
            } else {
                mostrarError(resp.getError());
            }
        } catch (Exception e) {
            mostrarError("Error: " + e.getMessage());
        }
    }

    private void accionComprar() {
        try {
            String nombre = JOptionPane.showInputDialog(this, "Nombre del producto:");
            if (nombre == null)
                return;
            String huellaStr = JOptionPane.showInputDialog(this, "Huella de carbono:");
            if (huellaStr == null)
                return;
            String precioStr = JOptionPane.showInputDialog(this, "Importe total:");
            if (precioStr == null)
                return;

            double huella = Double.parseDouble(huellaStr.replace(",", "."));
            double precio = Double.parseDouble(precioStr.replace(",", "."));

            Mensaje pet = new Mensaje(Protocolo.COMPRAR);
            pet.setDatos(gson.toJson(new CompraDatos(cuenta.getNumeroIBAN(), nombre.trim(), precio, huella)));
            Mensaje resp = enviarPeticion(pet);
            if (resp.isExito()) {
                cuenta = gson.fromJson(resp.getDatos(), CuentaBancaria.class);
                actualizarUI();
            } else {
                mostrarError(resp.getError());
            }
        } catch (Exception e) {
            mostrarError("Datos inválidos");
        }
    }

    // ======================== ACTUALIZACIÓN UI ========================

    private void actualizarUI() {
        if (cuenta == null)
            return;
        lblSaldo.setText(String.format("%.2f €", cuenta.getSaldo()));
        lblSaldo.setForeground(cuenta.getSaldo() >= 0 ? ORO : ROJO);
        lblInteres.setText(String.format("%.2f%%", cuenta.getTipoInteres()));
        lblCO2.setText(String.format("%.0f", cuenta.getLimiteHuellaCarbono()));
        lblOperativa.setText(cuenta.getOperatividadTexto());
        lblOperativa.setForeground(cuenta.isOperativa() ? VERDE : ROJO);
        lblCaducidad.setText(cuenta.getCaducidadFormateada());
        lblIRPF.setText(String.format("%.2f €", cuenta.getIrpf()));
        lblDeuda.setText(cuenta.isEsPrestado() ? "SÍ" : "NO");
        lblEstadoConexion.setText(conectado ? "● Conectado al BCE" : "○ Desconectado");
        lblEstadoConexion.setForeground(conectado ? VERDE : ROJO);
    }

    private void actualizarTransacciones() {
        Mensaje pet = new Mensaje(Protocolo.CONSULTAR_TRANSACCIONES);
        pet.setDatos(cuenta.getNumeroIBAN());
        Mensaje resp = enviarPeticion(pet);
        if (resp.isExito() && resp.getDatos() != null) {
            List<Transaccion> trans = gson.fromJson(resp.getDatos(),
                    new TypeToken<ArrayList<Transaccion>>() {
                    }.getType());
            modeloTransacciones.setRowCount(0);
            if (trans != null) {
                for (Transaccion t : trans) {
                    modeloTransacciones.addRow(new Object[] {
                            t.getTipo().getDescripcion(),
                            String.format("%.2f €", t.getImporte()),
                            t.getDescripcion(),
                            t.getFechaFormateada()
                    });
                }
            }
        }
    }

    // ======================== UTILIDADES ========================

    private JPanel crearSeccion(String titulo) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(PANEL);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDE, 1, true),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 500));
        if (!titulo.isEmpty()) {
            JLabel lbl = new JLabel(titulo);
            lbl.setFont(FUENTE_BOLD);
            lbl.setForeground(TEXTO);
            lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
            panel.add(lbl);
            panel.add(Box.createVerticalStrut(6));
        }
        return panel;
    }

    private JLabel addInfo(JPanel parent, String label, String valor) {
        JPanel row = new JPanel(new BorderLayout(5, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        JLabel lblKey = new JLabel(label + ":");
        lblKey.setFont(FUENTE);
        lblKey.setForeground(TEXTO_SEC);
        JLabel lblVal = new JLabel(valor);
        lblVal.setFont(FUENTE_BOLD);
        lblVal.setForeground(TEXTO);
        lblVal.setHorizontalAlignment(SwingConstants.RIGHT);
        row.add(lblKey, BorderLayout.WEST);
        row.add(lblVal, BorderLayout.EAST);
        parent.add(row);
        parent.add(Box.createVerticalStrut(3));
        return lblVal;
    }

    private JTextField crearCampoTexto(String placeholder) {
        JTextField tf = new JTextField();
        tf.setFont(FUENTE);
        tf.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        tf.putClientProperty("JTextField.placeholderText", placeholder);
        return tf;
    }

    private JButton crearBoton(String texto, Color color) {
        JButton btn = new JButton(texto);
        btn.setFont(FUENTE_BOLD);
        btn.setBackground(color);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.addMouseListener(new MouseAdapter() {
            Color orig = color;

            @Override
            public void mouseEntered(MouseEvent e) {
                btn.setBackground(orig.brighter());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                btn.setBackground(orig);
            }
        });
        return btn;
    }

    private double parseInput(JTextField tf) {
        String text = tf.getText().trim().replace(",", ".");
        if (text.isEmpty())
            throw new NumberFormatException("Campo vacío");
        return Double.parseDouble(text);
    }

    private void mostrarError(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Error", JOptionPane.ERROR_MESSAGE);
    }

    // ======================== DTOs para las peticiones ========================

    /** Datos de operación simple (ingreso, retiro) */
    static class OpDatos {
        String iban;
        double cantidad;

        OpDatos(String iban, double cantidad) {
            this.iban = iban;
            this.cantidad = cantidad;
        }
    }

    /** Datos de compra */
    static class CompraDatos {
        String iban;
        String nombreProducto;
        double precio;
        double huellaCarbono;

        CompraDatos(String iban, String nombre, double precio, double huella) {
            this.iban = iban;
            this.nombreProducto = nombre;
            this.precio = precio;
            this.huellaCarbono = huella;
        }
    }
}
