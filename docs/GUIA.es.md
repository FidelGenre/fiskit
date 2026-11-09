# Guía del proyecto: Fiskit

> English version: [GUIDE.en.md](GUIDE.en.md)

Esta guía explica qué es el producto, qué construimos hasta ahora, cómo está organizado el código y
cómo funciona cada parte. Sirve tanto para entender el estado del proyecto como para que una persona
nueva pueda empezar a trabajar en él.

El producto se llama **Fiskit** (fiscal + kit). En el código se usan a propósito nombres genéricos (`invoicing`,
`app`) y el nombre visible se define en un solo lugar (ver [Nombre del producto](#nombre-del-producto)).

---

## 1. Qué es

Una API para que empresas de software emitan **facturas electrónicas argentinas** sin tener que
integrarse directamente con los web services de la autoridad fiscal (ARCA, ex AFIP).

Integrarse directo es difícil: hay que usar SOAP y XML, firmar pedidos con certificados X.509 en
formato CMS, pedir y guardar tickets de acceso que duran 12 horas, llevar la numeración correlativa
de cada comprobante y manejar las caídas del servicio sin duplicar facturas.

Nuestra API hace todo eso. El cliente manda un JSON simple y recibe un JSON con el **CAE** (el código
que autoriza la factura). La experiencia apunta a ser como la de Stripe: claves `sk_test_` y
`sk_live_`, errores claros, idempotencia y un panel para desarrolladores.

---

## 2. Qué hicimos hasta ahora

| Etapa | Qué se construyó |
|---|---|
| 1. Base | Estructura en capas (Clean Architecture), esquema de PostgreSQL multi-tenant con Row Level Security, dependencias del proyecto. |
| 2. Autenticación con la autoridad fiscal (WSAA) | Firma CMS del pedido con BouncyCastle, cliente SOAP, lectura del ticket, caché del ticket compartida entre servidores, esperas obligatorias tras errores. |
| 3. Facturación (WSFE) | Modelo de factura con validaciones, cliente SOAP de WSFEv1, caso de uso de emisión con numeración correlativa, idempotencia y reconciliación. |
| 4. API pública | `POST /v1/invoices` y `GET /v1/invoices/{id}`, autenticación con API key, formato de errores estable, documentación OpenAPI. |
| 5. Panel y credenciales | API interna para el dashboard, subida de certificados cifrados (cifrado de sobre), gestión de API keys, métricas y logs. |
| 6. Dashboard (Next.js) | Landing pública, panel con Overview, API Keys, Certificados y Logs. |
| 7. Orden y nombres | Separación en `server/` y `client/`; nombres neutrales para la autoridad fiscal (`authority`) y para la marca. |
| 8. Escalabilidad | Reconciliador automático en segundo plano, hilos virtuales de Java 21, pool de conexiones configurable. |
| 9. Cuentas | Alta de empresas, login con contraseña (Argon2id), bloqueo por fuerza bruta, sesiones opacas en cookie httpOnly y cierre de sesión. |
| 10. Límites de uso | Rate limiting de la API pública por empresa y ambiente, y de login y alta por IP, con contadores compartidos en PostgreSQL. |
| 11. Emails | Verificación del email y recuperación de contraseña con enlaces de un solo uso. Envío con Resend a través de una cola con reintentos. |
| 12. Admin de la plataforma | Panel `/admin` para operar Fiskit: todas las empresas, suspender y reactivar, y registro de auditoría. |
| 13. Despliegue sin cortes | Apagado ordenado, sondas de salud, Dockerfiles, protección contra versiones mezcladas en el dashboard y CI. |
| 14. Conectar con ARCA | Asistente en el panel: genera la clave y el pedido de certificado, guía los pasos en ARCA, prueba la conexión y guarda el punto de venta por defecto. |
| 15. Español e inglés | Web y panel en español por defecto con selector ES / EN; emails en el idioma de cada persona; errores de la API pública siempre en inglés. |

Estado de las pruebas: **223 tests unitarios y 54 de integración** (contra PostgreSQL real con
Testcontainers). Todavía **no se probó contra la autoridad fiscal real con un certificado válido**:
quedó para la etapa final de testing.

---

## 3. Cómo está organizado

```
├── server/              API en Spring Boot (Java 21)
├── client/              Landing y dashboard en Next.js
├── docker/              Inicialización de PostgreSQL para desarrollo
├── docs/                Esta guía
└── docker-compose.yml   PostgreSQL local (puerto 5433)
```

### Servidor: Clean Architecture

El código del servidor está en `server/src/main/java/com/invoicing/` y se divide en cuatro capas.
**Las dependencias solo apuntan hacia adentro**: la infraestructura y la presentación conocen a la
aplicación, la aplicación conoce al dominio, y el dominio no conoce a nadie. Un test con ArchUnit
(`ArchitectureTest`) hace fallar el build si alguien rompe esta regla.

| Capa | Carpeta | Qué contiene | Ejemplos |
|---|---|---|---|
| Dominio | `domain/` | Reglas del negocio en Java puro, sin frameworks | `InvoiceData` (valida importes, IVA, CUIT), `AccessTicket` |
| Aplicación | `application/` | Casos de uso y los puertos (interfaces) que necesitan | `IssueInvoiceService`, `AuthorityInvoicingPort` |
| Infraestructura | `infrastructure/` | Implementaciones de los puertos: base de datos, SOAP, cifrado | `WsfeSoapClient`, `InvoiceJdbcRepository`, `LocalKeyWrapper` |
| Presentación | `presentation/` | Entrada HTTP: controladores, DTO JSON, seguridad, errores | `InvoiceController`, `ApiKeyAuthenticationFilter` |

**Por qué así:** si mañana cambia la autoridad fiscal, la base de datos o el framework web, se
reemplaza un adaptador de infraestructura sin tocar las reglas del negocio. Y la lógica importante
se puede probar sin levantar nada.

Convención de nombres: todo el código (clases, métodos, variables, comentarios, tests y logs) está en **inglés**.
La API pública y la base de datos usan inglés en snake_case, como las APIs internacionales. Lo que leen las personas
(web, panel y emails) sale en español por defecto, o en inglés si la persona lo elige en el selector ES / EN.
Los errores de la API pública salen siempre en inglés.

Idiomas:
- **Servidor:** los textos están en `server/src/main/resources/i18n/messages.properties` (inglés) y
  `messages_es.properties`. Los errores llevan una clave (`Message`). La API pública (`/v1`) responde siempre en
  inglés, como la mayoría de las APIs para desarrolladores: las integraciones se basan en el `code` estable. La
  API interna responde en el idioma del panel, que el panel manda en `Accept-Language` (`Content-Language` indica
  cuál se usó). Los emails de cada persona salen en el idioma del panel con el que se registró o ingresó por
  última vez (`users.locale`). Un test verifica que los dos archivos tengan las mismas claves y que exista cada
  clave usada en el código.
- **Panel:** los textos están en `client/lib/i18n/messages/es.ts` y `en.ts` (TypeScript falla si falta uno).
  Todas las páginas están bajo `app/[lang]`; el proxy lee la cookie `lang` que guarda el selector (sin ella,
  español) y reescribe la URL, así las direcciones no llevan prefijo (`/dashboard`) y cada idioma sigue siendo
  una página estática.
- Los mensajes que vienen de ARCA (observaciones y errores de una factura) se muestran como los manda ARCA, en español.

### Cliente: Next.js

| Carpeta | Qué contiene |
|---|---|
| `client/app/[lang]/page.tsx` | Landing pública |
| `client/app/[lang]/dashboard/` | Panel: Overview, Conectar con ARCA, API Keys, Certificados, Logs |
| `client/app/api/internal/` | Proxy hacia la API interna del servidor (agrega el token interno) |
| `client/components/` | Componentes de UI (estilo shadcn), del panel y de la landing |
| `client/lib/` | Acceso al backend, tipos, utilidades y el nombre del producto |

---

## 4. Cómo funciona

### 4.1 Emisión de una factura

```mermaid
sequenceDiagram
    participant C as Cliente
    participant API as Nuestra API
    participant DB as PostgreSQL
    participant WSAA as WSAA (autoridad)
    participant WSFE as WSFE (autoridad)
    C->>API: POST /v1/invoices (JSON + Idempotency-Key)
    API->>DB: Registra la factura como PENDING
    API->>WSAA: Pide ticket (solo si no hay uno vigente)
    API->>DB: Toma el bloqueo de numeración del punto de venta
    API->>WSFE: Último número autorizado
    API->>DB: Guarda el número (PROCESSING)
    API->>WSFE: Pide el CAE
    WSFE-->>API: CAE aprobado o rechazo
    API->>DB: AUTHORIZED o REJECTED
    API-->>C: 200 con CAE, o 400 con los motivos
```

Puntos clave:

- **Numeración correlativa:** la autoridad fiscal exige números consecutivos por CUIT, punto de
  venta y tipo. Un bloqueo de PostgreSQL (`pg_try_advisory_xact_lock`) asegura que solo una emisión
  por combinación esté en curso, aunque haya varios servidores.
- **El número se guarda antes de pedir el CAE.** Si la respuesta se pierde (timeout), la factura
  queda en `RECONCILING` con su número y antes de volver a emitir se consulta a la autoridad. Así un
  reintento nunca genera un comprobante duplicado.
- **Idempotencia:** con el mismo `Idempotency-Key` y los mismos datos, la API devuelve la misma
  factura o retoma su emisión. Con otros datos responde 409.
- **Rechazos:** un rechazo de la autoridad es un resultado (400 con `authority_errors`), no una caída.
  El número se libera porque la autoridad no lo consumió.

Estados de una factura: `PENDING` → `PROCESSING` → `AUTHORIZED` / `REJECTED`, o `RECONCILING` si el
resultado es incierto.

### 4.2 Ticket de acceso (WSAA)

Para usar WSFE hay que presentar un ticket (Token + Sign) que entrega WSAA y dura 12 horas.

1. Se arma el pedido (LoginTicketRequest) y se firma en CMS con el certificado del cliente.
2. Se envía a WSAA y se guarda el ticket **cifrado** en `access_tickets`, compartido por todos los
   servidores.
3. Mientras esté vigente se reutiliza: WSAA rechaza pedir otro antes de tiempo.
4. Tras un error se respeta la espera que exige la especificación (60 segundos para errores
   transitorios, más para el resto), registrada en `wsaa_backoffs` para todas las instancias.

### 4.3 Reconciliación en segundo plano

Cada 60 segundos, una tarea busca facturas en `PROCESSING` o `RECONCILING` sin cambios desde hace
más de 2 minutos y consulta a la autoridad fiscal:

- Si el comprobante existe y coincide (tipo y número de documento, fecha y total), la factura pasa a
  `AUTHORIZED` con su CAE.
- Si no existe, vuelve a `PENDING` sin número y se puede reintentar.
- Si la autoridad no responde, queda como estaba para la próxima pasada.

Usa el mismo bloqueo que la emisión, así que es seguro correrla en varios servidores a la vez.

### 4.4 Autenticación

| Superficie | Quién la usa | Cómo se autentica |
|---|---|---|
| `/v1/**` (API pública) | Los clientes | `Authorization: Bearer sk_test_...` o `sk_live_...`. Se guarda solo el SHA-256 de la clave. |
| `/internal/auth/**` (alta, login, logout, verificación y recuperación) | Solo el servidor del dashboard | Token interno compartido. Nunca llega al navegador. |
| `/internal/admin/auth/**` (login del admin) | Solo el servidor del dashboard | Token interno compartido. |
| `/internal/admin/**` (panel de admin) | Solo el servidor del dashboard | Token interno + `X-Admin-Session-Token`. Una sesión de admin no sirve en las rutas de empresa, ni al revés. |
| `/internal/**` (resto del panel) | Solo el servidor del dashboard | Token interno + `X-Session-Token` con la sesión de la persona. La empresa sale de la sesión, nunca de un header. |

El prefijo de la clave define el ambiente: `sk_test_` emite contra homologación y `sk_live_` contra
producción. Una factura creada en un ambiente no es visible desde el otro.

### 4.5 Cuentas y sesiones del dashboard

1. **Alta:** la persona carga empresa, nombre, email y contraseña. El backend crea la empresa y su
   usuario dueño en una sola transacción y abre una sesión.
2. **Contraseñas:** se guardan con Argon2id (19 MiB, 2 iteraciones), el algoritmo que recomienda OWASP.
3. **Sesión:** un token aleatorio de 256 bits (`ses_...`). En la base solo queda su SHA-256. El
   servidor de Next.js lo guarda en una cookie `httpOnly` y `SameSite=Lax`, así el JavaScript del
   navegador no puede leerlo. Dura 7 días (`APP_SESSION_DURATION`).
4. **Cada pedido del panel** viaja con el token interno y el de sesión. El backend valida la sesión
   (que exista, no haya vencido ni se haya cerrado, y que el usuario y la empresa estén activos) y de
   ahí saca la empresa.
5. **Fuerza bruta:** tras 5 contraseñas incorrectas seguidas, la cuenta se bloquea 15 minutos.
   Mientras dura el bloqueo ni siquiera la contraseña correcta entra.
6. **Sin filtrar emails:** un email inexistente responde igual, y tarda lo mismo, que una contraseña
   incorrecta.
7. **Cerrar sesión** revoca el token en la base y borra la cookie.

En el perfil `local` existen un usuario de demostración (`demo@example.com` / `demo-local-1234`,
en `/login`) y un admin de la plataforma (`admin@example.com` / `admin-local-1234`, en `/admin`).

### 4.6 Emails: verificación y recuperación de contraseña

- **Verificación:** al darse de alta, la persona recibe un enlace (`/verify-email?token=vfy_...`)
  que vence en 48 horas. Hasta confirmarlo puede usar el modo test, pero no crear claves `sk_live_`
  (responde 403 `email_not_verified`). El dashboard muestra un aviso con un botón para reenviarlo.
- **Recuperación:** "¿Olvidaste tu contraseña?" manda un enlace (`/reset-password?token=rst_...`)
  que vence en 1 hora y sirve una sola vez. Siempre responde lo mismo, tenga o no cuenta el email.
  Al cambiar la contraseña se cierran todas las sesiones y llega un email de aviso.
- **Enlaces:** como las sesiones, son tokens aleatorios de 256 bits; en la base solo queda su
  SHA-256. Pedir un enlace nuevo invalida el anterior.
- **Cola de emails (outbox):** los emails se guardan primero en `email_outbox` y una tarea los envía
  cada 5 segundos. Si Resend falla, se reintenta con esperas crecientes (30 s, 1 min, 2 min... hasta
  8 intentos). Si el servidor se reinicia en medio de un despliegue, el email no se pierde: otro
  servidor lo toma. Cada envío usa el id de la cola como `Idempotency-Key`, así un reintento nunca
  manda el email dos veces. Al enviarse se borra el contenido (tenía el enlace).
- **Proveedor:** `APP_EMAIL_PROVIDER=resend` con `RESEND_API_KEY` y `APP_EMAIL_FROM` (por ejemplo
  `Fiskit <no-reply@fiskit.com.ar>`; el dominio tiene que estar verificado en Resend). Las respuestas van a `APP_EMAIL_REPLY_TO`
  (por defecto `fiskitcontact@gmail.com`). En local se usa `log`: los emails no se envían y su texto, con el enlace, aparece en el log del backend.
- **Enlaces de los emails:** apuntan a `APP_DASHBOARD_URL` (en producción, la URL pública del
  dashboard).

### 4.7 Admin de la plataforma

Un panel aparte (`/admin`) para quien opera Fiskit, no para las empresas:

- **Empresas:** todas, con su dueño, si verificó el email, facturas live del mes, claves activas y
  último ingreso. Búsqueda por nombre o email.
- **Suspender / reactivar:** suspender exige un motivo y corta al instante el acceso de la empresa
  al dashboard y a la API.
- **Actividad:** registro de cada ingreso y cada cambio, con quién, cuándo y por qué. La tabla
  (`admin_audit_log`) no se puede modificar ni borrar.
- **Cómo se crea un admin:** nunca desde el alta pública. Al arrancar, si están `APP_ADMIN_EMAIL` y
  `APP_ADMIN_PASSWORD` (mínimo 12 caracteres) y ese admin no existe, se crea. Si ya existe no se
  toca, así reiniciar no cambia su contraseña. Conviene quitar `APP_ADMIN_PASSWORD` del entorno
  después del primer arranque.
- **Sesiones separadas:** otra tabla, otro token (`adm_...`), otra cookie (`admin_session`) y
  duran 8 horas (`APP_ADMIN_SESSION_DURATION`). Mismo bloqueo por fuerza bruta que las empresas.
- **Lectura entre empresas:** las facturas tienen Row Level Security. Para contarlas, el admin usa
  una política aparte (`platform_admin_read`) que solo permite LEER y solo dentro de una
  transacción que la activa; las empresas siguen viendo únicamente lo suyo.

### 4.8 Límites de uso (rate limiting)

| Qué | Límite por defecto | Por |
|---|---|---|
| API pública con `sk_live_` | 600 pedidos por minuto | Empresa |
| API pública con `sk_test_` | 300 pedidos por minuto | Empresa |
| Login | 30 intentos cada 15 minutos | IP (además del bloqueo de 5 fallos por cuenta) |
| Alta de empresa | 5 por hora | IP |
| Recuperación y verificación de email | 10 por hora | IP |

- Cada respuesta de la API pública informa `X-RateLimit-Limit`, `X-RateLimit-Remaining` y
  `X-RateLimit-Reset` (segundos). Al superarlo responde 429 con `Retry-After` y el error
  `rate_limit_error` / `rate_limited`.
- Los contadores viven en PostgreSQL (tabla `UNLOGGED` `rate_limit_counters`), así el límite vale
  aunque haya varios servidores. Cada pedido suma con un único upsert atómico.
- De las IP se guarda un hash, no la IP. El servidor del dashboard la envía en `X-Client-Ip`; el
  backend solo le cree porque esas rutas exigen el token interno.
- Una tarea programada borra los contadores viejos cada 10 minutos.
- Los valores se cambian con `APP_RATE_LIMIT_API_LIVE`, `APP_RATE_LIMIT_API_TEST`,
  `APP_RATE_LIMIT_LOGIN`, `APP_RATE_LIMIT_SIGNUP` y `APP_RATE_LIMIT_RECOVERY`.

### 4.9 Certificados cifrados (cifrado de sobre)

Cuando un cliente sube su certificado y su clave privada:

1. Se valida que la clave corresponda al certificado, que esté vigente y que el CUIT coincida con el
   del certificado (`SERIALNUMBER`).
2. Se genera una clave de datos (DEK) aleatoria para esa credencial.
3. CUIT, certificado y clave privada se cifran con AES-256-GCM usando la DEK.
4. La DEK se cifra ("envuelve") con una clave maestra (KEK) que vive fuera de la base.
5. El CUIT además se guarda como HMAC para poder buscarlo sin guardarlo en claro.

Hoy la KEK está en la configuración (`LocalKeyWrapper`). En producción conviene reemplazarla por un
KMS (AWS KMS, Google Cloud KMS, Vault) implementando la interfaz `KeyWrapper`.

### 4.10 Asistente "Conectar con ARCA"

Página `/dashboard/connect`, una por ambiente (el que está elegido arriba en el panel):

1. **Pedido de certificado.** El servidor genera una clave RSA de 2048 bits y el CSR con el sujeto que
   pide ARCA (`C=AR, O=razón social, CN=alias, SERIALNUMBER=CUIT n`). La clave se guarda cifrada en
   `credential_requests`, igual que un certificado, y vale 30 días. La empresa solo descarga el `.csr`.
2. **Pasos en ARCA**, explicados en el panel. Son los únicos que no se pueden automatizar: los hace la
   empresa con su clave fiscal (WSASS en homologación; Certificados Digitales, Administrador de
   Relaciones y puntos de venta en producción).
3. **Subir el certificado.** Sin clave: se usa la del pedido. Si el certificado no corresponde a ese
   pedido, el error lo dice. Subir certificado y clave juntos sigue funcionando.
4. **Probar conexión.** Pide un ticket a WSAA y consulta `FEParamGetPtosVenta`. Cada paso explica qué
   falta (servicio no autorizado, certificado de otro ambiente, CUIT no representado, sin puntos de
   venta). No emite comprobantes.
5. **Punto de venta por defecto** (`authority_settings`): si una factura llega sin `point_of_sale`,
   se usa este.

Todo lo de ARCA sigue detrás de los puertos `AuthorityAuthenticationPort` y `AuthorityInvoicingPort`.

---

## 5. Seguridad

- **Row Level Security:** cada transacción fija el tenant y PostgreSQL filtra todas las filas de
  credenciales, tickets, facturas y logs. Aunque haya un bug en una consulta, un cliente no ve datos
  de otro.
- **Permisos mínimos:** la aplicación no puede borrar facturas ni modificar el historial
  (`invoice_logs` es de solo inserción, protegido por permisos y por un trigger).
- **Secretos:** API keys y tokens de sesión guardados como hash; contraseñas con Argon2id;
  certificados, claves privadas y tickets cifrados.
- **CSRF:** la cookie de sesión es `SameSite=Lax` y, además, el proxy del dashboard rechaza
  escrituras que no vengan del mismo origen.
- **Errores:** ningún detalle interno (SOAP, SQL, stack traces) llega al cliente. Cada respuesta
  lleva un `Request-Id` para soporte.
- **Pendiente antes de publicar:** HTTPS, verificar el dominio del remitente en Resend y que el proxy
  de producción reemplace `X-Forwarded-For` (si no, la IP del límite se podría falsear).

---

## 6. Base de datos

| Tabla | Para qué |
|---|---|
| `tenants` | Empresas clientes |
| `api_keys` | Claves de la API (solo el hash) |
| `users` | Personas que entran al dashboard (contraseña con Argon2id) |
| `user_sessions` | Sesiones del dashboard (solo el hash del token) |
| `rate_limit_counters` | Contadores de los límites de uso (`UNLOGGED`, se borran solos) |
| `email_tokens` | Enlaces de un solo uso de los emails (solo el hash) |
| `email_outbox` | Cola de emails por enviar, con reintentos |
| `platform_admins` | Admins de la plataforma |
| `admin_sessions` | Sesiones del panel de admin (solo el hash del token) |
| `admin_audit_log` | Qué hizo cada admin; no se puede modificar ni borrar |
| `credentials` | Certificado, clave privada y CUIT cifrados de cada tenant y ambiente |
| `credential_requests` | Clave privada generada por el asistente mientras la empresa tramita el certificado (cifrada, vence a los 30 días) |
| `authority_settings` | Punto de venta por defecto de cada empresa y ambiente |
| `access_tickets` | Tickets de WSAA cifrados, compartidos entre servidores |
| `wsaa_backoffs` | Esperas obligatorias tras errores de WSAA |
| `invoices` | Estado actual de cada factura |
| `invoice_logs` | Historial inmutable de cada factura |

Las migraciones están en `server/src/main/resources/db/migration/` y las aplica Flyway al arrancar.

---

## 7. API pública

| Método | Ruta | Qué hace |
|---|---|---|
| `POST` | `/v1/invoices` | Emite una factura. 200 autorizada, 202 resultado incierto, 400 inválida o rechazada. `point_of_sale` es opcional si la empresa eligió uno por defecto. |
| `GET` | `/v1/invoices/{id}` | Estado actual de una factura |

Formato de error:

```json
{ "error": { "type": "authority_error", "code": "certificate_invalid",
             "message": "...", "param": "...", "request_id": "req_..." } }
```

Tipos de error: `invalid_request_error`, `authentication_error`, `idempotency_error`,
`authority_error`, `rate_limit_error` (429), `api_error`. La referencia completa está en `/swagger-ui.html` con el servidor
corriendo.

---

## 8. Escalabilidad

### Lo que ya está preparado

- **Servidores sin estado:** se pueden agregar instancias detrás de un balanceador. Todo lo
  compartido (tickets, esperas, bloqueos) vive en PostgreSQL.
- **Concurrencia segura:** bloqueos de PostgreSQL para la numeración y la renovación de tickets; las
  peticiones que esperan liberan su conexión mientras tanto.
- **Hilos virtuales (Java 21):** las esperas a la autoridad fiscal casi no consumen recursos.
- **Índices** para las consultas frecuentes, incluido un índice parcial para las facturas en curso.
- **Escrituras acotadas:** el último uso de cada API key se actualiza como máximo una vez por minuto.

### Despliegues sin cortes

Subir una versión nueva no corta a nadie si el host hace un despliegue gradual (rolling): levanta la
versión nueva, espera a que esté lista, le pasa el tráfico y recién ahí apaga la vieja.

| Pieza | Qué hace |
|---|---|
| Apagado ordenado | Al recibir SIGTERM, el backend deja de aceptar pedidos y espera hasta 30 s a los que están en curso (una emisión no se corta a la mitad). Las tareas programadas también terminan. |
| Sondas de salud | `/actuator/health/readiness` (lista para recibir tráfico, incluye la base) y `/actuator/health/liveness` (el proceso responde). El dashboard tiene `/api/health`. |
| Sesiones en la base | Nadie pierde la sesión al cambiar de servidor o de versión. |
| Emails en cola | Un reinicio no pierde ni duplica emails (ver 4.6). |
| Migraciones compatibles | Flyway migra al arrancar. Cada migración debe funcionar también con la versión anterior del código, porque las dos conviven unos segundos: agregar columnas que admitan NULL y tablas nuevas; para renombrar o borrar, hacerlo en dos versiones (primero dejar de usar, después borrar). |
| Versiones mezcladas en el dashboard | `DEPLOYMENT_ID` distinto en cada versión: si un navegador abierto con la versión vieja habla con la nueva, Next recarga la página en lugar de fallar. `NEXT_SERVER_ACTIONS_ENCRYPTION_KEY` fija entre versiones e instancias: sin ella, los formularios abiertos antes del despliegue fallan. |
| Imágenes Docker | `server/Dockerfile` y `client/Dockerfile`: usuario sin privilegios y el proceso como PID 1 para que reciba la señal de apagado. |
| CI | `.github/workflows/ci.yml` corre todos los tests, el chequeo de tipos, el lint y el build en cada push: si algo falla, no se despliega. |

En el host: período de gracia de al menos 40 s, la sonda de readiness para el tráfico y la de liveness
para reiniciar.

### Límites conocidos y cómo resolverlos

| Límite | Impacto | Solución propuesta |
|---|---|---|
| La emisión es sincrónica: el cliente espera a la autoridad fiscal | Respuestas de varios segundos | Emisión asincrónica con cola y webhooks, como Stripe |
| Cada emisión en curso usa 2 conexiones | El pool limita los puntos de venta simultáneos | Ajustar `DB_POOL_SIZE`; a futuro, un servicio de bloqueos fuera de la base |
| Numeración serial por punto de venta | Una factura a la vez por punto de venta (lo exige la autoridad) | Usar varios puntos de venta, o enviar lotes en una sola llamada a WSFE |
| El reconciliador recorre los tenants uno por uno | Con decenas de miles de tenants se vuelve lento | Rol de base dedicado a tareas internas con una consulta global |
| `invoice_logs` crece sin límite | Tabla muy grande con los años | Particionar por mes |
| La cuota mensual del plan solo se informa, no se aplica | Un cliente puede emitir más de lo contratado | Aplicar la cuota al emitir, por plan |
| Cada pedido a la API suma una escritura en PostgreSQL para el límite | Carga extra en la base con mucho tráfico | Mover los contadores a Redis |
| Observabilidad básica | Difícil diagnosticar en producción | Métricas (Micrometer), trazas distribuidas y alertas |

---

## 9. Cómo correrlo

Requisitos: Java 21, Maven, Node 20 o superior y Docker Desktop.

```bash
docker compose up -d                                   # PostgreSQL en el puerto 5433
cd server && mvn spring-boot:run -Dspring-boot.run.profiles=local   # API en :8080
cd client && npm install && npm run dev                # Dashboard en :3000
```

Tests del servidor: `cd server && mvn verify` (requiere Docker para los de integración).

La configuración local (`server/src/main/resources/application-local.yml` y `client/.env.local`)
tiene claves solo para desarrollo y no se versiona. Para entrar al dashboard local: `demo@example.com`
/ `demo-local-1234`, o creá una cuenta nueva en http://localhost:3000/signup. Panel de admin:
http://localhost:3000/admin con `admin@example.com` / `admin-local-1234`.

En local los emails no se envían: el texto, con el enlace de verificación o de recuperación, aparece
en el log del backend.

---

## 10. Decisiones y próximos pasos

### Nombre del producto

El nombre visible está en dos lugares: `client/lib/brand.ts` (`PRODUCT_NAME`) y
`app.product-name` en `server/src/main/resources/application.yml`. Cambiar esas dos líneas actualiza
el logo, la landing, los títulos y la documentación OpenAPI.

### Pendientes

1. **Resend en producción:** crear la cuenta, verificar el dominio (`fiskit.com.ar`) y cargar
   `RESEND_API_KEY`.
2. **Invitar a otras personas de la empresa** y verificación en dos pasos (2FA), empezando por el admin.
3. **Prueba real con la autoridad fiscal** usando un certificado de homologación, y confirmar si
   acepta la firma SHA-256.
4. **KMS** para la clave maestra en producción.
5. **Emisión asincrónica y webhooks.**
6. **Cuotas** por plan, aplicadas al emitir.
7. **Tributos** (percepciones, impuestos internos), hoy no soportados.
8. **Precios** de los planes (hoy dicen "A definir").
