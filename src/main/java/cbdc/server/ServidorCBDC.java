package cbdc.server;

import cbdc.db.CuentaDAO;
import cbdc.db.DatabaseManager;
import cbdc.db.TransaccionDAO;
import cbdc.model.*;
import cbdc.net.*;

import com.formdev.flatlaf.FlatDarkLaf;
import com.google.gson.Gson;

import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.*;

/**
 * Servidor CBDC — Panel de control del Banco Central Europeo.
 * Interfaz moderna con FlatLaf Dark y comunicación JSON.
 */
public class ServidorCBDC extends JFrame {

    // Colores corporativos BCE
    private static final Color BCE_AZUL = new Color(0, 51, 153);
    private static final Color BCE_ORO = new Color(255, 215, 0);
    private static final Color FONDO = new Color(22, 27, 34);
    private static final Color PANEL = new Color(30, 37, 46);
    private static final Color BORDE = new Color(48, 54, 61);
    private static final Color VERDE = new Color(63, 185, 80);
    private static final Color ROJO = new Color(248, 81, 73);
    private static final Color TEXTO = new Color(230, 237, 243);
    private static final Color TEXTO_SEC = new Color(139, 148, 158);
    private static final Font FUENTE = new Font("Segoe UI", Font.PLAIN, 13);
    private static final Font FUENTE_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    private static final Font FUENTE_TITULO = new Font("Segoe UI", Font.BOLD, 24);
    private static final Font FUENTE_NUM = new Font("Segoe UI Semibold", Font.PLAIN, 28);
    private static final DateTimeFormatter FMT_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_HILOS_CLIENTES = 20;

    private BancoCentral bce;
    private CuentaDAO cuentaDAO;
    private TransaccionDAO transaccionDAO;
    private Gson gson = GsonFactory.crear();

    // UI Components
    private JLabel lblBaseMonetaria, lblReserva, lblOfertaMonetaria, lblCuentas;
    private JTextField txtEmision, txtInteres, txtCO2, txtCaducidad, txtPrestamo, txtFechaEntrega;
    private JComboBox<String> comboCuentas;
    private DefaultTableModel modeloTransacciones;
    private DefaultTableModel modeloCuentas;
    private JTextArea logArea;

    // Network
    private ServerSocket serverSocket;
    private ExecutorService threadPool;
    private CopyOnWriteArrayList<Socket> clientesConectados = new CopyOnWriteArrayList<>();
    private volatile boolean servidorActivo = false;

    public static void main(String[] args) {
        FlatDarkLaf.setup();
        UIManager.put("Button.arc", 8);
        UIManager.put("Component.arc", 8);
        UIManager.put("TextComponent.arc", 8);

        SwingUtilities.invokeLater(() -> {
            ServidorCBDC servidor = new ServidorCBDC();
            servidor.setVisible(true);
        });
    }

    public ServidorCBDC() {
        // Inicializar BD
        DatabaseManager.getInstancia();
        cuentaDAO = new CuentaDAO();
        transaccionDAO = new TransaccionDAO();

        // Pedir coeficiente de caja
        double coeficiente = pedirCoeficiente();
        bce = new BancoCentral(coeficiente);

        // Cargar cuentas existentes de la BD
        List<CuentaBancaria> cuentasDB = cuentaDAO.listarTodas();
        for (CuentaBancaria c : cuentasDB) {
            bce.crearCuenta(c);
        }

        configurarFrame();
        construirUI();
        actualizarDashboard();
        iniciarServidor();
    }

    private double pedirCoeficiente() {
        while (true) {
            String input = JOptionPane.showInputDialog(null,
                    "Introduce el coeficiente de caja del Banco Central\n(valor entre 0 y 1, ej: 0.05)",
                    "Configuración BCE", JOptionPane.QUESTION_MESSAGE);
            if (input == null)
                System.exit(0);
            try {
                double val = Double.parseDouble(input.replace(",", "."));
                if (val > 0 && val < 1)
                    return val;
                JOptionPane.showMessageDialog(null, "El valor debe estar entre 0 y 1 (exclusivo)");
            } catch (NumberFormatException e) {
                JOptionPane.showMessageDialog(null, "Introduce un número válido");
            }
        }
    }

    private void configurarFrame() {
        setTitle("🏦 BCE — Panel de Control CBDC");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1200, 800);
        setMinimumSize(new Dimension(1000, 700));
        setLocationRelativeTo(null);
        getContentPane().setBackground(FONDO);

        // Icono
        try {
            var iconUrl = getClass().getResource("/images/euro.png");
            if (iconUrl != null)
                setIconImage(new ImageIcon(iconUrl).getImage());
        } catch (Exception ignored) {
        }

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                detenerServidor();
                DatabaseManager.getInstancia().cerrar();
            }
        });
    }

    private void construirUI() {
        setLayout(new BorderLayout(0, 0));

        // === HEADER ===
        JPanel header = crearHeader();
        add(header, BorderLayout.NORTH);

        // === CONTENT: Split entre controles y tablas ===
        JSplitPane splitMain = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitMain.setDividerLocation(440);
        splitMain.setBorder(null);
        splitMain.setBackground(FONDO);

        // Panel izquierdo: Dashboard + Controles
        JPanel panelIzquierdo = new JPanel(new BorderLayout(0, 10));
        panelIzquierdo.setBackground(FONDO);
        panelIzquierdo.setBorder(BorderFactory.createEmptyBorder(10, 15, 10, 5));

        panelIzquierdo.add(crearDashboard(), BorderLayout.NORTH);
        panelIzquierdo.add(crearPanelControles(), BorderLayout.CENTER);

        // Panel derecho: Tablas de cuentas y transacciones + Log
        JPanel panelDerecho = new JPanel(new BorderLayout(0, 10));
        panelDerecho.setBackground(FONDO);
        panelDerecho.setBorder(BorderFactory.createEmptyBorder(10, 5, 10, 15));

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(FUENTE_BOLD);
        tabs.addTab("📋 Cuentas", crearTablaCuentas());
        tabs.addTab("📊 Transacciones", crearTablaTransacciones());
        tabs.addTab("📝 Log", crearPanelLog());

        panelDerecho.add(tabs, BorderLayout.CENTER);

        splitMain.setLeftComponent(panelIzquierdo);
        splitMain.setRightComponent(panelDerecho);

        add(splitMain, BorderLayout.CENTER);
    }

    // ======================== HEADER ========================

    private JPanel crearHeader() {
        JPanel header = new JPanel(new BorderLayout(15, 0));
        header.setBackground(new Color(13, 17, 23));
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDE),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));

        // Logo + título
        JPanel leftPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        leftPanel.setOpaque(false);

        try {
            var logoUrl = getClass().getResource("/images/European-Central-Bank-logo.jpg");
            if (logoUrl != null) {
                ImageIcon logo = new ImageIcon(logoUrl);
                Image scaled = logo.getImage().getScaledInstance(50, 50, Image.SCALE_SMOOTH);
                leftPanel.add(new JLabel(new ImageIcon(scaled)));
            }
        } catch (Exception ignored) {
        }

        JLabel titulo = new JLabel("Banco Central Europeo — CBDC");
        titulo.setFont(FUENTE_TITULO);
        titulo.setForeground(TEXTO);
        leftPanel.add(titulo);

        header.add(leftPanel, BorderLayout.WEST);

        // Estado del servidor
        JPanel rightPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 5));
        rightPanel.setOpaque(false);

        JLabel estado = new JLabel("● Servidor activo");
        estado.setFont(FUENTE_BOLD);
        estado.setForeground(VERDE);
        rightPanel.add(estado);

        header.add(rightPanel, BorderLayout.EAST);
        return header;
    }

    // ======================== DASHBOARD ========================

    private JPanel crearDashboard() {
        JPanel panel = new JPanel(new GridLayout(1, 4, 10, 0));
        panel.setOpaque(false);

        lblBaseMonetaria = crearKPI("Base Monetaria", "0.00 €");
        lblReserva = crearKPI("Coef. Reserva", String.format("%.4f", bce.getCoeficienteReserva()));
        lblOfertaMonetaria = crearKPI("Oferta Monetaria", "0.00 €");
        lblCuentas = crearKPI("Cuentas", String.valueOf(bce.getCuentas().size()));

        panel.add(crearTarjetaKPI("💰", "Base Monetaria", lblBaseMonetaria));
        panel.add(crearTarjetaKPI("🏦", "Coef. Reserva", lblReserva));
        panel.add(crearTarjetaKPI("📈", "Oferta Monetaria", lblOfertaMonetaria));
        panel.add(crearTarjetaKPI("👥", "Cuentas", lblCuentas));

        return panel;
    }

    private JLabel crearKPI(String name, String valor) {
        JLabel lbl = new JLabel(valor);
        lbl.setFont(FUENTE_NUM);
        lbl.setForeground(BCE_ORO);
        lbl.setHorizontalAlignment(SwingConstants.CENTER);
        return lbl;
    }

    private JPanel crearTarjetaKPI(String icono, String titulo, JLabel valor) {
        JPanel tarjeta = new JPanel(new BorderLayout(0, 5));
        tarjeta.setBackground(PANEL);
        tarjeta.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDE, 1, true),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)));

        JLabel lblTitulo = new JLabel(icono + " " + titulo);
        lblTitulo.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        lblTitulo.setForeground(TEXTO_SEC);
        lblTitulo.setHorizontalAlignment(SwingConstants.CENTER);

        tarjeta.add(lblTitulo, BorderLayout.NORTH);
        tarjeta.add(valor, BorderLayout.CENTER);
        return tarjeta;
    }

    // ======================== CONTROLES ========================

    private JScrollPane crearPanelControles() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(FONDO);

        // Selector de cuenta
        comboCuentas = new JComboBox<>();
        comboCuentas.setFont(FUENTE);
        actualizarComboCuentas();

        JPanel cuentaPanel = crearSeccion("Cuenta objetivo");
        cuentaPanel.add(comboCuentas);
        JButton btnNuevaCuenta = crearBoton("+ Nueva Cuenta", VERDE);
        btnNuevaCuenta.addActionListener(e -> crearNuevaCuenta());
        cuentaPanel.add(Box.createVerticalStrut(5));
        cuentaPanel.add(btnNuevaCuenta);
        panel.add(cuentaPanel);
        panel.add(Box.createVerticalStrut(8));

        // Emisión
        JPanel emisionPanel = crearSeccion("💶 Emisión de Dinero");
        txtEmision = crearCampoTexto("Cantidad a emitir/eliminar");
        emisionPanel.add(txtEmision);
        JPanel emisionBtns = new JPanel(new GridLayout(1, 2, 8, 0));
        emisionBtns.setOpaque(false);
        JButton btnEmitir = crearBoton("Emitir", VERDE);
        btnEmitir.addActionListener(e -> accionEmitir());
        JButton btnEliminar = crearBoton("Eliminar", ROJO);
        btnEliminar.addActionListener(e -> accionEliminar());
        emisionBtns.add(btnEmitir);
        emisionBtns.add(btnEliminar);
        emisionPanel.add(Box.createVerticalStrut(5));
        emisionPanel.add(emisionBtns);
        panel.add(emisionPanel);
        panel.add(Box.createVerticalStrut(8));

        // Tipo de interés
        JPanel interesPanel = crearSeccion("📊 Tipo de Interés");
        txtInteres = crearCampoTexto("Porcentaje (ej: 2.5)");
        interesPanel.add(txtInteres);
        JButton btnInteres = crearBoton("Aplicar Interés", BCE_AZUL);
        btnInteres.addActionListener(e -> accionInteres());
        interesPanel.add(Box.createVerticalStrut(5));
        interesPanel.add(btnInteres);
        panel.add(interesPanel);
        panel.add(Box.createVerticalStrut(8));

        // CO2
        JPanel co2Panel = crearSeccion("🌍 Huella de Carbono");
        txtCO2 = crearCampoTexto("Límite de CO₂");
        co2Panel.add(txtCO2);
        JButton btnCO2 = crearBoton("Establecer Límite", BCE_AZUL);
        btnCO2.addActionListener(e -> accionCO2());
        co2Panel.add(Box.createVerticalStrut(5));
        co2Panel.add(btnCO2);
        panel.add(co2Panel);
        panel.add(Box.createVerticalStrut(8));

        // IRPF
        JPanel irpfPanel = crearSeccion("🏛️ IRPF");
        JButton btnIRPF = crearBoton("Aplicar IRPF por tramos", BCE_AZUL);
        btnIRPF.addActionListener(e -> accionIRPF());
        irpfPanel.add(btnIRPF);
        panel.add(irpfPanel);
        panel.add(Box.createVerticalStrut(8));

        // Caducidad
        JPanel cadPanel = crearSeccion("⏳ Caducidad del Dinero");
        txtCaducidad = crearCampoTexto("Fecha (dd/MM/yyyy)");
        cadPanel.add(txtCaducidad);
        JButton btnCad = crearBoton("Establecer Caducidad", BCE_AZUL);
        btnCad.addActionListener(e -> accionCaducidad());
        cadPanel.add(Box.createVerticalStrut(5));
        cadPanel.add(btnCad);
        panel.add(cadPanel);
        panel.add(Box.createVerticalStrut(8));

        // Préstamos
        JPanel prestPanel = crearSeccion("🤝 Préstamos");
        txtPrestamo = crearCampoTexto("Cantidad");
        txtFechaEntrega = crearCampoTexto("Fecha entrega (dd/MM/yyyy)");
        prestPanel.add(txtPrestamo);
        prestPanel.add(Box.createVerticalStrut(3));
        prestPanel.add(txtFechaEntrega);
        JPanel prestBtns = new JPanel(new GridLayout(1, 2, 8, 0));
        prestBtns.setOpaque(false);
        JButton btnPrestar = crearBoton("Prestar", VERDE);
        btnPrestar.addActionListener(e -> accionPrestar());
        JButton btnDevolver = crearBoton("Devolver", new Color(210, 153, 34));
        btnDevolver.addActionListener(e -> accionDevolver());
        prestBtns.add(btnPrestar);
        prestBtns.add(btnDevolver);
        prestPanel.add(Box.createVerticalStrut(5));
        prestPanel.add(prestBtns);
        panel.add(prestPanel);
        panel.add(Box.createVerticalStrut(8));

        // Operatividad
        JPanel opPanel = crearSeccion("🔒 Operatividad");
        JPanel opBtns = new JPanel(new GridLayout(1, 2, 8, 0));
        opBtns.setOpaque(false);
        JButton btnOpOn = crearBoton("✅ Operativa", VERDE);
        btnOpOn.addActionListener(e -> accionOperatividad(true));
        JButton btnOpOff = crearBoton("🚫 No Operativa", ROJO);
        btnOpOff.addActionListener(e -> accionOperatividad(false));
        opBtns.add(btnOpOn);
        opBtns.add(btnOpOff);
        opPanel.add(opBtns);
        panel.add(opPanel);

        panel.add(Box.createVerticalGlue());

        JScrollPane scroll = new JScrollPane(panel);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    // ======================== TABLAS ========================

    private JPanel crearTablaCuentas() {
        String[] cols = { "IBAN", "Titular", "DNI", "Saldo", "Interés", "Operativa" };
        modeloCuentas = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable tabla = new JTable(modeloCuentas);
        tabla.setFont(FUENTE);
        tabla.setRowHeight(28);
        tabla.getTableHeader().setFont(FUENTE_BOLD);
        tabla.setSelectionBackground(BCE_AZUL);

        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBackground(FONDO);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JButton btnRefresh = crearBoton("🔄 Actualizar", BCE_AZUL);
        btnRefresh.addActionListener(e -> actualizarTablaCuentas());

        JButton btnElimCuenta = crearBoton("🗑️ Eliminar Cuenta", ROJO);
        btnElimCuenta.addActionListener(e -> {
            int row = tabla.getSelectedRow();
            if (row >= 0) {
                String iban = (String) modeloCuentas.getValueAt(row, 0);
                eliminarCuenta(iban);
            }
        });

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        botones.setOpaque(false);
        botones.add(btnRefresh);
        botones.add(btnElimCuenta);

        panel.add(botones, BorderLayout.NORTH);
        panel.add(new JScrollPane(tabla), BorderLayout.CENTER);

        actualizarTablaCuentas();
        return panel;
    }

    private JPanel crearTablaTransacciones() {
        String[] cols = { "ID", "Cuenta", "Tipo", "Importe", "Descripción", "Fecha" };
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
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JButton btnRefresh = crearBoton("🔄 Actualizar", BCE_AZUL);
        btnRefresh.addActionListener(e -> actualizarTablaTransacciones());

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        botones.setOpaque(false);
        botones.add(btnRefresh);
        panel.add(botones, BorderLayout.NORTH);
        panel.add(new JScrollPane(tabla), BorderLayout.CENTER);

        return panel;
    }

    private JPanel crearPanelLog() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(FONDO);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font("Consolas", Font.PLAIN, 12));
        logArea.setBackground(new Color(13, 17, 23));
        logArea.setForeground(VERDE);

        panel.add(new JScrollPane(logArea), BorderLayout.CENTER);
        return panel;
    }

    // ======================== ACCIONES ========================

    private CuentaBancaria getCuentaSeleccionada() {
        int idx = comboCuentas.getSelectedIndex();
        if (idx < 0 || idx >= bce.getCuentas().size())
            return null;
        return bce.getCuentas().get(idx);
    }

    private void accionEmitir() {
        try {
            double cantidad = parseInput(txtEmision);
            bce.emitirDineroTotal(cantidad);
            // Registrar transacciones y actualizar BD en batch
            List<Transaccion> trans = new java.util.ArrayList<>();
            for (CuentaBancaria c : bce.getCuentas()) {
                trans.add(new Transaccion(c.getNumeroIBAN(), TipoTransaccion.EMISION, cantidad,
                        "Emisión de dinero por el BCE"));
            }
            transaccionDAO.insertarTodas(trans);
            cuentaDAO.actualizarTodas(bce.getCuentas());
            actualizarDashboard();
            log("EMITIR", String.format("Emitido %.2f€ a %d cuentas", cantidad, bce.getCuentas().size()));
        } catch (Exception e) {
            mostrarError("Error al emitir: " + e.getMessage());
        }
    }

    private void accionEliminar() {
        try {
            double cantidad = parseInput(txtEmision);
            bce.eliminarDineroTotal(cantidad);
            List<Transaccion> trans = new java.util.ArrayList<>();
            for (CuentaBancaria c : bce.getCuentas()) {
                trans.add(new Transaccion(c.getNumeroIBAN(), TipoTransaccion.ELIMINACION, cantidad,
                        "Eliminación de dinero por el BCE"));
            }
            transaccionDAO.insertarTodas(trans);
            cuentaDAO.actualizarTodas(bce.getCuentas());
            actualizarDashboard();
            log("ELIMINAR", String.format("Eliminado %.2f€ de %d cuentas", cantidad, bce.getCuentas().size()));
        } catch (Exception e) {
            mostrarError("Error: " + e.getMessage());
        }
    }

    private void accionInteres() {
        try {
            double interes = parseInput(txtInteres);
            bce.establecerTipoInteres(interes);

            // Aplicar el interés a los saldos reales
            java.util.Map<String, Double> abonos = bce.aplicarInteresTotal();

            List<Transaccion> trans = new java.util.ArrayList<>();
            for (CuentaBancaria c : bce.getCuentas()) {
                double importeAbonado = abonos.getOrDefault(c.getNumeroIBAN(), 0.0);
                trans.add(new Transaccion(c.getNumeroIBAN(), TipoTransaccion.INTERES, importeAbonado,
                        String.format("Interés aplicado (%.2f%%): %.2f€", interes, importeAbonado)));
            }

            transaccionDAO.insertarTodas(trans);
            cuentaDAO.actualizarTodas(bce.getCuentas());
            actualizarDashboard();
            log("INTERÉS", String.format("Interés del %.2f%% aplicado a %d cuentas", interes, bce.getCuentas().size()));
        } catch (Exception e) {
            mostrarError("Error: " + e.getMessage());
        }
    }

    private void accionIRPF() {
        CuentaBancaria cuenta = getCuentaSeleccionada();
        if (cuenta == null) {
            // Aplicar a todas
            bce.aplicarIRPFTotal();
            List<Transaccion> trans = new java.util.ArrayList<>();
            for (CuentaBancaria c : bce.getCuentas()) {
                trans.add(new Transaccion(c.getNumeroIBAN(), TipoTransaccion.IRPF, c.getIrpf(),
                        String.format("IRPF: %.2f€ (%.2f%%)", c.getIrpf(), c.calcularPorcentajeIRPF())));
            }
            transaccionDAO.insertarTodas(trans);
            cuentaDAO.actualizarTodas(bce.getCuentas());
            log("IRPF", "IRPF aplicado a todas las cuentas");
        } else {
            bce.aplicarIRPFCuenta(cuenta);
            Transaccion t = new Transaccion(cuenta.getNumeroIBAN(), TipoTransaccion.IRPF, cuenta.getIrpf(),
                    String.format("IRPF: %.2f€ (%.2f%%)", cuenta.getIrpf(), cuenta.calcularPorcentajeIRPF()));
            transaccionDAO.insertar(t);
            cuentaDAO.actualizar(cuenta);
            log("IRPF", String.format("IRPF aplicado a %s: %.2f€", cuenta.getNombreTitular(), cuenta.getIrpf()));
        }
        actualizarDashboard();
    }

    private void accionCO2() {
        try {
            double limite = parseInput(txtCO2);
            bce.establecerLimiteHuellaTotal(limite);
            cuentaDAO.actualizarTodas(bce.getCuentas());
            actualizarDashboard();
            log("CO₂", String.format("Límite de huella de carbono fijado a %.0f", limite));
        } catch (Exception e) {
            mostrarError("Error: " + e.getMessage());
        }
    }

    private void accionCaducidad() {
        try {
            String fechaStr = txtCaducidad.getText().trim();
            LocalDate fecha = LocalDate.parse(fechaStr, FMT_FECHA);
            bce.establecerCaducidadTotal(fecha);
            List<Transaccion> trans = new java.util.ArrayList<>();
            for (CuentaBancaria c : bce.getCuentas()) {
                trans.add(new Transaccion(c.getNumeroIBAN(), TipoTransaccion.CADUCIDAD, 0,
                        "Caducidad establecida: " + fechaStr));
            }
            transaccionDAO.insertarTodas(trans);
            cuentaDAO.actualizarTodas(bce.getCuentas());
            actualizarDashboard();
            log("CADUCIDAD", "Caducidad del dinero fijada a " + fechaStr);
        } catch (Exception e) {
            mostrarError("Formato de fecha inválido. Use dd/MM/yyyy");
        }
    }

    private void accionPrestar() {
        CuentaBancaria cuenta = getCuentaSeleccionada();
        if (cuenta == null) {
            mostrarError("Selecciona una cuenta");
            return;
        }
        try {
            double cantidad = parseInput(txtPrestamo);
            String fechaStr = txtFechaEntrega.getText().trim();
            LocalDate fecha = LocalDate.parse(fechaStr, FMT_FECHA);

            double prestado = bce.prestarDinero(cuenta, cantidad, fecha);
            if (prestado > 0) {
                Transaccion t = new Transaccion(cuenta.getNumeroIBAN(), TipoTransaccion.PRESTAMO, prestado,
                        "Préstamo concedido. Entrega: " + fechaStr);
                transaccionDAO.insertar(t);
                cuentaDAO.actualizar(cuenta);
                actualizarDashboard();
                log("PRÉSTAMO", String.format("Prestado %.2f€ a %s", prestado, cuenta.getNombreTitular()));
            } else {
                mostrarError("No se pudo conceder el préstamo");
            }
        } catch (Exception e) {
            mostrarError("Error: " + e.getMessage());
        }
    }

    private void accionDevolver() {
        CuentaBancaria cuenta = getCuentaSeleccionada();
        if (cuenta == null) {
            mostrarError("Selecciona una cuenta");
            return;
        }
        try {
            double cantidad = parseInput(txtPrestamo);
            String fechaStr = txtFechaEntrega.getText().trim();
            LocalDate fecha = LocalDate.parse(fechaStr, FMT_FECHA);

            double devuelto = bce.recuperarPrestamo(cuenta, cantidad, fecha);
            if (devuelto > 0) {
                Transaccion t = new Transaccion(cuenta.getNumeroIBAN(), TipoTransaccion.DEVOLUCION, devuelto,
                        String.format("Devolución de préstamo (%.2f€ + intereses)", cantidad));
                transaccionDAO.insertar(t);
                cuentaDAO.actualizar(cuenta);
                actualizarDashboard();
                log("DEVOLUCIÓN", String.format("Devuelto %.2f€ de %s", devuelto, cuenta.getNombreTitular()));
            } else {
                mostrarError("No se pudo procesar la devolución");
            }
        } catch (Exception e) {
            mostrarError("Error: " + e.getMessage());
        }
    }

    private void accionOperatividad(boolean operativa) {
        CuentaBancaria cuenta = getCuentaSeleccionada();
        if (cuenta == null) {
            // Aplicar a todas
            bce.cambiarOperatividadTotal(operativa);
            cuentaDAO.actualizarTodas(bce.getCuentas());
            log("OPERATIVIDAD", "Todas las cuentas: " + (operativa ? "OPERATIVA" : "NO OPERATIVA"));
        } else {
            bce.cambiarOperatividad(cuenta, operativa);
            cuentaDAO.actualizar(cuenta);
            log("OPERATIVIDAD", cuenta.getNombreTitular() + ": " + (operativa ? "OPERATIVA" : "NO OPERATIVA"));
        }
        actualizarDashboard();
    }

    private void crearNuevaCuenta() {
        String nombre = JOptionPane.showInputDialog(this, "Nombre del titular:");
        if (nombre == null || nombre.trim().isEmpty())
            return;

        String sexoStr = JOptionPane.showInputDialog(this, "Sexo (h/m):");
        if (sexoStr == null)
            return;
        char sexo = sexoStr.trim().isEmpty() ? 'h' : sexoStr.trim().charAt(0);

        String saldoStr = JOptionPane.showInputDialog(this, "Saldo inicial:");
        if (saldoStr == null)
            return;

        try {
            double saldo = Double.parseDouble(saldoStr.replace(",", "."));
            CuentaBancaria cuenta = new CuentaBancaria(nombre.trim(), sexo, saldo);
            bce.crearCuenta(cuenta);
            cuentaDAO.insertar(cuenta);

            Transaccion t = new Transaccion(cuenta.getNumeroIBAN(), TipoTransaccion.DEPOSITO, saldo,
                    "Cuenta creada con saldo inicial");
            transaccionDAO.insertar(t);

            actualizarDashboard();
            log("CUENTA", "Nueva cuenta creada: " + cuenta.getNombreTitular() + " (" + cuenta.getNumeroIBAN() + ")");
        } catch (NumberFormatException e) {
            mostrarError("Saldo inválido");
        }
    }

    private void eliminarCuenta(String iban) {
        int conf = JOptionPane.showConfirmDialog(this,
                "¿Seguro que quieres eliminar la cuenta " + iban + "?",
                "Confirmar eliminación", JOptionPane.YES_NO_OPTION);
        if (conf == JOptionPane.YES_OPTION) {
            CuentaBancaria cuenta = bce.buscarPorIBAN(iban);
            if (cuenta != null) {
                bce.eliminarCuenta(cuenta);
                cuentaDAO.eliminar(iban);
                actualizarDashboard();
                log("CUENTA", "Cuenta eliminada: " + iban);
            }
        }
    }

    // ======================== ACTUALIZACIÓN UI ========================

    private void actualizarDashboard() {
        lblBaseMonetaria.setText(String.format("%.2f €", bce.getBaseMonetaria()));
        lblReserva.setText(String.format("%.4f", bce.getCoeficienteReserva()));
        lblOfertaMonetaria.setText(String.format("%.2f €", bce.getOfertaMonetaria()));
        lblCuentas.setText(String.valueOf(bce.getCuentas().size()));
        actualizarComboCuentas();
        actualizarTablaCuentas();
    }

    private void actualizarComboCuentas() {
        comboCuentas.removeAllItems();
        comboCuentas.addItem("— Todas las cuentas —");
        for (CuentaBancaria c : bce.getCuentas()) {
            comboCuentas.addItem(c.getNombreTitular() + " (" + c.getNumeroIBAN() + ")");
        }
    }

    private void actualizarTablaCuentas() {
        if (modeloCuentas == null)
            return;
        modeloCuentas.setRowCount(0);
        for (CuentaBancaria c : bce.getCuentas()) {
            modeloCuentas.addRow(new Object[] {
                    c.getNumeroIBAN(),
                    c.getNombreTitular(),
                    c.getDni(),
                    String.format("%.2f €", c.getSaldo()),
                    String.format("%.2f%%", c.getTipoInteres()),
                    c.isOperativa() ? "✅ SÍ" : "❌ NO"
            });
        }
    }

    private void actualizarTablaTransacciones() {
        modeloTransacciones.setRowCount(0);
        List<Transaccion> trans = transaccionDAO.listarTodas();
        for (Transaccion t : trans) {
            modeloTransacciones.addRow(new Object[] {
                    t.getId(),
                    t.getCuentaIban(),
                    t.getTipo().getDescripcion(),
                    String.format("%.2f €", t.getImporte()),
                    t.getDescripcion(),
                    t.getFechaFormateada()
            });
        }
    }

    // ======================== SERVIDOR TCP ========================

    private void iniciarServidor() {
        threadPool = Executors.newFixedThreadPool(MAX_HILOS_CLIENTES);
        servidorActivo = true;

        Thread serverThread = new Thread(() -> {
            try {
                serverSocket = new ServerSocket(Protocolo.PUERTO);
                log("SERVIDOR", "Servidor CBDC iniciado en puerto " + Protocolo.PUERTO);
                while (servidorActivo) {
                    Socket clienteSocket = serverSocket.accept();
                    clientesConectados.add(clienteSocket);
                    threadPool.submit(() -> manejarCliente(clienteSocket));
                    log("CONEXIÓN", "Cliente conectado: " + clienteSocket.getRemoteSocketAddress());
                }
            } catch (IOException e) {
                if (servidorActivo) {
                    log("ERROR", "Error del servidor: " + e.getMessage());
                }
            }
        }, "CBDC-Server");
        serverThread.setDaemon(true);
        serverThread.start();
    }

    private void manejarCliente(Socket socket) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
                PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true)) {

            String linea;
            while ((linea = in.readLine()) != null) {
                Mensaje peticion = gson.fromJson(linea, Mensaje.class);
                Mensaje respuesta = procesarMensaje(peticion);
                out.println(gson.toJson(respuesta));
            }
        } catch (IOException e) {
            log("DESCONEXIÓN", "Cliente desconectado: " + socket.getRemoteSocketAddress());
        } finally {
            clientesConectados.remove(socket);
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * Procesa mensajes de clientes. Sincronizado sobre bce para evitar
     * race conditions entre múltiples hilos del thread pool.
     */
    private Mensaje procesarMensaje(Mensaje peticion) {
        String accion = peticion.getAccion();
        try {
            synchronized (bce) {
                return switch (accion) {
                    case Protocolo.REGISTRAR -> {
                        CuentaBancaria datos = gson.fromJson(peticion.getDatos(), CuentaBancaria.class);
                        CuentaBancaria nueva = new CuentaBancaria(datos.getNombreTitular(), datos.getSexo(),
                                datos.getSaldo());
                        bce.crearCuenta(nueva);
                        cuentaDAO.insertar(nueva);
                        SwingUtilities.invokeLater(this::actualizarDashboard);
                        log("REGISTRO", "Nuevo cliente: " + nueva.getNombreTitular());
                        yield Mensaje.exito(accion, gson.toJson(nueva));
                    }
                    case Protocolo.CONSULTAR_SALDO -> {
                        String iban = peticion.getDatos();
                        CuentaBancaria c = bce.buscarPorIBAN(iban);
                        yield c != null ? Mensaje.exito(accion, gson.toJson(c))
                                : Mensaje.error(accion, "Cuenta no encontrada");
                    }
                    case Protocolo.CONSULTAR_TRANSACCIONES -> {
                        String iban2 = peticion.getDatos();
                        List<Transaccion> trans = transaccionDAO.listarPorCuenta(iban2);
                        yield Mensaje.exito(accion, gson.toJson(trans));
                    }
                    case Protocolo.SINCRONIZAR -> {
                        String iban3 = peticion.getDatos();
                        CuentaBancaria c3 = bce.buscarPorIBAN(iban3);
                        yield c3 != null ? Mensaje.exito(accion, gson.toJson(c3))
                                : Mensaje.error(accion, "Cuenta no encontrada");
                    }
                    case Protocolo.DEPOSITAR -> {
                        var dataDep = com.google.gson.JsonParser.parseString(peticion.getDatos()).getAsJsonObject();
                        String ibanDep = dataDep.get("iban").getAsString();
                        double cantDep = dataDep.get("cantidad").getAsDouble();
                        CuentaBancaria cDep = bce.buscarPorIBAN(ibanDep);
                        if (cDep == null) {
                            yield Mensaje.error(accion, "Cuenta no encontrada");
                        } else {
                            cDep.depositar(cantDep);
                            cuentaDAO.actualizar(cDep);
                            Transaccion tDep = new Transaccion(ibanDep, TipoTransaccion.DEPOSITO, cantDep,
                                    "Ingreso desde cliente");
                            transaccionDAO.insertar(tDep);
                            SwingUtilities.invokeLater(this::actualizarDashboard);
                            log("DEPÓSITO", String.format("%.2f€ → %s", cantDep, cDep.getNombreTitular()));
                            yield Mensaje.exito(accion, gson.toJson(cDep));
                        }
                    }
                    case Protocolo.RETIRAR -> {
                        var dataRet = com.google.gson.JsonParser.parseString(peticion.getDatos()).getAsJsonObject();
                        String ibanRet = dataRet.get("iban").getAsString();
                        double cantRet = dataRet.get("cantidad").getAsDouble();
                        CuentaBancaria cRet = bce.buscarPorIBAN(ibanRet);
                        if (cRet == null) {
                            yield Mensaje.error(accion, "Cuenta no encontrada");
                        } else if (!cRet.isOperativa()) {
                            yield Mensaje.error(accion, "Cuenta no operativa");
                        } else if (!cRet.validarRetiro(cantRet)) {
                            yield Mensaje.error(accion, "Saldo insuficiente");
                        } else {
                            cRet.retirar(cantRet);
                            cuentaDAO.actualizar(cRet);
                            Transaccion tRet = new Transaccion(ibanRet, TipoTransaccion.RETIRO, cantRet,
                                    "Retiro desde cliente");
                            transaccionDAO.insertar(tRet);
                            SwingUtilities.invokeLater(this::actualizarDashboard);
                            log("RETIRO", String.format("%.2f€ ← %s", cantRet, cRet.getNombreTitular()));
                            yield Mensaje.exito(accion, gson.toJson(cRet));
                        }
                    }
                    case Protocolo.COMPRAR -> {
                        var dataCom = com.google.gson.JsonParser.parseString(peticion.getDatos()).getAsJsonObject();
                        String ibanCom = dataCom.get("iban").getAsString();
                        String nombreProd = dataCom.get("nombreProducto").getAsString();
                        double precioProd = dataCom.get("precio").getAsDouble();
                        double huellaProd = dataCom.get("huellaCarbono").getAsDouble();
                        CuentaBancaria cCom = bce.buscarPorIBAN(ibanCom);
                        if (cCom == null) {
                            yield Mensaje.error(accion, "Cuenta no encontrada");
                        } else {
                            try {
                                Producto prod = new Producto(precioProd, huellaProd, nombreProd);
                                cCom.realizarCompra(prod);
                                cuentaDAO.actualizar(cCom);
                                Transaccion tCom = new Transaccion(ibanCom, TipoTransaccion.COMPRA, precioProd,
                                        "Compra: " + nombreProd);
                                transaccionDAO.insertar(tCom);
                                SwingUtilities.invokeLater(this::actualizarDashboard);
                                log("COMPRA",
                                        String.format("%s compró %s (%.2f€)", cCom.getNombreTitular(), nombreProd,
                                                precioProd));
                                yield Mensaje.exito(accion, gson.toJson(cCom));
                            } catch (IllegalStateException ex) {
                                yield Mensaje.error(accion, ex.getMessage());
                            }
                        }
                    }
                    default -> Mensaje.error(accion, "Acción desconocida: " + accion);
                };
            }
        } catch (Exception e) {
            return Mensaje.error(accion, "Error: " + e.getMessage());
        }
    }

    private void detenerServidor() {
        servidorActivo = false;
        try {
            if (serverSocket != null)
                serverSocket.close();
            for (Socket s : clientesConectados) {
                try {
                    s.close();
                } catch (IOException ignored) {
                }
            }
            if (threadPool != null)
                threadPool.shutdownNow();
        } catch (IOException ignored) {
        }
    }

    // ======================== UTILIDADES UI ========================

    private JPanel crearSeccion(String titulo) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(PANEL);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDE, 1, true),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 200));

        JLabel lbl = new JLabel(titulo);
        lbl.setFont(FUENTE_BOLD);
        lbl.setForeground(TEXTO);
        lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(lbl);
        panel.add(Box.createVerticalStrut(6));

        return panel;
    }

    private JTextField crearCampoTexto(String placeholder) {
        JTextField tf = new JTextField();
        tf.setFont(FUENTE);
        tf.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        tf.setToolTipText(placeholder);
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
            Color original = color;

            @Override
            public void mouseEntered(MouseEvent e) {
                btn.setBackground(original.brighter());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                btn.setBackground(original);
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

    private void log(String categoria, String mensaje) {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        String linea = String.format("[%s] [%s] %s", ts, categoria, mensaje);
        SwingUtilities.invokeLater(() -> {
            if (logArea != null) {
                logArea.append(linea + "\n");
                logArea.setCaretPosition(logArea.getDocument().getLength());
            }
        });
        System.out.println(linea);
    }
}
