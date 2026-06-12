# 🏦 CBDC — Prototipo de Moneda Digital de Banco Central

Prototipo funcional de una **Central Bank Digital Currency (CBDC)** implementado en Java. Permite simular la emisión, distribución y gestión de dinero digital por un Banco Central, con cuentas bancarias conectadas en tiempo real.

---

## 📸 Características

| Módulo | Descripción |
|---|---|
| **Panel BCE (Servidor)** | Dashboard con KPIs monetarios, emisión/eliminación de dinero, tipo de interés, IRPF por tramos, límite CO₂, préstamos, caducidad, operatividad |
| **Cliente Bancario** | Vista de cuenta con saldo, operaciones (ingreso, retiro, compra), historial de transacciones |
| **Persistencia** | SQLite embebida con 4 tablas (cuentas, transacciones, productos, configuración) |
| **Comunicación** | TCP/JSON en un solo puerto (9999), protocolo de mensajes estructurado |
| **UI moderna** | Swing + FlatLaf Dark — diseño profesional tipo fintech |

---

## 🛠️ Tecnologías

- **Java 17** (LTS)
- **Swing** + [FlatLaf 3.4](https://www.formdev.com/flatlaf/) — Look & feel moderno
- **SQLite** vía [xerial/sqlite-jdbc](https://github.com/xerial/sqlite-jdbc) — Base de datos embebida
- **Gson** — Serialización JSON para comunicación TCP
- **Arquitectura**: Servidor-Cliente TCP con patrón MVC

---

## 📁 Estructura del Proyecto

```
PROYECTO_CBDC/
├── pom.xml                           Maven (referencia)
├── run.ps1                           Script compilar + ejecutar
├── lib/                              Dependencias JAR
│   ├── sqlite-jdbc-3.45.1.0.jar
│   ├── flatlaf-3.4.jar
│   ├── gson-2.10.1.jar
│   ├── slf4j-api-2.0.9.jar
│   └── slf4j-nop-2.0.9.jar
├── src/main/java/cbdc/
│   ├── model/                        Dominio
│   │   ├── BancoCentral.java
│   │   ├── CuentaBancaria.java
│   │   ├── Transaccion.java
│   │   ├── Producto.java
│   │   └── TipoTransaccion.java
│   ├── db/                           Persistencia
│   │   ├── DatabaseManager.java
│   │   ├── CuentaDAO.java
│   │   └── TransaccionDAO.java
│   ├── net/                          Protocolo
│   │   ├── Mensaje.java
│   │   ├── Protocolo.java
│   │   └── GsonFactory.java
│   ├── server/
│   │   └── ServidorCBDC.java         Panel de control BCE
│   └── client/
│       └── ClienteCBDC.java          Cuenta bancaria
└── src/main/resources/images/        Logos e iconos
```

---

## 🚀 Cómo Ejecutar

### Requisitos
- **JDK 17** instalado en `C:\Program Files\Java\jdk-17`

### Pasos

```powershell
# 1. Clonar el repositorio
git clone https://github.com/javipiazza94/PROYECTO_CBDC.git
cd PROYECTO_CBDC

# 2. Arrancar el servidor (Banco Central)
.\run.ps1 servidor

# 3. En otra terminal, arrancar un cliente
.\run.ps1 cliente
```

> **Importante:** Arranca siempre el servidor **antes** que los clientes. Se pueden abrir múltiples clientes simultáneamente.

---

## 💶 Operaciones Disponibles

### Desde el BCE (Servidor)
- 💰 **Emitir / Eliminar dinero** — distribuye a todas las cuentas
- 📊 **Fijar tipo de interés** — se aplica globalmente
- 🏛️ **Aplicar IRPF por tramos** — cálculo acumulativo correcto
- 🌍 **Establecer límite CO₂** — restricción de huella de carbono
- ⏳ **Caducidad del dinero** — fecha de expiración
- 🤝 **Préstamos** — conceder y recuperar con intereses
- 🔒 **Operatividad** — bloquear/desbloquear cuentas

### Desde el Cliente
- 💰 **Ingresar dinero**
- 💸 **Retirar dinero**
- 🛒 **Comprar productos** — con control de huella CO₂
- 🔄 **Sincronización automática** cada 5 segundos con el BCE

---

## 🐛 Bugs Corregidos (respecto al código original)

| Bug | Solución |
|---|---|
| IRPF con `else if` ascendente | Corregido con `if` descendente acumulativo |
| `ServerSocket` se cerraba en cada iteración | Un solo socket persistente + thread pool |
| 10 puertos TCP distintos | Puerto único (9999) con protocolo JSON |
| `coeficiente_caja = 0` → división por cero | Validación `(0, 1)` exclusivo |
| `JOptionPane` dentro del modelo | Separación MVC completa |
| `aplicarTipoInteres()` duplicaba interés | Corregido para aplicar una sola vez |

---

## 📐 Arquitectura

```
┌──────────────────┐         TCP/JSON          ┌──────────────────┐
│  ServidorCBDC    │◄─────── Puerto 9999 ──────►│  ClienteCBDC     │
│  (Banco Central) │                            │  (Cuenta)        │
│                  │  ┌──────────────────────┐  │                  │
│  ┌─────────┐     │  │  Protocolo:          │  │  ┌─────────┐    │
│  │ BancoCen│     │  │  REGISTRAR           │  │  │  Saldo   │    │
│  │ tral    │     │  │  SINCRONIZAR         │  │  │  Info    │    │
│  └─────────┘     │  │  DEPOSITAR           │  │  │  Ops     │    │
│  ┌─────────┐     │  │  RETIRAR             │  │  └─────────┘    │
│  │  SQLite │     │  │  COMPRAR             │  │                  │
│  │  cbdc.db│     │  │  CONSULTAR_SALDO     │  │  Sin BD local    │
│  └─────────┘     │  │  CONSULTAR_TRANS.    │  │  (puro cliente)  │
└──────────────────┘  └──────────────────────┘  └──────────────────┘
```

---

## 📄 Licencia

Proyecto académico — Prototipo de CBDC.

---

*Desarrollado por Javier Puente Piazza*
