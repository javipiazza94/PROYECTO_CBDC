package cbdc.db;

import cbdc.model.CuentaBancaria;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object para las cuentas bancarias.
 */
public class CuentaDAO {

    private final DatabaseManager db;

    public CuentaDAO() {
        this.db = DatabaseManager.getInstancia();
    }

    public void insertar(CuentaBancaria cuenta) {
        String sql = """
                    INSERT OR REPLACE INTO cuentas
                    (iban, numero_cuenta, nombre_titular, dni, sexo, saldo, irpf, tipo_interes,
                     limite_huella_carbono, operativa, bloqueada_bce, comunitario, es_prestado, caducidad)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = db.getConexion().prepareStatement(sql)) {
            ps.setString(1, cuenta.getNumeroIBAN());
            ps.setString(2, cuenta.getNumeroCuenta());
            ps.setString(3, cuenta.getNombreTitular());
            ps.setString(4, cuenta.getDni());
            ps.setString(5, String.valueOf(cuenta.getSexo()));
            ps.setDouble(6, cuenta.getSaldo());
            ps.setDouble(7, cuenta.getIrpf());
            ps.setDouble(8, cuenta.getTipoInteres());
            ps.setDouble(9, cuenta.getLimiteHuellaCarbono());
            ps.setInt(10, cuenta.isOperativa() ? 1 : 0);
            ps.setInt(11, cuenta.isBloqueadaBCE() ? 1 : 0);
            ps.setInt(12, cuenta.isComunitario() ? 1 : 0);
            ps.setInt(13, cuenta.isEsPrestado() ? 1 : 0);
            ps.setString(14, cuenta.getCaducidad() != null ? cuenta.getCaducidad().toString() : null);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[CuentaDAO] Error insertando cuenta: " + e.getMessage());
        }
    }

    public void actualizar(CuentaBancaria cuenta) {
        String sql = """
                    UPDATE cuentas SET
                        nombre_titular=?, saldo=?, irpf=?, tipo_interes=?,
                        limite_huella_carbono=?, operativa=?, comunitario=?,
                        es_prestado=?, caducidad=?
                    WHERE iban=?
                """;
        try (PreparedStatement ps = db.getConexion().prepareStatement(sql)) {
            ps.setString(1, cuenta.getNombreTitular());
            ps.setDouble(2, cuenta.getSaldo());
            ps.setDouble(3, cuenta.getIrpf());
            ps.setDouble(4, cuenta.getTipoInteres());
            ps.setDouble(5, cuenta.getLimiteHuellaCarbono());
            ps.setInt(6, cuenta.isOperativa() ? 1 : 0);
            ps.setInt(7, cuenta.isBloqueadaBCE() ? 1 : 0);
            ps.setInt(8, cuenta.isComunitario() ? 1 : 0);
            ps.setInt(9, cuenta.isEsPrestado() ? 1 : 0);
            ps.setString(10, cuenta.getCaducidad() != null ? cuenta.getCaducidad().toString() : null);
            ps.setString(11, cuenta.getNumeroIBAN());
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[CuentaDAO] Error actualizando cuenta: " + e.getMessage());
        }
    }

    public void eliminar(String iban) {
        try (PreparedStatement ps = db.getConexion().prepareStatement("DELETE FROM cuentas WHERE iban=?")) {
            ps.setString(1, iban);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[CuentaDAO] Error eliminando cuenta: " + e.getMessage());
        }
    }

    public CuentaBancaria buscarPorIBAN(String iban) {
        String sql = "SELECT * FROM cuentas WHERE iban=?";
        try (PreparedStatement ps = db.getConexion().prepareStatement(sql)) {
            ps.setString(1, iban);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next())
                    return mapear(rs);
            }
        } catch (SQLException e) {
            System.err.println("[CuentaDAO] Error buscando: " + e.getMessage());
        }
        return null;
    }

    public List<CuentaBancaria> listarTodas() {
        List<CuentaBancaria> lista = new ArrayList<>();
        try (Statement st = db.getConexion().createStatement();
                ResultSet rs = st.executeQuery("SELECT * FROM cuentas ORDER BY nombre_titular")) {
            while (rs.next()) {
                lista.add(mapear(rs));
            }
        } catch (SQLException e) {
            System.err.println("[CuentaDAO] Error listando: " + e.getMessage());
        }
        return lista;
    }

    public int contarCuentas() {
        try (Statement st = db.getConexion().createStatement();
                ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM cuentas")) {
            if (rs.next())
                return rs.getInt(1);
        } catch (SQLException e) {
            System.err.println("[CuentaDAO] Error contando: " + e.getMessage());
        }
        return 0;
    }

    /**
     * Actualiza múltiples cuentas en una sola transacción (batch).
     */
    public void actualizarTodas(List<CuentaBancaria> cuentas) {
        String sql = """
                    UPDATE cuentas SET
                        nombre_titular=?, saldo=?, irpf=?, tipo_interes=?,
                        limite_huella_carbono=?, operativa=?, comunitario=?,
                        es_prestado=?, caducidad=?
                    WHERE iban=?
                """;
        Connection con = db.getConexion();
        try {
            con.setAutoCommit(false);
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                for (CuentaBancaria c : cuentas) {
                    ps.setString(1, c.getNombreTitular());
                    ps.setDouble(2, c.getSaldo());
                    ps.setDouble(3, c.getIrpf());
                    ps.setDouble(4, c.getTipoInteres());
                    ps.setDouble(5, c.getLimiteHuellaCarbono());
                    ps.setInt(6, c.isOperativa() ? 1 : 0);
                    ps.setInt(7, c.isBloqueadaBCE() ? 1 : 0);
                    ps.setInt(8, c.isComunitario() ? 1 : 0);
                    ps.setInt(9, c.isEsPrestado() ? 1 : 0);
                    ps.setString(10, c.getCaducidad() != null ? c.getCaducidad().toString() : null);
                    ps.setString(11, c.getNumeroIBAN());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            con.commit();
        } catch (SQLException e) {
            System.err.println("[CuentaDAO] Error en batch update: " + e.getMessage());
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

    private CuentaBancaria mapear(ResultSet rs) throws SQLException {
        CuentaBancaria c = new CuentaBancaria();
        c.setNumeroIBAN(rs.getString("iban"));
        c.setNumeroCuenta(rs.getString("numero_cuenta"));
        c.setNombreTitular(rs.getString("nombre_titular"));
        c.setDni(rs.getString("dni"));
        String sexoStr = rs.getString("sexo");
        c.setSexo(sexoStr != null && !sexoStr.isEmpty() ? sexoStr.charAt(0) : 'h');
        c.setSaldo(rs.getDouble("saldo"));
        c.setIrpf(rs.getDouble("irpf"));
        c.setTipoInteres(rs.getDouble("tipo_interes"));
        c.setLimiteHuellaCarbono(rs.getDouble("limite_huella_carbono"));
        c.setBloqueadaBCE(rs.getInt("bloqueada_bce") == 1);
        c.setComunitario(rs.getInt("comunitario") == 1);
        c.setEsPrestado(rs.getInt("es_prestado") == 1);
        String cad = rs.getString("caducidad");
        if (cad != null && !cad.isEmpty()) {
            c.setCaducidad(LocalDate.parse(cad));
        }
        c.actualizarEstadoOperativo(); // Asegurar que 'operativa' se calcule bien
        return c;
    }
}
