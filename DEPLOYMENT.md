# Desplegar Trackinv en Render y Neon

La web React y la API Spring Boot se sirven desde una única URL HTTPS. PostgreSQL se aloja en Neon. El repositorio incluye `Dockerfile`, `render.yaml`, el perfil `prod` y un esquema inicial para una base vacía. No necesitas contratar un dominio para empezar: Render proporciona una dirección `onrender.com`.

## 1. Guardar tus inversiones locales

Antes de cambiar de entorno, abre **Copias y exportación** en tu aplicación local y descarga el JSON de cada cartera que quieras llevar a la nube. Estas copias contienen inversiones, objetivos, aportaciones y seguimiento; no contienen tu contraseña ni la caché de cotizaciones. Guarda los archivos fuera del repositorio.

El despliegue no copia automáticamente la base local. Crearemos una cuenta nueva en la nube y recuperaremos esos JSON después. Si necesitas trasladar también cuentas, hashes de contraseñas y toda la caché, eso requiere una migración PostgreSQL completa, distinta de este procedimiento.

## 2. Preparar una base PostgreSQL vacía en Neon

1. Crea tu cuenta en [Neon](https://neon.com/) y un proyecto para Trackinv. Selecciona **PostgreSQL 17** y una región europea cercana a Frankfurt si está disponible.
2. Usa una base nueva y vacía, por ejemplo `neondb`. Abre su **SQL Editor**.
3. Copia y ejecuta el contenido completo de [infrastructure/production-schema.sql](infrastructure/production-schema.sql). Se ejecuta una sola vez; contiene las tablas actuales, sin usuarios ni inversiones de ejemplo. No es un script para actualizar una base existente.
4. Abre **Connect**. Elige la conexión directa, sin el sufijo `-pooler` del hostname: la aplicación ya utiliza un pool pequeño de tres conexiones.
5. Guarda por separado el hostname, nombre de la base, usuario y contraseña. Los introducirás en Render, no en Git ni en el frontend.

La aplicación arranca con `ddl-auto=validate`: comprueba que las tablas coinciden con las entidades y se detiene si falta algo; no crea ni modifica automáticamente el esquema en producción.

## 3. Subir el código a tu repositorio

Sube estos cambios a tu repositorio de GitHub, GitLab o Bitbucket. Puede ser privado. Incluye los archivos nuevos de despliegue y el `package-lock.json`; no incluyas `.env`, claves API ni archivos personales de inversiones.

El Dockerfile compila React, copia `dist` a los recursos estáticos de Spring Boot y genera el JAR con Java 21. El contenedor final se ejecuta con un usuario sin privilegios. El contexto Docker excluye secretos locales, exportaciones, dependencias locales y resultados de pruebas.

## 4. Crear el servicio de Render

1. Crea tu cuenta en [Render](https://render.com/) y conecta tu repositorio.
2. Elige **New → Blueprint**, selecciona el repositorio y la rama con estos cambios.
3. Render leerá el archivo [render.yaml](render.yaml): crea un único servicio web Docker llamado `trackinv`, plan **Free**, región Frankfurt. No crea una base de Render ni otros servicios de pago.
4. Cuando solicite las variables pendientes, introduce:

| Variable | Qué poner |
|---|---|
| `DATABASE_JDBC_URL` | URL JDBC de la base Neon, sin usuario ni contraseña dentro de la URL. Ejemplo abajo. |
| `DATABASE_USERNAME` | Usuario de la conexión de Neon. |
| `DATABASE_PASSWORD` | Contraseña de ese usuario. |
| `BREVO_API_KEY` | Clave API de Brevo para correo transaccional; se guarda solo en el servidor. No uses la clave SMTP. |
| `TWELVE_DATA_API_KEY` | Tu clave de Twelve Data. Se guarda únicamente en el servidor. Si aún no tienes clave, puedes dejarla vacía o quitar esta variable; las funciones de mercado indicarán que falta configuración. |

Ejemplo **sin credenciales**, sustituyendo host y nombre de base:

```text
jdbc:postgresql://ep-tu-endpoint.eu-central-1.aws.neon.tech:5432/neondb?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
```

`verify-full` comprueba el certificado y el hostname, usando el almacén de certificados de Java. No pegues la URL `postgresql://usuario:contraseña@...` directamente: el controlador JDBC usa el formato anterior y recibe las credenciales por separado. La conexión no necesita desactivar TLS.

El Blueprint también configura:

- `SPRING_PROFILES_ACTIVE=prod` y zona horaria `Europe/Madrid`.
- `TRACKINV_SETUP_TOKEN`: Render genera un valor aleatorio para el alta inicial.
- `TRACKINV_REGISTRATION_ENABLED=true`: habilita **Crear cuenta** después del alta del propietario. Cada cuenta recibe una cartera vacía y privada. Usa `false` y vuelve a desplegar si quieres cerrar las altas; las cuentas existentes siguen funcionando.
- Sesiones de 30 minutos sin actividad y un máximo de 8 horas desde el acceso. Puedes cambiarlas con `TRACKINV_SESSION_IDLE_TIMEOUT` y `TRACKINV_SESSION_ABSOLUTE_TIMEOUT`, usando duraciones como `30m` y `8h`.
- Puerto: la aplicación escucha en `0.0.0.0` y utiliza el `PORT` que proporciona Render.
- Cookies de sesión y CSRF seguras, con `SameSite=Lax`; HTTPS termina en el proxy de Render.
- Comprobación de actividad en `/api/health`, que solo devuelve `{"status":"UP"}` y no expone datos. Es una comprobación ligera del proceso, no una consulta a la base en cada petición.

Pulsa **Deploy** y espera al estado saludable. Las credenciales y la clave de mercado se introducen como variables de ejecución; no se usan como argumentos de compilación ni se incorporan a la web.

## 5. Crear la cuenta y recuperar las carteras

1. En Render, abre el servicio y su sección **Environment**. Consulta el valor generado de `TRACKINV_SETUP_TOKEN`.
2. Abre la URL HTTPS del servicio. En el formulario inicial introduce esa clave, tu nombre, email y una contraseña nueva. Completa la confirmación de propiedad que pide el formulario.
3. Después del alta, retira `TRACKINV_SETUP_TOKEN` de las variables de Render y despliega otra vez. La cuenta ya está guardada y el acceso normal no necesita esa clave. El Blueprint no publica el valor generado en el repositorio.
4. Inicia sesión, entra en **Copias y exportación**, selecciona uno de los JSON locales, revisa el contenido y confirma su recuperación. Repite con las demás carteras. La recuperación crea carteras independientes; no sobrescribe la cartera inicial.
5. Consulta las referencias desde **Cotizaciones** cuando necesites reconstruir la caché. Los precios que tu plan de Twelve Data no cubra seguirán sujetos a esa limitación.

## 6. Verificar el despliegue

- Abre `/api/health`: debe devolver `UP` sin pedir login.
- Abre `/portfolio` o `/evolution` directamente y recarga: debe cargar React, y pedir tu sesión si no has entrado.
- En una ventana privada, `/api/assets` debe responder `401`; la interfaz pública no da acceso a tus inversiones.
- Inicia sesión y comprueba el contenido recuperado, las divisas y los totales.
- Descarga una nueva copia JSON desde la nube y guárdala fuera del servicio.

El frontend utiliza `/api` en el mismo origen; no necesitas otra URL de API ni configurar CORS. Las rutas públicas de React solo entregan la interfaz. La API sigue comprobando sesión, CSRF en escrituras y propiedad de cada cartera.

El registro exige confirmar el email antes de acceder. Configura `TRACKINV_PUBLIC_URL` con la URL HTTPS real de Render, `TRACKINV_MAIL_FROM` con un remitente registrado y verificado en Brevo, y `BREVO_API_KEY` con una clave API de Brevo. El backend usa la API HTTPS de Brevo; no uses la clave SMTP. El registro queda cerrado si falta la clave API o el remitente; un fallo al enviar el primer correo revierte el alta. Brevo puede exigir autenticación del dominio remitente o sustituir remitentes de dominios gratuitos. La recuperación de contraseña por correo todavía no está disponible.

El Blueprint genera `TRACKINV_MFA_ENCRYPTION_KEY` para proteger las claves del autenticador. Conserva este valor entre despliegues y guarda una copia segura fuera del repositorio. Cambiarlo sin una migración de claves impide descifrar los segundos factores existentes. El usuario activa TOTP desde **Perfil → Seguridad de la cuenta** y guarda sus diez códigos de recuperación.

El acceso tiene esperas progresivas por cuenta y límites adicionales por IP; el registro, el reenvío de confirmaciones y la configuración inicial también tienen cuotas. Los contadores permanecen en PostgreSQL aunque Render reinicie el proceso. Tomcat procesa la IP reenviada por los proxies internos de confianza, de derecha a izquierda, para evitar confiar en una dirección arbitraria añadida al principio de `X-Forwarded-For`.

## Actualizaciones y límites gratuitos

Los despliegues automáticos están desactivados en el Blueprint. Para actualizar, sube el cambio y elige **Manual Deploy → Deploy latest commit** en Render. Si un cambio requiere migración de base de datos, revisa y aplica primero su script; `validate` no sustituye un sistema de migraciones. No vuelvas a ejecutar el esquema inicial sobre una base existente.

Para actualizar una base que ya tenía cuentas antes de incorporar los límites de acceso, ejecuta una vez [infrastructure/migrations/006_auth_security.sql](infrastructure/migrations/006_auth_security.sql) antes del despliegue. Añade la tabla de contadores sin cambiar usuarios ni inversiones. Las bases nuevas creadas con el esquema actual ya la incluyen.

Para incorporar el correo verificado y el segundo factor aplica también [infrastructure/migrations/007_email_verification_mfa.sql](infrastructure/migrations/007_email_verification_mfa.sql) antes del despliegue. Las cuentas existentes siguen pudiendo acceder; las siguientes altas públicas requieren confirmación por correo. Una base nueva con el esquema actual ya incluye estos campos.

Para actualizar una base existente con aportaciones recurrentes, ejecuta [infrastructure/migrations/008_contribution_asset.sql](infrastructure/migrations/008_contribution_asset.sql) en el SQL Editor de la misma rama y base de Neon que usa Render. La migración añade `recurring_contributions.asset_id` como vínculo opcional y conserva las aportaciones existentes. Después, vuelve a desplegar y comprueba `/api/health`. Las bases nuevas creadas con el esquema actual ya incluyen la columna.

Render Free puede suspender el proceso tras un periodo sin visitas. La siguiente entrada tardará más y es posible que tengas que iniciar sesión de nuevo porque las sesiones están en memoria. Las inversiones permanecen en Neon. El sistema de archivos del servicio es efímero; las copias descargadas deben guardarse en tu ordenador u otro almacenamiento duradero.

Los límites gratuitos de cómputo, almacenamiento y tráfico siguen aplicando. Este montaje está orientado a probar la aplicación y al uso personal con esas limitaciones. Para disponibilidad constante se puede cambiar el plan de cómputo conservando la misma base y el mismo empaquetado. Mantén copias fuera de la aplicación y consulta los límites vigentes antes de elegir o cambiar un plan.

## Construir el contenedor localmente

Desde la raíz del proyecto:

```powershell
docker build -t trackinv:local .
```

La imagen activa `prod` y exige las variables de base de datos. Para arrancarla utiliza una base de pruebas con el esquema aplicado y un archivo de variables local fuera de Git:

```powershell
docker run --rm --env-file .env.deploy.local -p 127.0.0.1:8081:8080 trackinv:local
```

Ese archivo puede contener:

```dotenv
DATABASE_JDBC_URL=jdbc:postgresql://host-de-pruebas:5432/base_de_pruebas?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
DATABASE_USERNAME=tu_usuario
DATABASE_PASSWORD=tu_contraseña
TRACKINV_SETUP_TOKEN=una_clave_aleatoria_de_al_menos_24_caracteres
SESSION_COOKIE_SECURE=false
```

`SESSION_COOKIE_SECURE=false` solo permite probar con HTTP en `localhost`. En Render se mantiene el valor seguro predeterminado; no copies esa excepción al despliegue HTTPS. En esta prueba local la base debe ser accesible desde Docker, no mediante el `localhost` del propio contenedor. No necesitas detener la instancia local de PostgreSQL que ya utilizas para desarrollar.

## Documentación de los proveedores

- [Desplegar Docker en Render](https://render.com/docs/docker).
- [Formato del Blueprint de Render](https://render.com/docs/blueprint-spec).
- [Conectar Java con Neon](https://neon.com/docs/guides/java).
- [TLS y verificación de certificados en pgJDBC](https://jdbc.postgresql.org/documentation/ssl/).
- [Límites gratuitos de Render](https://render.com/docs/free) y [planes de Neon](https://neon.com/pricing).
