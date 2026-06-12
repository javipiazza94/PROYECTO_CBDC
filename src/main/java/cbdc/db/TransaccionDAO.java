package cbdc.db;

import cbdc.model.Transaccion;
import cbdc.model.TipoTransaccion;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object para las transacciones.
 */
public class TransaccionDAO {

    private final DatabaseManager db;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public TransaccionDAO() {
        this.db = DatabaseManager.getInstancia();
    }

    public void insertar(Transaccion t) {
        String sql = """
                    INSERT INTO transacciones (id, cuenta_iban, tipo, importe, descripcion, fecha)
                    VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = db.getConexion().prepareStatement(sql)) {
            ps.setString(1, t.getId());
            ps.setString(2, t.getCuentaIban());
            ps.setString(3, t.getTipo().name());
            ps.setDouble(4, t.getImporte());
            ps.setString(5, t.getDescripcion());
            ps.setString(6, t.getFecha().format(FMT));
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[TransaccionDAO] Error insertando: " + e.getMessage());
        }
    }

    public List<Transaccion> listarPorCuenta(String cuentaIban) {
        List<Transaccion> lista = new ArrayList<>();
        String sql = "SELECT * FROM transacciones WHERE cuenta_iban=? ORDER BY fecha DESC";
        try (PreparedStatement ps = db.getConexion().prepareStatement(sql)) {
            ps.setString(1, cuentaIban);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapear(rs));
                }
            }
        } catch (SQLException e) {
            System.err.println("[TransaccionDAO] Error listando: " + e.getMessage());
        }
        return lista;
    }

    public List<Transaccion> listarTodas() {
        List<Transaccion> lista = new ArrayList<>();
        try (Statement st = db.getConexion().createStatement();
                ResultSet rs = st.executeQuery("SELECT * FROM transacciones ORDER BY fecha DESC")) {
            while (rs.next()) {
                lista.add(mapear(rs));
            }
        } catch (SQLException e) {
            System.err.println("[TransaccionDAO] Error listando: " + e.getMessage());
        }
        return lista;
    }

    public List<Transaccion> listarPorTipo(TipoTransaccion tipo) {
        List<Transaccion> lista = new ArrayList<>();
        String sql = "SELECT * FROM transacciones WHERE tipo=? ORDER BY fecha DESC";
        try (PreparedStatement ps = db.getConexion().prepareStatement(sql)) {
            ps.setString(1, tipo.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapear(rs));
                }
            }
        } catch (SQLException e) {
            System.err.println("[TransaccionDAO] Error: " + e.getMessage());
        }
        return lista;
    }

    public int contarTransacciones() {
        try (Statement st = db.getConexion().createStatement();
                ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM transacciones")) {
            if (rs.next())
                return rs.getInt(1);
        } catch (SQLException e) {
            System.err.println("[TransaccionDAO] Error: " + e.getMessage());
        }
        return 0;
    }

    public double sumarImportesPorTipo(TipoTransaccion tipo) {
        String sql = "SELECT COALESCE(SUM(importe), 0) FROM transacciones WHERE tipo=?";
        try (PreparedStatement ps = db.getConexion().prepareStatement(sql)) {
            ps.setString(1, tipo.name());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next())
                    return rs.getDouble(1);
            }
        } catch (SQLException e) {
            System.err.println("[TransaccionDAO] Error: " + e.getMessage());
        }
        return 0;
    }

    /**
     * Inserta múltiples transacciones en una sola transacción de BD (batch).
     */
    public void insertarTodas(List<Transaccion> transacciones) {
        String sql = """
                    INSERT INTO transacciones (id, cuenta_iban, tipo, importe, descripcion, fecha)
                    VALUES (?, ?, ?, ?, ?, ?)
                """;
        java.sql.Connection con = db.getConexion();
        try {
            con.setAutoCommit(false);
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                for (Transaccion t : transacciones) {
                    ps.setString(1, t.getId());
                    ps.setString(2, t.getCuentaIban());
                    ps.setString(3, t.getTipo().name());
                    ps.setDouble(4, t.getImporte());
                    ps.setString(5, t.getDescripcion());
                    ps.setString(6, t.getFecha().format(FMT));
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            con.commit();
        } catch (SQLException e) {
            System.err.println("[TransaccionDAO] Error en batch insert: " + e.getMessage());
            try {
                con.rollback();
            } catch (SQLException ex) {
                /* ignore */ }
        } finally {
            try {
                con.setAutoCommit(true);
            } catch (SQLException ex) {
                /* ignore */ }
        }
    }

    private Transaccion mapear(ResultSet rs) throws SQLException {
        Transaccion t = new Transaccion();
        t.setId(rs.getString("id"));
        t.setCuentaIban(rs.getString("cuenta_iban"));
        try {
            t.setTipo(TipoTransaccion.valueOf(rs.getString("tipo")));
        } catch (IllegalArgumentException e) {
            t.setTipo(TipoTransaccion.DEPOSITO);
        }
        t.setImporte(rs.getDouble("importe"));
        t.setDescripcion(rs.getString("descripcion"));
        String fechaStr = rs.getString("fecha");
        if (fechaStr != null && !fechaStr.isEmpty()) {
            try {
                // Intentar formato estándar
                t.setFecha(LocalDateTime.parse(fechaStr, FMT));
            } catch (Exception e1) {
                try {
                    // Intentar formato ISO (por si acaso)
                    t.setFecha(LocalDateTime.parse(fechaStr.replace(" ", "T")));
                } catch (Exception e2) {
                    t.setFecha(LocalDateTime.now());
                }
            }
        }
        return t;
    }
}
