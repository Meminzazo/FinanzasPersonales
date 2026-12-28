# Registro de cambios

Todos los cambios relevantes de la aplicación se documentan en este archivo.

## [1.3.3] - 2026-12-27

### Recordatorios de pagos

- Recibe avisos de gastos fijos, préstamos y mensualidades MSI. Los ingresos quedan excluidos.
- Elige los avisos de 3 y 1 días antes o personaliza la anticipación de 1 a 30 días, con opción de incluir el día del vencimiento.
- Ajusta la hora aproximada y envía una notificación de prueba desde **Más → Notificaciones**.
- Toca un aviso para abrir **Programados**. Los recordatorios se actualizan al editar, confirmar o eliminar un pago.

En Android 13 o posterior, permite las notificaciones al iniciar la aplicación. Para comenzar a recibir avisos, activa **Recordatorios de pagos** en **Más → Notificaciones**.

## [1.3.2] - 2026-11-29

### Cambiado
- Versión de prueba publicada para comprobar la detección automática y la instalación de actualizaciones desde la versión 1.3.1.

## [1.3.1] - 2026-11-29

### Agregado

- Detección automática de versiones más recientes al abrir la aplicación o volver a ella.
- Aviso con las notas del último GitHub Release y acceso directo para descargar e instalar su APK.

### Cambiado

- La consulta del último Release evita respuestas almacenadas en caché.
- Comparación numérica de versiones de tres componentes, como `1.3.1` y `1.3.2`.

## [1.3] - 2026-11-29

### Agregado

- Integración con Google Drive mediante el selector de carpetas de Android, sin Firebase ni una API REST propia.
- Respaldos cifrados en una carpeta persistente, ejecutables manualmente, al abrir la aplicación, diariamente o semanalmente.
- Programación de respaldos con WorkManager y requisito de conexión para las ejecuciones automáticas.
- Protección local de la contraseña de respaldo mediante Android Keystore.
- Retención configurable de 1 a 100 copias; solo se eliminan archivos antiguos creados por la aplicación.
- Estado del último respaldo, nombre del último archivo y reporte de errores en la pantalla de respaldos.

### Cambiado

- Rediseño de Inicio con saldo, deuda y ahorro destacados, y secciones desplegables para el resumen mensual, pendientes y movimientos recientes.
- Reorganización de la sección Más para facilitar el acceso a tarjetas, deudas, categorías, respaldos y actualizaciones.
- Las descargas de actualizaciones ahora se pueden cancelar y no se ejecutan simultáneamente.
- La validación financiera limita las fechas al periodo 1900–2100, rechaza pagos futuros y evita que el ahorro haya quedado negativo en cualquier fecha anterior.

### Corregido

- Cálculo de compras MSI históricas cuando todas las mensualidades ya se habían pagado antes de registrarlas.

## [1.2] - 2026-11-24

### Agregado

- Ahorro como fondo único, sin metas, con operaciones para guardar y retirar dinero.
- Pagos parciales o totales asignados a compras ordinarias hechas con tarjeta.
- Consulta del importe pagado y pendiente de cada compra con tarjeta.
- Esquema 7 de Room y formato 7 de respaldos, compatibles con los formatos anteriores.
- Pruebas de persistencia y reglas para el nuevo modelo de ahorro y los pagos asociados a compras.

### Cambiado

- Guardar dinero reduce el saldo disponible y retirarlo lo aumenta, sin registrar ingresos ni gastos.
- Las metas de ahorro existentes se consolidan en un solo fondo durante la migración.
- La pantalla de Inicio distingue el resumen del mes, el saldo actual, el ahorro y el importe por pagar.

## [1.1] - 2026-10-29

### Agregado

- Registro, edición, eliminación y filtrado de ingresos y gastos.
- Categorías personalizadas con edición y archivado sin perder el historial.
- Gastos fijos y sueldos recurrentes semanales, quincenales y mensuales.
- Confirmación manual de movimientos programados con protección contra duplicados.
- Metas de ahorro con aportaciones, retiros y seguimiento de progreso.
- Resumen mensual, comparación con el mes anterior y desglose por categoría.
- Tarjetas de crédito, otras deudas, pagos y compras a meses sin intereses.
- Día de corte para asignar los gastos con tarjeta al mes correspondiente.
- Préstamos con un número finito de cuotas y forma de pago en efectivo o tarjeta.
- Respaldos manuales cifrados, restauración transaccional y copia previa de seguridad.
- Selección manual de Google Drive como destino mediante el proveedor de documentos de Android.
- Búsqueda, descarga, validación e instalación manual de actualizaciones desde GitHub Releases.
- Persistencia local con Room, migraciones de los esquemas 1 a 6 y formatos de respaldo compatibles.
- Interfaz en Jetpack Compose, arquitectura MVVM, inyección con Hilt y tema claro/oscuro.
- Pruebas unitarias e instrumentadas para reglas, migraciones, persistencia, respaldos y actualizaciones.

## [1.0] - 2026-05-29

### Agregado

- Estructura inicial del proyecto Android.
- Configuración base de Gradle, Kotlin, Jetpack Compose, Hilt, Room y DataStore.
- Recursos, temas e iconos iniciales de la aplicación.
