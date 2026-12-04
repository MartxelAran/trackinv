# Correo verificado y segundo factor

Las nuevas altas públicas deben confirmar el correo antes de iniciar sesión. Las cuentas existentes y el primer propietario creado con `TRACKINV_SETUP_TOKEN` conservan acceso como cuentas de confianza. Activar TOTP es una decisión de cada usuario desde **Perfil → Seguridad de la cuenta**.

## Probar en local

1. Arranca Docker Desktop. Desde la raíz del proyecto, inicia el buzón local:

```powershell
docker compose -f infrastructure/mail-compose.yml up -d
```

2. Añade estas líneas a `backend/.env`, conservando las claves y configuración que ya contiene. El archivo debe permanecer fuera de Git:

```properties
TRACKINV_PUBLIC_URL=http://localhost:5173
TRACKINV_MAIL_FROM=no-reply@trackinv.local
SPRING_MAIL_HOST=localhost
SPRING_MAIL_PORT=1025
TRACKINV_SMTP_AUTH=false
TRACKINV_SMTP_STARTTLS=false
```

3. Genera una clave de cifrado **una sola vez**:

```powershell
node -e "console.log(require('node:crypto').randomBytes(32).toString('hex'))"
```

Copia el resultado a una línea `TRACKINV_MFA_ENCRYPTION_KEY=...` en `backend/.env`. No uses un valor de ejemplo ni regeneres la clave al arrancar: debe conservarse para poder descifrar los autenticadores registrados. Guarda una copia segura fuera del repositorio y separada de la base de datos.

4. Arranca la base, el backend y el frontend como habitualmente:

```powershell
docker compose -f infrastructure/docker-compose.yml up -d
```

En una terminal desde `backend`:

```powershell
.\mvnw.cmd spring-boot:run
```

En otra desde `frontend`:

```powershell
npm.cmd run dev
```

5. Abre `http://localhost:5173/register`, crea una cuenta y comprueba que no admite acceso antes de confirmar. Abre el buzón de pruebas en **http://localhost:8025**, entra en el correo y pulsa su enlace. La página pide confirmar expresamente; después puedes iniciar sesión. Este buzón solo captura mensajes locales, sin enviarlos a Internet.
6. Desde el perfil abre **Seguridad de la cuenta**. Confirma la contraseña, añade manualmente la clave a una app compatible con TOTP, con cuenta de tipo **basada en tiempo**, y confirma un código de seis dígitos. La configuración caduca en diez minutos si no se completa. Guarda los diez códigos de recuperación: solo se muestran al crearlos.
7. Cierra sesión y comprueba que pide el segundo paso. Un código de recuperación permite acceder una sola vez. Un código TOTP ya aceptado tampoco puede repetirse: espera al siguiente. En Seguridad puedes generar códigos de recuperación nuevos o desactivar el factor, confirmando contraseña y un código válido.

Para detener únicamente el buzón local:

```powershell
docker compose -f infrastructure/mail-compose.yml down
```

## Enviar correos reales

Configura un proveedor SMTP y un remitente autorizado por ese proveedor. Usa variables del entorno en producción:

| Variable | Contenido |
|---|---|
| `TRACKINV_PUBLIC_URL` | URL pública HTTPS de la plataforma, sin rutas ni parámetros, por ejemplo `https://tu-app.onrender.com`. No se obtiene del encabezado Host de las peticiones. |
| `TRACKINV_MAIL_FROM` | Dirección de remitente admitida y verificada por el proveedor. |
| `SPRING_MAIL_HOST` | Host SMTP del proveedor. |
| `SPRING_MAIL_PORT` | Puerto SMTP; en Render Free necesitas una alternativa admitida como 2525. |
| `SPRING_MAIL_USERNAME` | Usuario SMTP. |
| `SPRING_MAIL_PASSWORD` | Credencial SMTP; puede ser distinta de la contraseña del correo. |
| `TRACKINV_SMTP_AUTH` | `true` para SMTP real con autenticación. |
| `TRACKINV_SMTP_STARTTLS` | `true` para exigir STARTTLS. No desactivarlo en un servidor SMTP público. |
| `TRACKINV_MFA_ENCRYPTION_KEY` | Secreto aleatorio de al menos 32 caracteres, estable entre despliegues. El Blueprint genera uno. |

Render Free bloquea los puertos SMTP 25, 465 y 587. El Blueprint usa 2525; verifica que tu proveedor lo soporte con STARTTLS. No se ha realizado un envío real desde Render ni se ha creado una cuenta de correo externa. Si tu proveedor solo permite los puertos bloqueados, necesitarás otro alojamiento, un plan compatible o una integración futura por API HTTPS. Consulta las [restricciones de Render](https://render.com/articles/can-i-send-email-over-smtp-from-render).

Si falta SMTP o remitente se oculta el registro público y la API rechaza el alta. Si el primer envío falla, la transacción revierte usuario y cartera. Un fallo de reenvío no elimina la cuenta ni su enlace anterior. Los reenvíos responden de forma genérica para cuentas desconocidas, verificadas o pendientes; una cuenta pendiente recibe como máximo un envío por minuto. También hay un límite de cinco solicitudes por IP cada hora. Los nuevos enlaces anulan los anteriores.

## Protección de datos y sesiones

- Los enlaces contienen 256 bits aleatorios y caducan en 24 horas; solo se guarda su huella SHA-256. El token viaja en el fragmento del enlace y se retira de la barra de direcciones al abrir la página. Confirmar exige POST y CSRF; abrir un enlace no verifica por sí solo.
- TOTP sigue RFC 6238, HMAC-SHA1, seis dígitos y pasos de 30 segundos, con tolerancia de un paso a cada lado. Se rechazan códigos ya usados. El servidor y el móvil deben tener la hora sincronizada.
- Las claves TOTP se cifran con AES-256-GCM y un nonce aleatorio. Los diez códigos de recuperación tienen 128 bits aleatorios cada uno, se almacenan como huellas SHA-256 y su consumo se serializa con un bloqueo de la fila del usuario.
- Tras aceptar la contraseña se elimina la autenticación completa cuando hay TOTP activo. Solo se conserva un desafío de cinco minutos. Las inversiones siguen inaccesibles hasta completar el segundo paso; los intentos tienen límites persistentes por cuenta e IP. La sesión cambia de identificador al completar el segundo factor.
- Activar, desactivar o regenerar códigos incrementa la versión de seguridad y revoca las otras sesiones. La actual se mantiene. Desactivar o regenerar exige contraseña y TOTP o código de recuperación válido.
- Las sesiones conservan sus límites de 30 minutos de inactividad y ocho horas desde el acceso completo. Los secretos y códigos no se incluyen en las copias de carteras ni en las respuestas normales del usuario.
- La aplicación no tiene restablecimiento de contraseña ni recuperación automática si se pierden tanto el autenticador como todos los códigos. Si se pierde la clave de cifrado del servidor, restaurarla desde la copia segura es necesario para los factores existentes.

## Base de datos y pruebas

En desarrollo, `ddl-auto=update` crea los campos al reiniciar. En producción aplica primero `infrastructure/migrations/007_email_verification_mfa.sql`, después de las migraciones anteriores. Es aditiva; no borra cuentas ni inversiones. Una base nueva con `infrastructure/production-schema.sql` ya incluye el cambio.

Desde `backend`, ejecuta `.\mvnw.cmd test` con PostgreSQL local arrancado. Las pruebas verifican enlaces usados/caducados, bloqueo de cuentas pendientes, CSRF, límites, aislamiento de carteras, desafío incompleto/caducado, TOTP contra los vectores oficiales RFC, cifrado autenticado, códigos de recuperación y revocación de sesiones. El correo se sustituye por un remitente simulado en estas pruebas; el buzón local permite probar SMTP de extremo a extremo.

Frontend: `npm.cmd run build` y `npm.cmd run lint` desde `frontend`.
