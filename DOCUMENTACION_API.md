# Documentación API - M3 Almacenamiento

## 1. Descripción general

La API de **M3 Almacenamiento** está desarrollada con Spring Boot y expone servicios REST para la gestión integral de:

- Autenticación de usuarios.
- Usuarios y su estado operativo.
- Bauleras y su asignación.
- Tipos de baulera.
- Pagos y su historial en PDF.
- Remitos (automáticos, manuales y en PDF).
- Métricas y dashboards.
- Logs operativos.

El backend utiliza JWT para autenticación stateless, Spring Security para autorización por rol y Spring Data JPA para persistencia.

---

## 2. Convenciones de consumo

- **Formato de intercambio:** JSON (los PDF se devuelven como `application/pdf`).
- **Identificadores:** todos los `id` que entran y salen de la API son **UUID** (`id_publico`). El `Long` interno no se expone.
- **Header de autenticación:**
  - `Authorization: Bearer <token_jwt>`
- **Roles:** `ADMIN` (acceso total), `SEMIADMIN` (solo lectura de bauleras 1 a 32 y tipos) y `USER` (cliente, sin acceso al sistema).
- **Estados de usuario:** `activo`, `inactivo`.
- **Estados de baulera:** `disponible`, `ocupada`, `mantenimiento`, `reservada`.

---

## 3. Seguridad y autenticación

### 3.1 Endpoints públicos

Solo `POST /auth/login` y `GET /auth/validate` son públicos. No hay registro público: los clientes (rol `USER`) son registros que carga el administrador y **no pueden iniciar sesión**; el login solo acepta `ADMIN` y `SEMIADMIN` (cualquier otro caso responde 401 "Email o contraseña incorrectos").

### 3.2 Endpoints protegidos

La API opera con autenticación JWT. Cuando el token es válido, se carga el usuario autenticado en contexto de seguridad.

| Ruta | Rol |
|---|---|
| `/baulera/semiadmin/**` | `SEMIADMIN` (la regla de URL también deja pasar a `ADMIN`, pero el servicio exige `SEMIADMIN`) |
| `GET /tipo-baulera/admin/obtener-todos` | `ADMIN`, `SEMIADMIN` |
| `/users/admin/**`, `/baulera/admin/**`, `/tipo-baulera/admin/**`, `/logs/admin/**`, `/pagos/**`, `/remitos/**`, `/mcp-claves/admin/**` | `ADMIN` |
| `/mcp` | Clave personal de un `ADMIN` activo (no acepta el JWT) |
| Cualquier otra | Denegada (`denyAll`) |

### 3.3 Flujo recomendado de autenticación

1. Consumir `POST /auth/login`.
2. Guardar `token` devuelto en `AuthResponse`.
3. Enviar `Authorization: Bearer <token>` en las siguientes llamadas.
4. Opcionalmente, validar/renovar token con `GET /auth/validate`.

---

## 4. Modelos principales

## 4.1 Requests

### `LoginRequest`

```json
{
  "email": "usuario@empresa.com",
  "password": "miPassword"
}
```

### `UsuarioRequest`

```json
{
  "dni": "30111222",
  "nombreCompleto": "Nombre Apellido",
  "email": "usuario@empresa.com",
  "telefono": "+5491122334455",
  "rol": "USER"
}
```

No lleva contraseña: la API guarda una aleatoria porque los clientes no inician sesión.

### `TipoBauleraRequest`

```json
{
  "tipoBauleraNombre": "Mediana",
  "descripcion": "Baulera mediana para uso general",
  "precioMensual": 45000.0
}
```

### `BauleraRequest`

```json
{
  "nroBaulera": "101",
  "idTipoBaulera": "7d3f0c1e-5b0a-4c55-9d0e-2f1b8f6a1c11",
  "idUsuario": "b1a7c2d4-0e6f-4f3a-8a52-6c9d1e7f2b33",
  "diaVencimientoPago": 10,
  "observaciones": "Asignación inicial"
}
```

### `RemitoManualRequest`

```json
{
  "idUsuario": "b1a7c2d4-0e6f-4f3a-8a52-6c9d1e7f2b33",
  "periodo": "2026-11",
  "bauleras": ["101", "102"],
  "deudaAnterior": 0,
  "montoMes": 90000,
  "guardar": true
}
```

`bauleras` son números de baulera (`nroBaulera`), no IDs. `deudaAnterior` puede ser negativa (saldo a favor).

Las anotaciones de validación de los DTOs (`@Pattern`, `@Email`, `@Size`) **no se ejecutan**, porque los controladores no usan `@Valid`.

## 4.2 Responses

### `AuthResponse`

```json
{
  "token": "jwt_token",
  "usuario": {
    "id": "b1a7c2d4-0e6f-4f3a-8a52-6c9d1e7f2b33",
    "dni": "30111222",
    "nombreCompleto": "Nombre Apellido",
    "email": "admin@empresa.com",
    "telefono": "+5491122334455",
    "rol": "ADMIN",
    "estado": "activo"
  }
}
```

### `UsuarioResponse`

```json
{
  "id": "b1a7c2d4-0e6f-4f3a-8a52-6c9d1e7f2b33",
  "dni": "30111222",
  "nombreCompleto": "Nombre Apellido",
  "email": "cliente@empresa.com",
  "telefono": "+5491122334455",
  "rol": "USER",
  "estado": "activo",
  "fechaCreacion": "2026-01-10 14:22:30",
  "deudaAcumulada": -15000.00,
  "idBauleras": ["0c5e9a77-3d1b-4a8e-b0f4-91d2c7e65a44"],
  "nroBaulera": ["101"]
}
```

`deudaAcumulada` negativa = saldo a favor por pago adelantado. Los campos nulos se omiten.

### `PagoResponse`

`usuario` (`UsuarioResponse`), `montoPagado`, `fechaPago` (`yyyy-MM-dd`). No expone el ID del pago.

### `RemitoResponse`

`idRemito`, `periodo`, `fechaEmision`, `importeTotal` (monto del período), `deudaAnterior`, `usuario` (`UsuarioResponse`). El total a pagar es `importeTotal + deudaAnterior`, con mínimo 0. También existe `datosJson`, que siempre llega `null`.

### `PaginacionResponse<T>`

```json
{
  "contenido": [],
  "pagina": 1,
  "tamanio": 15,
  "totalElementos": 100,
  "totalPaginas": 7,
  "esUltima": false,
  "esPrimera": true
}
```

---

## 5. Endpoints

## 5.1 Autenticación (`/auth`)

### `POST /auth/login`

Autentica un usuario por email y contraseña.

- **Body:** `LoginRequest`
- **Response:** `AuthResponse`

### `GET /auth/validate`

Valida token vigente y retorna token renovado.

- **Header requerido:** `Authorization: Bearer <token>`
- **Response OK:** token renovado (string)
- **Response error:** `401 Unauthorized`

---

## 5.2 Usuarios (`/users`)

### `GET /users/admin/getAll`

Obtiene todos los usuarios.

- **Rol:** ADMIN
- **Response:** `List<UsuarioResponse>`

### `GET /users/admin/getPagina`

Obtiene usuarios paginados y opcionalmente filtrados.

- **Rol:** ADMIN
- **Query params:**
  - `pagina` (default `1`)
  - `tamanio` (default `15`)
  - `sortBy` (default `idUsuario`; también `email`, `deudaAcumulada`; cualquier otro valor ordena por `idUsuario`)
  - `direction` (`asc`/`desc`, default `desc`)
  - `filter` (busca en nombre y email)
- **Response:** `PaginacionResponse<UsuarioResponse>`

### `POST /users/admin/alta/usuario`

Crea un usuario en estado activo y le envía el email de bienvenida. Responde 400 si el email o el DNI ya existen.

- **Rol:** ADMIN
- **Body:** `UsuarioRequest`
- **Response:** `UsuarioResponse`

### `PATCH /users/admin/alta/usuarioCreado/{idUsuario}`

Activa un usuario existente.

- **Rol:** ADMIN
- **Path param:** `idUsuario`
- **Response:** `UsuarioResponse`

### `PATCH /users/admin/baja/usuario/{idUsuario}`

Pasa un usuario a estado inactivo y desasigna sus bauleras.

- **Rol:** ADMIN
- **Path param:** `idUsuario`
- **Response:** `UsuarioResponse`

### `PATCH /users/admin/asignarBauleras/{idUsuario}`

Asigna múltiples bauleras a un usuario.

- **Rol:** ADMIN
- **Path param:** `idUsuario`
- **Body:** `List<UUID>` con IDs de bauleras
- **Response:** `UsuarioResponse`

### `PATCH /users/admin/reducirDeuda/{idUsuario}?montoAReducir=...`

Registra un pago: resta el monto de la deuda y guarda un `Pago` con la fecha actual. Acepta montos mayores a la deuda (pago adelantado), que dejan saldo a favor.

- **Rol:** ADMIN
- **Path param:** `idUsuario`
- **Query param:** `montoAReducir` (entero > 0)
- **Response:** `UsuarioResponse`

### `PATCH /users/admin/actualizarUsuario`

Actualiza email, teléfono y nombre. Los datos viajan como **query params o form**, no como JSON, e incluyen `idUsuario`. Hay que mandar los tres campos (si falta alguno responde 500). El front no lo usa.

- **Rol:** ADMIN
- **Response:** `UsuarioResponse`

### `DELETE /users/admin/eliminar/{idUsuario}`

Elimina el usuario y sus remitos. No borra sus pagos ni libera sus bauleras.

- **Rol:** ADMIN
- **Path param:** `idUsuario`
- **Response:** `204 No Content`, o `404` si no existe

---

## 5.3 Bauleras (`/baulera`)

### `GET /baulera/admin/obtenerTodos`

Lista todas las bauleras.

- **Rol:** ADMIN
- **Response:** `List<BauleraResponse>`

### `GET /baulera/admin/obtenerDisponibles`

Lista bauleras en estado disponible.

- **Rol:** ADMIN
- **Response:** `List<BauleraResponse>`

### `GET /baulera/admin/obtenerTodo/pagina`

Obtiene bauleras paginadas y filtrables.

- **Rol:** ADMIN
- **Query params:**
  - `pagina` (default `1`)
  - `tamanio` (default `15`)
  - `sortBy` (default `idBaulera`; también `nroBaulera`, `tipoBauleraNombre`, `estadoBaulera`, `nombreUsuario`)
  - `direction` (`asc`/`desc`, default `desc`)
  - `filter` (busca en número, tipo y nombre del cliente)
- **Response:** `PaginacionResponse<BauleraResponse>`

### `GET /baulera/semiadmin/obtenerTodo`

Lista, sin paginar, las bauleras numeradas del 1 al 32.

- **Rol:** SEMIADMIN
- **Response:** `List<BauleraResponse>`

### `POST /baulera/admin/new-baulera`

Crea una baulera individual.

- **Rol:** ADMIN
- **Body:** `BauleraRequest`
- **Response:** `BauleraResponse`

### `POST /baulera/admin/crear-lote?cantidad=...&tipoBauleraId=...`

Crea bauleras en lote con numeración secuencial.

- **Rol:** ADMIN
- **Query params:**
  - `cantidad` (>0 y <=50)
  - `tipoBauleraId`
- **Response:** `List<BauleraResponse>`

### `PATCH /baulera/admin/desasignar/{idBaulera}`

Desasigna usuario de una baulera y la vuelve disponible.

- **Rol:** ADMIN
- **Path param:** `idBaulera`
- **Response:** `BauleraResponse`

### `PATCH /baulera/admin/actualizar/{idBaulera}`

Cambia el número y el tipo. Ignora los demás campos del body. `nroBaulera` es obligatorio; `idTipoBaulera` es opcional.

- **Rol:** ADMIN
- **Path param:** `idBaulera`
- **Body:** `BauleraRequest`
- **Response:** `BauleraResponse`; 400 si el número ya existe

### `PATCH /baulera/admin/asignarBaulera?idBaulera=...&idUsuario=...`

Asigna una baulera a un usuario y le envía un email.

- **Rol:** ADMIN
- **Query params:** `idBaulera`, `idUsuario`
- **Response:** `BauleraResponse`

### `DELETE /baulera/admin/eliminar/{idBaulera}`

Elimina una baulera.

- **Rol:** ADMIN
- **Path param:** `idBaulera`
- **Response:** `204 No Content` en éxito

---

## 5.4 Tipos de baulera (`/tipo-baulera`)

### `GET /tipo-baulera/admin/obtener-todos`

Lista tipos de baulera.

- **Response:** `List<TipoBauleraResponse>`

### `POST /tipo-baulera/admin/new-tipo`

Crea nuevo tipo de baulera.

- **Body:** `TipoBauleraRequest`
- **Response:** `TipoBauleraResponse`

### `PATCH /tipo-baulera/admin/newPrecio/{idTipoBaulera}?precio=...`

Cambia el precio mensual. Afecta a todas las bauleras del tipo desde el próximo cobro mensual.

- **Response:** `TipoBauleraResponse`

### `DELETE /tipo-baulera/admin/delete/{idTipoBaulera}/cascade`

Elimina el tipo **y todas sus bauleras**, incluidas las ocupadas.

- **Path param:** `idTipoBaulera`
- **Response:** `204 No Content` en éxito

---

## 5.5 Logs y dashboard (`/logs`)

### `GET /logs/admin/obtenerLogsPaginados?pagina=...&tamanio=...`

Obtiene logs paginados.

- **Response:** `PaginacionResponse<LogResponse>`

### `GET /logs/admin/obtenerLogs/insert`

Obtiene últimos logs de inserción.

- **Response:** `List<LogResponse>`

### `GET /logs/admin/obtenerLogs/update`

Obtiene últimos logs de actualización.

- **Response:** `List<LogResponse>`

### `GET /logs/admin/obtenerLogs/delete`

Obtiene últimos logs de eliminación.

- **Response:** `List<LogResponse>`

### `GET /logs/admin/obtenerDashBoard`

Dashboard general del sistema.

- **Response:** `DashBoardResponse` (`resumenGeneral`, `estadisticasBauleras`, `estadisticasUsuarios` con `topDeudores`, `ocupacionPorMes`, `distribucionTipoBaulera`, `ingresosPorTipoBaulera`)
- La respuesta se cachea. Los saldos a favor cuentan como deuda 0.

---

## 5.6 Pagos (`/pagos`)

Los pagos no se crean acá: se registran con `PATCH /users/admin/reducirDeuda/{idUsuario}`.

### `GET /pagos/admin/obtenerPaginados`

- **Rol:** ADMIN
- **Query params:** `pagina`, `tamanio`, `direction` y `filter` (nombre o email del cliente); `sortBy` (default `idPago`; también `montoPagado`, `fechaPago`, `nombreUsuario`)
- **Response:** `PaginacionResponse<PagoResponse>`

### `PATCH /pagos/admin/anular/{idPago}`

Anula un pago mal cargado: guarda `fechaAnulacion` y vuelve a sumar el monto a la deuda del cliente. El pago no se borra, pero deja de contar en totales y en el PDF. Responde el pago actualizado; si ya estaba anulado, 400. No se puede deshacer.

### `GET /pagos/pdf/descargar/{idUsuario}`

Historial de pagos del cliente en PDF.

- **Rol:** ADMIN
- **Response:** `application/pdf`, o 404 si no tiene pagos

---

## 5.7 Remitos (`/remitos`)

### `GET /remitos/admin/obtenerPaginados`

- **Rol:** ADMIN
- **Query params:** `pagina`, `tamanio`, `direction` y `filter` (cliente o período); `sortBy`: `idRemito`, `periodo` o `nombreUsuario`. **Hay que mandarlo siempre**: el default (`idUsuario`) no es un campo de `Remito` y responde 500.
- **Response:** `PaginacionResponse<RemitoResponse>`

### `GET /remitos/pdf/{idRemito}`

PDF de un remito guardado, con los montos que tenía al emitirse.

- **Rol:** ADMIN

### `GET /remitos/pdf/generar/{idUsuario}?mes=1..12`

PDF del mes indicado del año en curso, con las bauleras y los precios actuales y deuda anterior en 0. No se guarda.

- **Rol:** ADMIN

### `POST /remitos/manual`

Arma un remito con los datos recibidos y devuelve el PDF. Solo lo guarda si `guardar` es `true`. Nunca modifica la deuda del cliente.

- **Rol:** ADMIN
- **Body:** `RemitoManualRequest`
- **Errores:** 400 si falta el cliente, el período, el monto o las bauleras, si una baulera no existe o si el monto es negativo; 404 si no existe el cliente

---

## 5.8 Conector de Claude (`/mcp` y `/mcp-claves`)

`POST /mcp` es un servidor MCP (Streamable HTTP, sin sesiones) que se carga en Claude como conector personalizado. Se autentica con `Authorization: Bearer m3_...`, la clave personal de cada administrador. Sin clave válida responde 401. Si el administrador se da de baja o deja de ser `ADMIN`, la clave deja de funcionar.

Consultas:

| Herramienta | Qué hace |
|---|---|
| `buscar_clientes` | Busca por nombre, email, DNI o teléfono; filtra por deuda y estado |
| `ver_cliente` | Ficha: datos, bauleras, monto mensual, últimos 5 pagos y remitos |
| `buscar_bauleras` | Por número exacto, tipo o estado |
| `listar_tipos_baulera` | Tipos, precios y disponibilidad |
| `listar_pagos` | Por cliente y fechas, con el total del filtro |
| `listar_remitos` | Por cliente y mes |
| `resumen_general` | Totales del negocio y cobrado en el mes |

Los listados devuelven 25 resultados por página.

Cambios. Las `preparar_*` no guardan nada: devuelven resumen, detalle, avisos y un `codigo`. Solo `confirmar_operacion` ejecuta.

| Herramienta | Qué prepara | Avisa o rechaza |
|---|---|---|
| `preparar_pago` | Registrar un pago | Avisa si hoy ya hay un pago igual o si supera la deuda. Solo pesos enteros |
| `preparar_anulacion_pago` | Anular un pago | Rechaza si ya está anulado |
| `preparar_cliente_nuevo` | Alta de cliente | Avisa nombres parecidos; rechaza DNI o email repetidos |
| `preparar_asignacion_bauleras` | Asignar una o más bauleras | Avisa reservadas; rechaza ocupadas, en mantenimiento o cliente inactivo |
| `preparar_liberacion_baulera` | Liberar una baulera | Avisa si el cliente debe |
| `preparar_baja_cliente` | Dar de baja y liberar sus bauleras | Avisa si debe; rechaza usuarios del panel |
| `preparar_remito` | Remito manual (siempre se guarda) | Avisa si ya hay uno de ese mes |
| `confirmar_operacion` | Ejecuta lo preparado | Ver abajo |

El código vence a los 15 minutos, es de quien lo pidió y vive en memoria. Al confirmar se recalcula la vista previa: si algo cambió, no ejecuta. Repetir un código ya usado devuelve el mismo resultado sin duplicar el cambio.

**Auditoría:** el registro queda a nombre del dueño de la clave y con `origen = "CLAUDE"` en `logs` (`null` si se hizo desde el panel). Lo completa el trigger `logs_origen` con la variable de sesión `@origen_actual`, que pone y limpia `MarcaClaude`.

### `GET /mcp-claves/admin/mia`

Estado de la clave propia: `activa`, `fechaCreacion` y `ultimoUso` (se actualiza como máximo cada 5 minutos). Nunca devuelve la clave.

### `POST /mcp-claves/admin/mia`

Genera la clave propia y la devuelve en `clave` **por única vez**; en la base solo queda su hash SHA-256. Si ya había una, la reemplaza.

### `DELETE /mcp-claves/admin/mia`

Revoca la clave propia.

- **Response:** `204 No Content`

---

## 6. Procesos automáticos (scheduler)

La API ejecuta tareas programadas para operación mensual:

- **Actualización de deuda mensual** el día 1 de cada mes a las 06:00 (`PagosScheduler`). A cada cliente con bauleras `ocupada` le suma el precio mensual, le envía el email de deuda y le guarda un `Remito`.
- **Limpieza de caché de dashboard** todos los días a las 02:00.

El cobro mensual no tiene control de duplicados: si se ejecuta dos veces en el mes, cobra dos veces. Si la API está caída en ese momento, el cobro no se recupera solo.

---

## 7. Notificaciones por email

El servicio de email utiliza plantillas HTML y envío con `JavaMailSender` para:

- Bienvenida al crear usuarios.
- Notificación al asignar baulera.
- Notificación de actualización de deuda mensual.

Si un envío falla, el error queda en el log y la operación sigue.

Plantillas incluidas:

- `EmailBienvenida.html`
- `EmailAsignacionDeBauleraTemplate.html`
- `EmailDeudaTemplate.html`

---

## 8. Estructura de respuestas

## 8.1 Ejemplo `BauleraResponse`

```json
{
  "idBaulera": "0c5e9a77-3d1b-4a8e-b0f4-91d2c7e65a44",
  "nroBaulera": "101",
  "estadoBaulera": "ocupada",
  "observaciones": "Asignada",
  "idTipoBaulera": "7d3f0c1e-5b0a-4c55-9d0e-2f1b8f6a1c11",
  "tipoBauleraNombre": "Grande",
  "tipoBauleraPrecio": 70000.0,
  "idUsuario": "b1a7c2d4-0e6f-4f3a-8a52-6c9d1e7f2b33",
  "nombreUsuario": "Nombre Apellido",
  "emailUsuario": "usuario@empresa.com",
  "fechaAsignacion": "2026-01-10",
  "isDisponible": false,
  "isOcupada": true
}
```

## 8.2 Ejemplo `LogResponse`

```json
{
  "idLog": "e4b8d1f0-72c3-4c19-a6d5-38f0b9a2c755",
  "usuario": "admin@empresa.com",
  "accion": "UPDATE",
  "tablaAfectada": "baulera",
  "valoresAnteriores": "...",
  "valoresNuevos": "...",
  "descripcion": "Se asignó baulera 101 al usuario 25",
  "fecha": "2026-01-10T14:22:30"
}
```

---

## 9. Códigos HTTP utilizados

- `200 OK`: operación exitosa con contenido.
- `204 No Content`: eliminación exitosa sin body.
- `400 Bad Request`: datos inválidos (`IllegalInputValues`).
- `401 Unauthorized`: login incorrecto, o token inválido en `/auth/validate`.
- `403 Forbidden`: token ausente, vencido o sin permiso, o ruta no declarada en `SecurityConfig`.
- `404 Not Found`: recurso inexistente (`ResourceNotFoundException`).
- `409 Conflict`: regla de negocio (`BusinessException`).
- `500 Internal Server Error`: error no controlado. Varios servicios lanzan `RuntimeException` cuando no encuentran un recurso, así que esos casos dan 500 y no 404.

Los errores 400, 401 de login, 404 y 409 devuelven `ApiErrorResponse`:

```json
{
  "codigoError": 400,
  "estadoError": "Bad Request",
  "mensajeError": "Usuario con este mail ya existe",
  "fechaError": "2026-01-10T14:22:30"
}
```

---

## 10. Notas de operación

- Los endpoints con prefijo `/admin` están destinados al perfil administrativo.
- **Auditoría:** la API no escribe en la tabla `logs`. `@SetAuditUser` deja el ID del admin en la variable de sesión MySQL `@usuario_actual_id` y los registros los insertan triggers de la base, que no están versionados en el repo.
- **Esquema:** producción corre con `ddl-auto=validate`. Cualquier tabla o columna nueva requiere correr el SQL en la base antes de desplegar.

