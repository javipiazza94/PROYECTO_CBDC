package cbdc.db;

import java.sql.*;
import java.nio.file.Paths;

/**
 * Singleton que gestiona la conexión a SQLite y la creación de tablas.
 */
public class DatabaseManager {

    private static DatabaseManager instancia;
    private Connection conexion;
    private final String dbPath;

    private DatabaseManager(String rutaBD) {
        this.dbPath = rutaBD;
        conectar();
        crearTablas();
    }

    public static synchronized DatabaseManager getInstancia() {
        if (instancia == null) {
            // BD en el directorio de trabajo
            String ruta = Paths.get(System.getProperty("user.dir"), "cbdc.db").toString();
            instancia = new DatabaseManager(ruta);
        }
        return instancia;
    }

    public static synchronized DatabaseManager getInstancia(String rutaBD) {
        if (instancia == null) {
            instancia = new DatabaseManager(rutaBD);
        }
        return instancia;
    }

    private void conectar() {
        try {
            // Cargar driver explícitamente
            Class.forName("org.sqlite.JDBC");
            conexion = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
            conexion.setAutoCommit(true);
            // Habilitar WAL para mejor rendimiento concurrente
            try (Statement stmt = conexion.createStatement()) {
                stmt.execute("PRAGMA journal_mode=WAL");
                stmt.execute("PRAGMA foreign_keys=ON");
                stmt.execute("PRAGMA busy_timeout=5000");
            }
            System.out.println("[DB] Conectado a SQLite: " + dbPath);
        } catch (SQLException | ClassNotFoundException e) {
            System.err.println("[DB] Error al conectar: " + e.getMessage());
            throw new RuntimeException("No se pudo conectar a la base de datos", e);
        }
    }

    private void crearTablas() {
        String[] ddl = {
                """
                        CREATE TABLE IF NOT EXISTS cuentas (
                            iban TEXT PRIMARY KEY,
                            numero_cuenta TEXT UNIQUE NOT NULL,
                            nombre_titular TEXT NOT NULL,
                            dni TEXT UNIQUE NOT NULL,
                            sexo CHAR(1) NOT NULL DEFAULT 'h',
                            saldo REAL DEFAULT 0,
                            irpf REAL DEFAULT 0,
                            tipo_interes REAL DEFAULT 0,
                            limite_huella_carbono REAL DEFAULT 0,
                            operativa INTEGER DEFAULT 1,
                            bloqueada_bce INTEGER DEFAULT 0,
                            comunitario INTEGER DEFAULT 1,
                            es_prestado INTEGER DEFAULT 0,
                            caducidad TEXT,
                            fecha_creacion TEXT DEFAULT (datetime('now','localtime'))
                        )
                        """,
                """
                        CREATE TABLE IF NOT EXISTS transacciones (
                            id TEXT PRIMARY KEY,
                            cuenta_iban TEXT NOT NULL,
                            tipo TEXT NOT NULL,
                            importe REAL NOT NULL,
                            descripcion TEXT,
                            fecha TEXT DEFAULT (datetime('now','localtime')),
                            FOREIGN KEY (cuenta_iban) REFERENCES cuentas(iban)
                        )
                        """,
                """
                        CREATE TABLE IF NOT EXISTS productos (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            nombre TEXT NOT NULL,
                            precio REAL NOT NULL,
                            huella_carbono REAL NOT NULL,
                            empresa TEXT,
                            cuenta_iban TEXT,
                            transaccion_id TEXT,
                            FOREIGN KEY (cuenta_iban) REFERENCES cuentas(iban),
                            FOREIGN KEY (transaccion_id) REFERENCES transacciones(id)
                        )
                        """,
                """
                        CREATE TABLE IF NOT EXISTS configuracion_bce (
                            clave TEXT PRIMARY KEY,
                            valor REAL NOT NULL,
                            actualizado TEXT DEFAULT (datetime('now','localtime'))
                        )
                        """,
                // Índices para búsquedas rápidas
                "CREATE INDEX IF NOT EXISTS idx_trans_cuenta ON transacciones(cuenta_iban)",
                "CREATE INDEX IF NOT EXISTS idx_trans_fecha ON transacciones(fecha)",
                "CREATE INDEX IF NOT EXISTS idx_trans_tipo ON transacciones(tipo)",
                "CREATE INDEX IF NOT EXISTS idx_cuentas_dni ON cuentas(dni)",
                "CREATE INDEX IF NOT EXISTS idx_cuentas_nombre ON cuentas(nombre_titular)"
        };

        try (Statement stmt = conexion.createStatement()) {
            for (String sql : ddl) {
                stmt.execute(sql.trim());
            }
            System.out.println("[DB] Tablas creadas/verificadas correctamente");
        } catch (SQLException e) {
            System.err.println("[DB] Error creando tablas: " + e.getMessage());
            throw new RuntimeException("Error al crear tablas", e);
        }
    }

    public synchronized Connection getConexion() {
        try {
            if (conexion == null || conexion.isClosed()) {
                conectar();
            }
        } catch (SQLException e) {
            conectar();
        }
        return conexion;
    }

    public void cerrar() {
        try {
            if (conexion != null && !conexion.isClosed()) {
                conexion.close();
                System.out.println("[DB] Conexión cerrada");
            }
        } catch (SQLException e) {
            System.err.println("[DB] Error al cerrar: " + e.getMessage());
        }
    }
}
