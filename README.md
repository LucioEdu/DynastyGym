# Dynasty Gym — Aplicación Android 100% Funcional con Firebase

Proyecto Android construido con **Kotlin**, **Jetpack Compose**, **Firebase Authentication** y **Cloud Firestore** (`project_id: dynastygym-2bae3`), cumpliendo las 26 Historias de Usuario del Backlog **APF.2**.

## Requisitos y ejecución
1. Descomprime `DynastyGymAndroid_Firebase.zip`.
2. Abre la carpeta `DynastyGymAndroid` en **Android Studio** (Koala o posterior, JDK 17, Android SDK 35).
3. Espera a que termine `Gradle Sync`.
4. Asegúrate de tener habilitados en tu consola de Firebase (`dynastygym-2bae3`):
   - **Authentication → Sign-in method → Correo electrónico/contraseña** (Habilitado).
   - **Firestore Database** creada (puedes usar las reglas incluidas en `firestore.rules`).
5. Ejecuta la aplicación en emulador o dispositivo físico (Android 7.0 / API 24+).

## Cuentas y roles
- **Cliente:** Regístrate directamente desde la pantalla de inicio con correo y contraseña. Se crea automáticamente tu perfil en `users/{uid}` y tu ficha de socio en `members`.
- **Empleado:** Activa el interruptor *"Registrarme como empleado"* e ingresa el código `DYNASTY2026` (o asigna `"role": "empleado"` en el documento `users/{uid}` en Firestore).

## Cumplimiento del Backlog de Historias de Usuario (HU-01 a HU-26)
- **HU-01 / HU-02:** Inicio de sesión, registro, recuperación de contraseña y persistencia de sesión mediante **Firebase Auth**, redirigiendo automáticamente a la interfaz de **Empleado** o **Cliente** según su rol en Firestore.
- **HU-03:** Búsqueda instantánea de socios por nombre, ID numérico (`#1001`), teléfono o correo.
- **HU-04:** Control de acceso al gimnasio validando membresía activa (por búsqueda o código QR) y guardando bitácora en `access_logs`.
- **HU-05 / HU-06:** Consulta en tiempo real del estado de suscripción (`Activa`, `Próxima a vencer`, `Vencida`) y cálculo exacto de **días restantes**.
- **HU-07:** Generación de **código QR estándar escaneable** (`QrCodeGenerator`) e identificador único del socio.
- **HU-08 / HU-09 / HU-10:** Alta, filtrado (Todos, Activos, Próximos a vencer, Inactivos/Vencidos), edición y eliminación de socios en Firestore (`members`).
- **HU-11:** Administración y renovación de planes de membresía (`Mensual`, `Trimestral`, `Semestral`, `Anual`), fechas de vigencia y registro automático de pago.
- **HU-12 / HU-13:** Catálogo de productos en tiempo real y tienda virtual para clientes con carrito y confirmación de compra.
- **HU-14 / HU-15 / HU-16:** Punto de venta (POS) para empleados, gestión completa de inventario y descuento automático de existencias.
- **HU-17:** Historial unificado de entradas al gimnasio (`access_logs`) y movimientos financieros (`transactions`) filtrable por día.
- **HU-18:** Corte de caja diario con desglose por concepto (POS, Tienda, Membresías) y método de pago (Efectivo, Tarjeta, Transferencia), con guardado en `cash_closures`.
- **HU-19:** Panel de estadísticas en vivo: ingresos del día, aforo/entradas de hoy, membresías activas/vencidas, alertas de vencimiento próximo y stock bajo.
- **HU-20 a HU-26:** Sincronización en tiempo real mediante **Cloud Firestore (`addSnapshotListener`)** y operaciones atómicas concurrentes mediante **transacciones (`runTransaction`)**, garantizando consistencia de inventario y datos sin conflictos.
