# PROYECTO CBDC — Plan de Refactorización Completa

Prototipo de **Moneda Digital de Banco Central (CBDC)** basado en Java. El Banco Central (servidor) controla todas las operaciones financieras de los bancos/clientes conectados. El proyecto actual es un prototipo funcional incompleto con múltiples problemas que se abordan a continuación.

## User Review Required

> [!IMPORTANT]
> **Decisiones de diseño clave que requieren tu aprobación:**
> 1. Se usará **Maven** como sistema de build para gestionar dependencias. ¿Prefieres Gradle?
> 2. Se propone **SQLite** (vía JDBC) como base de datos embebida. ¿Prefieres H2 u otra BD?
> 3. Se usará **FlatLaf** como look-and-feel moderno para Swing (tema oscuro profesional). Es la librería estándar de la industria para modernizar Swing.
> 4. El protocolo de comunicación se cambiará de DataOutputStream crudo a **JSON sobre TCP** (usando Gson). Esto hace los mensajes legibles y extensibles.
> 5. Se mantendrá la arquitectura **Swing + TCP Sockets** (no se migra a web). ¿Correcto?

## Análisis del Estado Actual

| Problema | Impacto |
|---|---|
| UI con `null` layout + posiciones absolutas | No escala, difícil de mantener |
| Sockets crudos con `DataOutputStream` | Frágil, no extensible |
| Sin base de datos | Se pierde todo al cerrar |
| Bug en `establecerTramosIrpf()` — usa `else if` en vez de `if` descendente | IRPF se calcula mal |
| `ServerSocket` se cierra dentro del `while(true)` | El servidor solo atiende 1 cliente |
| `Lista_Transacciones_CBDC` vacía | No muestra nada |
| Constructor de `Banco_Central_CBDC` no valida coeficiente | Puede ser 0 (división por cero) |
| Clase monolítica del servidor (570 líneas en constructor) | Difícil de mantener |

---

## Proposed Changes

### 1. Migración a Maven

#### [NEW] [pom.xml](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/pom.xml)

Estructura Maven estándar con dependencias:
- `org.xerial:sqlite-jdbc:3.45.1.0` — Driver JDBC para SQLite
- `com.formdev:flatlaf:3.4` — Look-and-feel moderno para Swing
- `com.google.code.gson:gson:2.10.1` — Serialización JSON

Se reorganizará `src/` a `src/main/java/` y los recursos a `src/main/resources/`.

---

### 2. Capa de Persistencia (SQLite)

#### [NEW] [DatabaseManager.java](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/src/main/java/cbdc/db/DatabaseManager.java)

Singleton que gestiona la conexión SQLite y crea las tablas:

```sql
CREATE TABLE IF NOT EXISTS cuentas (
    iban TEXT PRIMARY KEY,
    numero_cuenta TEXT UNIQUE NOT NULL,
    nombre_titular TEXT NOT NULL,
    dni TEXT UNIQUE NOT NULL,
    sexo CHAR(1) NOT NULL,
    saldo REAL DEFAULT 0,
    irpf REAL DEFAULT 0,
    tipo_interes REAL DEFAULT 0,
    limite_huella_carbono REAL DEFAULT 0,
    operativa INTEGER DEFAULT 1,
    comunitario INTEGER DEFAULT 1,
    es_prestado INTEGER DEFAULT 0,
    caducidad TEXT,
    fecha_creacion TEXT DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS transacciones (
    id TEXT PRIMARY KEY,
    cuenta_iban TEXT NOT NULL,
    tipo TEXT NOT NULL,  -- 'EMISION', 'RETIRO', 'TRANSFERENCIA', 'COMPRA', 'PRESTAMO', 'DEVOLUCION', 'IRPF', 'INTERES'
    importe REAL NOT NULL,
    descripcion TEXT,
    fecha TEXT DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (cuenta_iban) REFERENCES cuentas(iban)
);

CREATE TABLE IF NOT EXISTS productos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    nombre TEXT NOT NULL,
    precio REAL NOT NULL,
    huella_carbono REAL NOT NULL,
    empresa TEXT,
    transaccion_id TEXT,
    FOREIGN KEY (transaccion_id) REFERENCES transacciones(id)
);

CREATE TABLE IF NOT EXISTS configuracion_bce (
    clave TEXT PRIMARY KEY,
    valor REAL NOT NULL,
    actualizado TEXT DEFAULT CURRENT_TIMESTAMP
);
```

#### [NEW] [CuentaDAO.java](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/src/main/java/cbdc/db/CuentaDAO.java)
CRUD de cuentas bancarias.

#### [NEW] [TransaccionDAO.java](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/src/main/java/cbdc/db/TransaccionDAO.java)
Registra y consulta todas las transacciones.

---

### 3. Modelo de Dominio Refactorizado

#### [MODIFY] [BancoCentral.java](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/src/main/java/cbdc/model/BancoCentral.java)
- Se renombra de `Banco_Central_CBDC` → `BancoCentral` (convenciones Java)
- Se corrige `establecerTramosIrpf()` (bug de `else if`)
- Validación del coeficiente de caja en constructor (> 0 y < 1)
- Todas las operaciones persisten en SQLite vía DAOs

#### [MODIFY] [CuentaBancaria.java](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/src/main/java/cbdc/model/CuentaBancaria.java)
Se renombra de `Cuenta_bancaria_CBDC`. Se eliminan dependencias con `JOptionPane` del modelo (separación MVC).

#### [MODIFY] [Transaccion.java](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/src/main/java/cbdc/model/Transaccion.java)
Se añade campo `tipo` (enum: EMISION, RETIRO, TRANSFERENCIA, etc.) y `fecha`.

#### [MODIFY] [Producto.java](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/src/main/java/cbdc/model/Producto.java)

---

### 4. Comunicación Servidor-Cliente

#### [MODIFY] [ServidorCBDC.java](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/src/main/java/cbdc/server/ServidorCBDC.java)
- **Un solo ServerSocket** en un puerto (ej. 9999) en vez de 10 puertos distintos
- Protocolo JSON: el cliente envía `{"accion": "EMITIR", "datos": {...}}` y el servidor responde
- Thread pool (`ExecutorService`) para manejar múltiples clientes concurrentes
- Toda acción se registra en la BD

#### [MODIFY] [ClienteCBDC.java](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/src/main/java/cbdc/client/ClienteCBDC.java)
- Se conecta a un solo puerto
- Envía/recibe mensajes JSON
- Actualización automática de datos en la UI

---

### 5. GUI Moderna con FlatLaf

Se rediseñan las interfaces Swing con:
- **FlatLaf Dark** theme profesional (paleta oscura tipo fintech)
- `MigLayout` o `GridBagLayout` para layouts responsivos
- Paneles con bordes redondeados y sombras
- Colores de acento: azul BCE (#003399) y dorado (#FFD700)
- Tipografía Inter (o Segoe UI como fallback)
- Tablas (`JTable`) para transacciones con alternancia de colores
- Iconos SVG para los botones

#### Servidor — Panel de control BCE:
- Dashboard con indicadores (Base Monetaria, Reservas, Oferta Monetaria)
- Panel de acciones agrupadas por categoría (Emisión, Política, Cuentas)
- Tabla en vivo de cuentas conectadas
- Log de actividad en tiempo real

#### Cliente — Interfaz bancaria:
- Cabecera con datos de la cuenta
- Panel de saldo prominente
- Tabla de transacciones con filtros
- Botones de acción estilizados
- Panel de productos comprados

---

### 6. Completar Lista de Transacciones

#### [MODIFY] [ListaTransacciones.java](file:///d:/INFORMATICA/DATA%20SCIENCE/Data-Science-TBB-master/SCRIPTS/Proyectos/PROYECTO_CBDC/src/main/java/cbdc/ui/ListaTransacciones.java)
Actualmente vacía. Se implementará con:
- `JTable` con columnas: ID, Fecha, Tipo, Importe, Descripción
- Filtro por tipo de transacción
- Exportar a CSV
- Datos cargados desde SQLite

---

## Estructura de Directorios Final

```
PROYECTO_CBDC/
├── pom.xml
├── src/main/java/cbdc/
│   ├── model/
│   │   ├── BancoCentral.java
│   │   ├── CuentaBancaria.java
│   │   ├── Transaccion.java
│   │   ├── Producto.java
│   │   └── TipoTransaccion.java       [NEW enum]
│   ├── db/
│   │   ├── DatabaseManager.java        [NEW]
│   │   ├── CuentaDAO.java              [NEW]
│   │   └── TransaccionDAO.java         [NEW]
│   ├── server/
│   │   ├── ServidorCBDC.java           (refactored)
│   │   └── ServidorUI.java             [NEW - GUI del servidor]
│   ├── client/
│   │   ├── ClienteCBDC.java            (refactored)
│   │   └── ClienteUI.java             [NEW - GUI del cliente]
│   ├── net/
│   │   ├── Mensaje.java                [NEW - protocolo JSON]
│   │   └── Protocolo.java              [NEW - constantes de acciones]
│   └── util/
│       └── IBANGenerator.java          [NEW]
├── src/main/resources/
│   └── images/
│       ├── euro.png
│       ├── ecb_logo.jpg
│       └── banco_euro.png
└── cbdc.db                             (generada en runtime)
```

## Verification Plan

### Automated Tests
1. Compilar:
   ```bash
   cd "d:\INFORMATICA\DATA SCIENCE\Data-Science-TBB-master\SCRIPTS\Proyectos\PROYECTO_CBDC"
   mvn clean compile
   ```
2. Empaquetar y ejecutar:
   ```bash
   mvn package -DskipTests
   java -jar target/cbdc-server.jar
   java -jar target/cbdc-client.jar
   ```

### Manual / Browser Tests
1. **Servidor arranca** → Se crea la BD SQLite automáticamente
2. **Emitir dinero** → Las cuentas reciben el saldo y se registra en BD
3. **Cambiar tipo de interés** → Se aplica a todas las cuentas
4. **Prestar dinero** → Se registra como transacción con fecha de entrega
5. **Aplicar IRPF** → Se calcula correctamente por tramos
6. **Cambiar operatividad** → El cliente no puede operar si está bloqueado
7. **Ver transacciones** → La tabla muestra un historial completo
8. **Reiniciar la app** → Los datos persisten en SQLite
