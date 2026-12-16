# Trackinv – Personal Investment Tracker

## 1. Descripción del proyecto

Para desplegar la web y la API en una única URL de Render con PostgreSQL en Neon, consulta [la guía de despliegue](DEPLOYMENT.md). Incluye el esquema inicial, las variables necesarias y la recuperación de carteras locales. El contenedor utiliza el perfil `prod`, valida el esquema sin modificarlo y mantiene la configuración local de desarrollo.

**Trackinv** es una aplicación web personal para gestionar, controlar y analizar una cartera de inversiones desde un único lugar.

El objetivo es desarrollar una herramienta que permita registrar las inversiones realizadas en diferentes plataformas, consultar la composición de la cartera, realizar un seguimiento de las operaciones y analizar la evolución del patrimonio invertido.

La aplicación está pensada inicialmente para uso personal, pero se desarrollará con una arquitectura organizada y escalable que permita incorporar nuevas funcionalidades en el futuro.

La idea principal es tener una visión global de todas las inversiones, independientemente de dónde estén depositadas.

## 2. Objetivos principales

La aplicación debe permitir:

- Gestionar diferentes activos financieros.
- Registrar compras, ventas, dividendos y comisiones.
- Agrupar las inversiones por plataforma o broker.
- Consultar las posiciones actuales de cada activo.
- Conocer el capital invertido.
- Consultar la rentabilidad y evolución histórica de la cartera.
- Visualizar la distribución de las inversiones por tipo de activo y plataforma.
- Importar operaciones mediante archivos Excel o CSV.
- Consultar estadísticas y gráficos para analizar la evolución de las inversiones.

La aplicación debe priorizar la precisión de los datos financieros, la facilidad de uso y la claridad de la información.

### Objetivos y distribución por cartera

La sección **Objetivos y rebalanceo** permite guardar, editar o retirar un importe objetivo con fecha y divisa en cada cartera. El progreso usa el capital neto registrado (compras menos ventas) de esa divisa, no depósitos bancarios ni valor de mercado. Si los movimientos contienen importes estimados, se indica. La aportación mensual orientativa reparte lo pendiente entre los meses hasta la fecha, incluido el mes actual, redondeando al céntimo hacia arriba y sin presuponer rentabilidades. Una fecha vencida sin alcanzar el objetivo no genera una aportación mensual ficticia. Las valoraciones estimadas se muestran aparte cuando están completas y tienen precios de los últimos siete días.

Cada divisa admite una distribución objetivo por activo, manteniendo separados los registros del mismo instrumento en distintos brokers. Los pesos admiten dos decimales y deben sumar exactamente 100 %. Retirar una distribución no borra activos ni operaciones. Los activos con peso 0 % siguen incluidos en el valor total y pueden tener un ajuste de reducción. Si se elimina o cambia de divisa un activo y los pesos dejan de sumar 100 %, hay que revisar la distribución.

El rebalanceo compara pesos actuales y objetivo, muestra la desviación en puntos porcentuales y los importes teóricos para redistribuir el valor actual. Utiliza las estimaciones basadas en referencias de mercado del análisis existente, no valoraciones oficiales del fondo. Se bloquean todos los ajustes de una divisa si falta alguna valoración, hay cantidades incompletas, faltan fechas, las cotizaciones tienen más de siete días, proceden del futuro o el total es cero. Los avisos de calidad del proveedor permanecen visibles. No combina divisas, no contabiliza efectivo externo y no incluye comisiones, impuestos ni nuevas aportaciones. No ejecuta ni registra operaciones. Mientras se editan pesos, se ocultan los ajustes guardados hasta guardar y recalcular.

Los importes objetivo se redondean hacia abajo a céntimos y los céntimos restantes se distribuyen por mayor resto, con desempate por identificador del activo; así los valores objetivo suman exactamente el valor total y los ajustes netos suman cero. Los cálculos financieros se realizan con `BigDecimal` en el backend.

API con sesión y cartera activa: `GET /api/portfolio/plan`, `PUT /api/portfolio/plan/goal` (`amount`, `date`, `currency`; importe y fecha nulos retiran el objetivo) y `PUT /api/portfolio/plan/allocation` (`currency`, `weights: [{assetId, percent}]`; lista vacía retira la distribución de esa divisa). Las escrituras requieren CSRF y validan la propiedad de los activos. Los datos se guardan en columnas opcionales de `portfolios` y `assets`; no modifican el historial. En desarrollo `ddl-auto=update` crea las columnas al reiniciar. Para instalaciones que gestionen el esquema manualmente se incluye `infrastructure/migrations/003_portfolio_planning.sql`, aditiva e idempotente.

## 3. Tipos de activos

La aplicación debe contemplar inicialmente las siguientes categorías:

- **Funds:** fondos de inversión.
- **ETF:** fondos cotizados.
- **STOCK:** acciones.
- **CRYPTO:** criptomonedas.
- **OTHER:** otros activos.

La arquitectura debe permitir incorporar nuevas categorías en el futuro sin tener que modificar completamente el modelo de datos.

## 4. Gestión de activos y plataformas

Un aspecto importante del diseño es que un mismo instrumento financiero puede estar contratado en diferentes plataformas.

Por ejemplo:

- MSCI World – MyInvestor.
- MSCI World – Otra plataforma.
- Bitcoin – Binance.
- Bitcoin – Trade Republic.

Aunque dos activos representen el mismo instrumento financiero, deben poder existir como registros independientes si pertenecen a plataformas diferentes.

Por tanto, cada activo estará asociado a una plataforma concreta.

Los datos principales de un activo serán:

- Identificador interno.
- Nombre.
- Identificador externo (ISIN, ticker o identificador de criptomoneda).
- Tipo de activo.
- Plataforma o broker.
- Divisa.
- Fecha de creación.

## 5. Gestión de operaciones

Las operaciones serán la fuente principal de información para calcular las posiciones de la cartera.

Cada operación estará asociada a un activo y tendrá, como mínimo:

- Identificador.
- Activo asociado.
- Tipo de operación.
- Fecha.
- Cantidad de participaciones o unidades.
- Precio unitario.
- Comisiones.
- Importe total.
- Notas opcionales.

Tipos de operaciones iniciales:

- BUY: compra.
- SELL: venta.
- DIVIDEND: dividendo.
- FEE: comisión.

Es importante que las operaciones se almacenen individualmente y no se sobrescriban los datos históricos de las inversiones.

Las posiciones actuales deberán calcularse a partir de las operaciones registradas.

En el futuro habrá que contemplar situaciones como:

- Compras periódicas.
- Ventas parciales.
- Dividendos.
- Comisiones.
- Diferentes divisas.
- Traspasos entre fondos.
- Splits y otros eventos corporativos.

Los cálculos financieros deberán diseñarse teniendo en cuenta estos casos.

## 6. Arquitectura tecnológica

El proyecto utiliza una arquitectura frontend-backend con una base de datos relacional.

### Frontend

- React.
- TypeScript.
- Vite.
- Tailwind CSS.
- React Router.
- Axios.
- Recharts.
- Lucide React.

El frontend será responsable de la interfaz gráfica, navegación, formularios, visualizaciones y comunicación con el backend.

### Backend

- Java 21.
- Spring Boot.
- Spring Data JPA.
- Hibernate.
- Maven.

El backend será responsable de:

- Lógica de negocio.
- Validación de datos.
- Gestión de activos.
- Gestión de operaciones.
- Cálculos financieros.
- Exposición de endpoints REST.
- Comunicación con PostgreSQL.

### Base de datos

- PostgreSQL 17.
- Docker Compose.

La base de datos almacenará los activos, operaciones y futuras entidades necesarias para el funcionamiento de la aplicación.

## 7. Estructura del proyecto

La estructura actual es:

```text
trackinv/
│
├── backend/
│   ├── src/main/java/com/trackinv/
│   │   ├── config/
│   │   ├── controller/
│   │   ├── dto/
│   │   ├── exception/
│   │   ├── model/
│   │   ├── repository/
│   │   └── service/
│   │
│   ├── src/main/resources/
│   │   └── application.properties
│   │
│   ├── pom.xml
│   └── mvnw.cmd
│
├── frontend/
│   ├── src/
│   │   ├── components/
│   │   │   ├── dashboard/
│   │   │   └── layout/
│   │   ├── layouts/
│   │   ├── pages/
│   │   ├── services/
│   │   ├── types/
│   │   └── utils/
│   │
│   └── package.json
│
├── infrastructure/
│   └── docker-compose.yml
│
└── README.md
```

Esta estructura puede evolucionar conforme aumente la complejidad del proyecto, pero se debe mantener una separación clara de responsabilidades.

## 8. Estado actual del desarrollo

El proyecto se encuentra en una fase inicial de desarrollo (MVP).

### Implementado

- [x] Acceso privado con sesión, contraseñas con hash y protección CSRF.
- [x] Varias carteras por usuario, con nombre y objetivo, y datos aislados en la API.
- [x] Evolución histórica del capital neto y del valor estimado por cartera y divisa.
- [x] Exportación CSV y copia JSON recuperable en una cartera independiente.
- [x] Lista de seguimiento por cartera, con consulta explícita de históricos.
- [x] Creación del proyecto frontend con React y TypeScript.
- [x] Configuración de Vite.
- [x] Instalación de Tailwind CSS.
- [x] Configuración de React Router.
- [x] Instalación de Axios, Recharts y Lucide React.
- [x] Creación de la estructura básica de navegación.
- [x] Creación de las páginas iniciales.
- [x] Dashboard conectado a los datos registrados mediante la API.
- [x] Configuración del proyecto Spring Boot.
- [x] Configuración de Java 21.
- [x] Configuración de PostgreSQL mediante Docker.
- [x] Creación de las entidades Asset e InvestmentTransaction.
- [x] Creación de los enums AssetType y TransactionType.
- [x] Creación de los repositorios JPA.
- [x] Creación automática de las tablas assets e investment_transactions.

### Seguimiento del MVP

- [x] Crear los DTOs y servicios de activos.
- [x] Crear los endpoints REST para gestionar activos.
- [x] Crear los DTOs y servicios de operaciones.
- [x] Crear los endpoints REST para gestionar operaciones.
- [ ] Validar y probar la API.
- [x] Conectar React con Spring Boot mediante Axios.
- [x] Sustituir los datos ficticios del dashboard por datos reales.
- [ ] Implementar la gestión de activos desde la interfaz.
- [x] Implementar la gestión de operaciones desde la interfaz (crear, revisar, editar y eliminar).
- [x] Calcular las posiciones actuales (con indicador de cantidades incompletas en importaciones).
- [ ] Implementar estadísticas y rentabilidad.
- [ ] Implementar importación de Excel y CSV.

También existen importadores específicos de MyInvestor y Trade Republic, análisis por divisa e integración de históricos de mercado. Esto no equivale a disponer de un importador genérico ni de valoraciones oficiales para todos los activos: parte del análisis utiliza estimaciones basadas en un instrumento de referencia.

### Compras de Trade Republic

En **Añadir operación → Trade Republic**, sube el CSV de movimientos. La vista previa muestra las filas `BUY` en EUR con fecha, identificador, unidades, precio e importe verificables. El importador utiliza la clase indicada en el archivo. Los productos marcados como `FUND` se muestran como **Fondo**, y los marcados como `ETF` como **ETF**. Los bonos, derivados y otras clases sin categoría propia se guardan como **Otro**. En las compras de bonos, el importe del CSV puede incluir intereses corridos. El coste total conserva ese importe y añade las comisiones e impuestos registrados por separado.

Cuando el identificador coincide con un activo de Trade Republic en la cartera activa, la importación reutiliza ese activo y conserva su clasificación. Puedes volver a subir un CSV anterior para incorporar compras de otros productos. Los identificadores de transacción impiden duplicar las compras ya importadas. Se omiten las ventas, dividendos, Saveback, migraciones y movimientos de efectivo o tarjeta.

La interfaz permite consultar activos y operaciones, editar el símbolo de mercado y crear activos y operaciones desde la entrada manual. Transacciones también permite editar y eliminar operaciones con revisión y confirmación; siguen pendientes los formularios generales de edición y borrado de activos. Hay pruebas unitarias y de integración de integridad del historial, permisos, importaciones, objetivos, rebalanceo, aportaciones y cotizaciones. La cobertura se amplía de forma incremental y no constituye una validación de todos los posibles escenarios financieros.

### Evolución de la cartera

**Evolución** reconstruye el histórico diario desde las operaciones de la cartera seleccionada, con intervalos y divisas independientes. Compara el capital neto (compras menos ventas) con el valor estimado de las unidades que se conservan. El resultado económico estimado añade ventas y dividendos netos y resta compras y comisiones independientes; no representa una rentabilidad TWR ni un valor oficial. El gráfico admite arrastre para ampliar y doble clic para restablecer el intervalo consultado.

El backend utiliza `BigDecimal`, lotes FIFO y la evolución del instrumento de referencia desde cada compra, sin multiplicar las unidades del fondo por el precio bruto de un ETF distinto. Las ventas parciales reducen los lotes correspondientes. No incluye efectivo externo ni supone reinversiones de dividendos. Una comparación entre valor y capital neto, por sí sola, no equivale a beneficio cuando existen retiradas, ventas o dividendos.

`GET /api/portfolio/evolution?from=AAAA-MM-DD&to=AAAA-MM-DD` lee únicamente la caché: no consume consultas de Twelve Data. Los cierres y, cuando proceda, el cambio EUR/USD deben estar disponibles en la fecha correspondiente o en los siete días anteriores, sin usar datos futuros. Si faltan precios de compra o de valoración, la divisa es incompatible o las cantidades son incompletas, el valor agregado se devuelve nulo y la curva se interrumpe; no se presenta la suma parcial como valor de toda la cartera. Las operaciones futuras se excluyen hasta su fecha y se señalan. El intervalo máximo es de 100 años; las fechas se pueden acotar para consultar un historial más reciente. Desde **Cotizaciones** se pueden actualizar explícitamente las referencias necesarias.

### Exportación y recuperación

**Copias y exportación** exporta la cartera seleccionada. Cambia de cartera en el encabezado para copiar otra. El JSON `trackinv-portfolio`, versión 1, incluye activos separados por sus identificadores, operaciones originales con importes decimales como texto, objetivo, pesos objetivo, planes de aportaciones y sus vínculos, y seguimiento. No incluye cuentas de acceso, contraseñas, claves API, preferencias locales de interfaz ni la caché compartida de mercado. Los identificadores internos y las referencias de importación se reasignan al recuperar para aislar la nueva cartera; no se recalculan netos a partir de unidades y precio ni se modifican notas o marcas de fiabilidad. Las referencias nuevas pertenecen a la cartera recuperada; para evitar duplicados, revisa las coincidencias antes de volver a importar archivos del broker en esa copia.

La recuperación admite JSON de hasta 10 MB: primero valida y muestra el contenido sin guardar. Al confirmar, crea una cartera independiente en el usuario autenticado, sin mezclar ni borrar las existentes. La operación es transaccional; valida relaciones, precisión decimal, cronología y unidades suficientes antes de guardar. La huella del archivo, por usuario, impide recuperar dos veces el mismo archivo y las recuperaciones concurrentes del mismo usuario se serializan. **Abrir cartera recuperada** la selecciona en el espacio de trabajo. Los límites de una copia son 5.000 activos, 50.000 operaciones, 1.000 planes, 12.000 vínculos y 1.000 productos en seguimiento.

Los CSV de activos y operaciones usan UTF-8 con BOM, separador `;`, campos entre comillas y protección de celdas que puedan interpretarse como fórmulas. Sirven para consulta en hojas de cálculo; el formato de recuperación es el JSON, que conserva los decimales sin conversiones de JavaScript o Excel.

API: `GET /api/portfolio/backup`, `GET /api/portfolio/backup/assets.csv`, `GET /api/portfolio/backup/transactions.csv`, `POST /api/portfolio/backup/preview` (multipart `file`) y `POST /api/portfolio/backup/restore` (multipart `file`, `digest` de la revisión). La lectura exige sesión y cartera propia; revisar y recuperar exigen sesión y CSRF. Una copia puede recuperarse en otro usuario únicamente si este dispone del archivo y confirma su recuperación, sin confiar en identificadores de usuarios o carteras del archivo.

### Lista de seguimiento

**Seguimiento** permite guardar nombre, símbolo de mercado, divisa y notas por cartera. Puedes usar el buscador existente o introducir los datos manualmente. Guardar, listar o quitar productos no crea activos ni operaciones y no consulta al proveedor. **Ver curva** consulta explícitamente el histórico con la misma caché y restricciones de acceso del proveedor; muestra cierres reales en la divisa informada y avisos del proveedor. Se conserva la separación entre las inversiones registradas y los productos que solo se observan. Los símbolos repetidos en la misma cartera y divisa se rechazan.

API: `GET /api/watchlist`, `POST /api/watchlist`, `DELETE /api/watchlist/{id}` y `POST /api/watchlist/{id}/history`. Todas las operaciones están aisladas por la cartera activa; las escrituras y consultas explícitas del proveedor requieren CSRF.

La migración `infrastructure/migrations/005_evolution_backup_watchlist.sql` crea únicamente las tablas de seguimiento y recibos de recuperación. En desarrollo `ddl-auto=update` crea las tablas al reiniciar el backend. La evolución reutiliza el índice existente de precios y no requiere duplicar posiciones ni guardar un histórico financiero paralelo.

### Presentación y navegación

La navegación principal tiene cuatro destinos y una acción para registrar o importar operaciones. Las vistas de cada sección están en el encabezado:

| Entrada | Qué se consulta |
|---|---|
| **Resumen** | Capital neto registrado, posiciones y últimas operaciones. |
| **Cartera** | **Activos** para revisar instrumentos y sus referencias, **Operaciones** para consultar y corregir el historial y **Seguimiento** para guardar productos que se quieren observar. |
| **Rendimiento** | **Análisis** para consultar valoraciones y distribución, **Evolución** para ver el histórico y **Cotizaciones** para diagnosticar precios o referencias pendientes. |
| **Planificación** | **Objetivos y rebalanceo** para fijar una meta y pesos por activo, y **Aportaciones** para gestionar las compras mensuales. |
| **Añadir operación** | Entrada manual e importaciones de MyInvestor, Inversis y Trade Republic. |

En móvil, la barra inferior ofrece Resumen, Cartera, Añadir y Más. **Más** abre el menú principal. El menú de perfil incluye **Copias y exportación**, **Seguridad de la cuenta** y **Apariencia**.

El botón de ayuda del encabezado abre una guía que recorre las pantallas de la aplicación y resalta los elementos que explica. Se ofrece en la primera visita de cada cuenta en ese navegador. Se puede avanzar, retroceder o cerrar con Escape. Al salir se vuelve a la página desde la que se abrió.

La interfaz utiliza un sistema visual común de tarjetas, tipografía, colores y encabezados. El resumen destaca el capital neto registrado por divisa, distingue el recuento de activos de su valor de mercado y ofrece accesos a objetivos, aportaciones y cotizaciones. Los datos siguen procediendo de la API; las formas decorativas no representan gráficos de rendimiento.

El menú del perfil incluye **Apariencia: Sistema, Claro y Oscuro**. La preferencia se guarda en este navegador y se sincroniza entre sus pestañas. Sistema sigue los cambios de apariencia del dispositivo; es el modo predeterminado. El tema se aplica antes de cargar React para evitar un destello del tema contrario. Formularios, diálogos, avisos y gráficos comparten la paleta correspondiente.

El tema oscuro utiliza fondos carbón, superficies grafito y texto gris claro. El verde queda reservado a la marca, las acciones y los indicadores positivos; los avisos conservan sus colores semánticos.

Las posiciones utilizan iniciales de cada activo como identificador visual, sin flechas decorativas. **Ver todas** permite buscar por activo o plataforma y filtrar por divisa; muestra una tabla en escritorio y tarjetas en móvil, manteniendo las advertencias de unidades incompletas e importes estimados. Cada plataforma conserva sus posiciones independientes.

En la curva del producto, las compras se representan con círculos pequeños y las ventas con aros, que se distinguen incluso cuando coinciden en el mismo cierre. El detalle al pasar el ratón conserva las operaciones originales y sus advertencias. Arrastrar con el botón izquierdo sobre el gráfico previsualiza un intervalo y amplía ese rango al soltar, en cualquiera de los dos sentidos. Escape cancela la selección; **Restablecer rango** o **Todo** recupera el histórico completo. Los campos de fecha y los periodos rápidos siguen disponibles, también para uso con teclado o móvil. El zoom filtra las cotizaciones descargadas, sin consultar de nuevo al proveedor ni modificar las operaciones.

La previsualización del arrastre utiliza una capa independiente actualizada mediante `requestAnimationFrame`. Durante el gesto no actualiza el estado de React ni reconstruye el SVG de Recharts; el intervalo se aplica al soltar el ratón. El cálculo de fechas usa los puntos ya visibles, sin recorrer el histórico en cada movimiento.

Un doble clic izquierdo sobre el gráfico restablece el histórico completo, igual que **Restablecer rango** o **Todo**, también si el intervalo se eligió mediante fechas o periodos rápidos.

El inicio utiliza una composición compacta que se adapta al alto disponible en escritorio (a partir de 1024 × 600 px útiles). Muestra dos posiciones y dos operaciones recientes, con sus recuentos totales. **Ver todas** en posiciones abre el detalle completo en un diálogo; el historial completo de operaciones permanece en Transacciones. El selector de divisa muestra cada capital por separado, sin sumar monedas distintas. Las tarjetas y los accesos rápidos tienen tamaños acotados, sin ocultar información mediante un recorte global. En móvil y en ventanas de menor altura se mantiene la disposición vertical para conservar la legibilidad. Crear o editar carteras abre un panel flotante que no desplaza el resumen.

La marca se presenta como **Trackinv**. En escritorio, el control de plegado se encuentra arriba junto a la marca; en modo compacto permanece arriba para ampliar la navegación. El perfil está al pie de la barra y abre un menú con los datos de la cuenta y **Cerrar sesión**. El menú admite clic exterior, Escape y apertura con teclado; al cerrar con Escape devuelve el foco al perfil. También está disponible dentro del menú móvil, donde Escape cierra primero las opciones del perfil antes de cerrar la navegación.

En escritorio el menú del perfil se abre a la derecha de la barra, también cuando está plegada. En móvil se coloca sobre el perfil para mantenerse dentro del menú de navegación. La flecha derecha lo abre con teclado y la izquierda lo cierra.

Los recursos de marca vectoriales están en `frontend/public/brand`: `trackinv-logo.svg` es la marca horizontal, `trackinv-mark.svg` el icono con fondo verde, `trackinv-symbol.svg` el símbolo con fondo transparente y `trackinv-mark-inverse.svg` la variante para fondos oscuros. El símbolo utiliza una T geométrica con un pliegue menta. La aplicación reutiliza estos recursos en la navegación, el acceso a la cuenta y el favicon. La marca horizontal conserva el texto como texto SVG con fuentes de sistema.

El favicon dispone además de PNG de 16 y 32 px, ICO en `public/favicon.ico` e icono Apple de 180 px, exportados del mismo SVG. `frontend/index.html` declara los formatos y versiona sus URLs para renovar el icono que el navegador pudiera conservar en caché. Los archivos también se copian al compilar para producción.

En escritorio, la navegación se agrupa en patrimonio, planificación y herramientas y se puede plegar. Esa preferencia visual se guarda localmente, sin modificar la cartera seleccionada ni los permisos. En pantallas inferiores a 1024 px se utiliza un menú modal con cierre por Escape, foco de teclado y una barra inferior de accesos rápidos. Las tablas anchas se desplazan dentro de sus tarjetas; los formularios aprovechan el ancho disponible. El encabezado permanece fijo en escritorio y se desplaza en móvil, donde la barra inferior mantiene los accesos disponibles. El acceso a la cuenta presenta un formulario prioritario en móvil.

Los colores y componentes visuales están definidos en `frontend/src/index.css`, `components/PageHeading.tsx` y `components/layout`. Se mantiene el estilo semántico de ganancias, pérdidas y avisos, se respeta la preferencia de reducir movimiento y no se requieren fuentes remotas ni dependencias nuevas. Las pantallas se cargan bajo demanda con `React.lazy` y un estado de carga que conserva la navegación. Para verificar cambios visuales, comprueba los flujos de importación, edición, cambio de cartera y planificación tanto en escritorio como a 320, 390 y 768 px, incluido el menú, Escape y los diálogos.

### Edición y eliminación de operaciones

En **Cartera → Operaciones**, cada operación tiene acciones **Editar** y **Eliminar** en escritorio y móvil. El editor obtiene los valores decimales como cadenas de texto mediante `GET /api/transactions/{id}/details`, evitando convertirlos a números de JavaScript para reenviarlos. Permite corregir activo, tipo, fecha, hora, unidades, precio, gastos y notas. En dividendos, el backend reconstruye el bruto a partir del neto y sus gastos. También se pueden verificar expresamente las marcas de importe estimado y fecha de orden con el justificante.

`POST /api/transactions/{id}/preview` valida el cambio sustituyendo la operación existente, sin duplicarla en el cálculo de posición ni guardar nada. La revisión muestra el importe anterior y el nuevo, la diferencia, unidades, precio, gastos, notas y marcas de fiabilidad. Si solo se cambian datos como notas o fechas, se conserva el neto original importado aunque difiera de unidades × precio; cambios económicos recalculan el importe. La referencia de importación se mantiene. Las operaciones incompletas requieren introducir sus unidades y precio antes de guardar. La confirmación envía `PUT /api/transactions/{id}` y vuelve a validar el historial completo, incluidas las ventas posteriores.

El borrado muestra la operación y requiere una confirmación explícita antes de `DELETE /api/transactions/{id}`. Se bloquean cambios o borrados que dejan ventas sin unidades suficientes. Borrar una operación o cambiar su activo, datos económicos, fecha o marcas de fiabilidad elimina sus vínculos con aportaciones; corregir solo sus notas mantiene el vínculo. Las posiciones y objetivos se calculan nuevamente desde el historial.

### Aportaciones mensuales

En **Aportaciones**, crea planes independientes por cartera con nombre, importe, divisa, primera fecha y fecha final opcional. Se generan pendientes por mes al consultar el calendario; los vencimientos del día 31 usan el último día de los meses más cortos sin desplazar el día de los meses siguientes. Se distinguen pendientes, vencidas, completadas, pausadas y fuera del periodo, con totales separados por divisa.

Puedes elegir un activo del plan o seleccionarlo al confirmar, también en planes anteriores. Desde el día previsto, la campana de la cabecera muestra cuántas aportaciones quedan por confirmar en la cartera activa. Al pulsarla se abre el panel de notificaciones. Consultarlo mantiene el contador hasta que se resuelvan las aportaciones. **Revisar aportaciones** abre el mes pendiente más antiguo. El aviso se mantiene al cambiar de mes. Pausar un plan suspende sus avisos y conserva las compras completadas. **Eliminar plan** pide confirmación y borra definitivamente el plan, sus avisos y los vínculos de todos los meses. Los activos y las operaciones permanecen en la cartera.

Cuando el bróker ejecute la compra, pulsa **Confirmar compra**. Comprueba la fecha y hora de ejecución, el total pagado (incluidos gastos), las comisiones e impuestos. Indica el precio unitario o las unidades. El servidor calcula el dato que falta sobre el importe sin gastos con ocho decimales y redondeo HALF_UP, y comprueba el total al céntimo. Revisa el resultado y pulsa **Registrar compra y completar**. Se guardan la compra y el vínculo en una sola transacción. Si el total difiere del plan, se exige aceptación explícita. Los totales completados usan el importe real.

Si la compra ya figura en Transacciones, elige **Usar compra existente** para evitar duplicarla. Se mantiene una compra verificada por aportación, de la misma cartera, mes, divisa y activo si se especificó. Desvincular conserva la operación. Los avisos son internos. Trackinv no ejecuta órdenes ni transferencias.

En producción aplica `infrastructure/migrations/008_contribution_asset.sql` antes de actualizar la API. Añade el activo opcional sin modificar el historial.

API con sesión, cartera activa y CSRF en escrituras: `GET /api/contributions?month=AAAA-MM`, `POST /api/contributions`, `PATCH /api/contributions/{id}` con `active`, `PUT /api/contributions/{id}/months/{month}` con `transactionId` y `confirmDifference` opcional, y `DELETE` en esa misma ruta para desvincular. Los planes y vínculos se guardan en `recurring_contributions` y `contribution_completions`.

### Estado de cotizaciones

**Cotizaciones** muestra por activo y plataforma: referencia, último precio disponible y su divisa, fecha de descarga, último intento, errores y avisos de calidad. Distingue referencias recientes (hasta siete días), antiguas o con fecha inválida, sin referencia, sin consultar y con error de acceso. Siempre identifica la valoración como una estimación basada en referencias de mercado. Si falla una actualización, conserva el histórico y muestra el motivo del último fallo sin exponer claves ni URLs del proveedor.

`GET /api/market-data/status` solo consulta la caché y los activos de la cartera activa, sin descargar históricos ni consumir consultas de Twelve Data. El botón **Consultar** usa `POST /api/market-data/status/{assetId}/check`, comprueba la propiedad del activo y reutiliza la caché diaria y la espera de un minuto tras intentos fallidos. Los errores anteriores al primer uso de esta función pueden aparecer inicialmente como «Sin consultar» hasta realizar una nueva comprobación.

La migración aditiva `infrastructure/migrations/004_contributions_and_quote_status.sql` crea las tablas de aportaciones y el campo de diagnóstico de cotizaciones, y amplía las notas de las operaciones a `TEXT` sin truncarlas. En desarrollo `ddl-auto=update` crea o actualiza el esquema al reiniciar. La API sigue limitando las notas editables a 1000 caracteres.

### Importación de MyInvestor mediante Inversis

En **Añadir operación → Inversis · MyInvestor**, selecciona el archivo original de movimientos `salida.xls`. Este exportador genera una tabla HTML con extensión `.xls`, no un libro de Excel binario. El importador admite ese formato original (o la misma tabla `.html`), hasta 1 MB y 5.000 filas; no admite conversiones a XLSX ni otras tablas de Excel. Se utiliza [jsoup](https://jsoup.org/download) para interpretar el HTML y su codificación, sin ejecutar el contenido ni realizar peticiones externas.

La primera versión admite **suscripciones de fondos**. Crea los fondos que falten como `FUND`, en la plataforma **MyInvestor** y dentro de la cartera activa; reutiliza un activo existente solo cuando ISIN, plataforma, divisa y tipo son compatibles y no hay ambigüedad. Ventas, traspasos y otros movimientos se muestran como no admitidos y se omiten.

La vista previa permite revisar fecha de operación y liquidación, referencia de operación, ISIN, participaciones, precio neto e importe neto. También muestra participaciones × precio, redondeado a dos decimales con `HALF_UP`, y la **diferencia = neto del archivo − cálculo**, con signo. Por ejemplo: 50,00 € − 49,88 € = +0,12 €. Las compras conservan los tres números originales del archivo, aunque no cuadren al céntimo.

Si una operación seleccionada tiene diferencias, marca **He revisado las diferencias y confirmo que los datos del archivo son correctos** antes de importar. La API también exige esa confirmación antes de guardar el lote y registra la diferencia revisada en las notas. La confirmación se reinicia al cambiar de archivo, al cambiar la selección de posibles duplicados y después de importar; no sustituye la revisión de duplicados ni establece una tolerancia automática. El importe no se marca como estimado. La fecha de operación se usa para la compra, la liquidación se conserva en las notas y se usa 00:00 porque la exportación no incluye hora.

El archivo **no desglosa comisiones ni impuestos**. El importador no inventa ese desglose: conserva el neto y no registra cargos separados. Un cero en esos campos significa que no hay un cargo separado registrado, no que la operación estuviera libre de gastos.

La referencia de operación de Inversis identifica las reimportaciones en cada cartera, independientemente del nombre del archivo o del orden de las filas. Los identificadores que reaparecen con datos financieros distintos se bloquean, sin modificar lo ya guardado. También se detectan posibles coincidencias con otras compras de MyInvestor: mismo ISIN y divisa, fechas a un máximo de 14 días y mismas unidades o importe con diferencia máxima de un céntimo. Es una ayuda de revisión, no una identificación universal de duplicados.

Las posibles coincidencias se omiten por defecto. Solo marca **He comprobado que es una compra distinta** si realmente es otra compra. El importador no reemplaza ni concilia automáticamente las órdenes estimadas del CSV anterior. La confirmación vuelve a comprobar los datos y guarda el lote en una transacción. Los archivos personales `.xls` y `.xlsx`, como los CSV, están excluidos de Git.

Endpoints: `POST /api/imports/inversis/myinvestor/preview` y `POST /api/imports/inversis/myinvestor`, ambos con el archivo multipart `file`, sesión, CSRF y cartera activa. El segundo admite referencias `confirmedOperationIds` repetidas para las coincidencias revisadas como compras distintas y el parámetro `acceptAmountDifferences=true` para confirmar las diferencias del lote seleccionado.

### Entrada manual de operaciones

En **Añadir operación → Entrada manual** puedes seleccionar un activo existente o crear uno indicando su plataforma y divisa. Se admiten compras, ventas, dividendos y comisiones independientes.

1. Introduce fecha, hora y los datos del justificante. Las compras admiten unidades o dinero gastado, siempre junto al precio unitario de ejecución; las ventas requieren unidades y precio; los dividendos requieren el importe bruto; las comisiones independientes requieren su importe.
2. Pulsa **Revisar operación**. La API valida el historial y calcula el importe con `BigDecimal`, sin guardar la operación (`POST /api/transactions/preview`).
3. Comprueba el resumen y pulsa **Confirmar y guardar**. La API vuelve a validar los datos antes de crear la operación (`POST /api/transactions`). Puedes abrir el historial o registrar otra operación.

Se admiten coma o punto decimal, sin separadores de miles: hasta ocho decimales en cantidades y precios, y dos en importes, comisiones e impuestos. Los campos opcionales de comisiones e impuestos equivalen a cero. La hora predeterminada es 00:00; compruébala si hubo compras y ventas el mismo día.

Crear un activo lo guarda independientemente de la operación. Cada confirmación manual crea un registro nuevo; comprueba el historial si la operación pudiera estar ya importada. Cambiar entre los orígenes conserva el formulario durante la visita; recargar o abandonar la página descarta los datos sin guardar.

**Compras por importe:** selecciona **Dinero gastado** e introduce el total pagado, incluidos comisiones e impuestos. El backend resta esos gastos y divide por el precio ejecutado, con `BigDecimal` y redondeo `HALF_UP` a ocho decimales. La vista previa muestra las unidades calculadas; el importe original se conserva. Si la precisión de las unidades no permite reproducir el total al céntimo, se rechaza la operación y se deben introducir las unidades del justificante. La cotización actual no se utiliza como precio de ejecución.

**Buscador de símbolos:** al crear un activo o editar su referencia de mercado en Portfolio, escribe un nombre o símbolo y pulsa **Buscar**. Los resultados incluyen mercado, divisa y tipo. Al crear un activo, la selección propone nombre, ticker, tipo, divisa y referencia de mercado; comprueba esos datos e indica tu plataforma. En Portfolio solo propone la referencia, que se guarda con **Guardar referencia**. La selección no crea ni modifica activos automáticamente.

La búsqueda usa `GET /api/market-data/symbols?query=...` y el endpoint `symbol_search` de Twelve Data. Necesita `TWELVE_DATA_API_KEY` en el backend; no expone la clave al navegador. Devuelve hasta 20 resultados y mantiene una caché acotada de consultas durante 10 minutos. Si no hay resultados, falta la clave o se alcanza el límite del proveedor, se puede seguir introduciendo el símbolo manualmente. Encontrar un símbolo no garantiza que el plan contratado incluya sus cotizaciones.

Al seleccionar un resultado se consulta `GET /api/market-data/symbols/check?symbol=...&currency=...`: comprueba que existe histórico accesible con la clave configurada, conserva el mercado seleccionado y muestra la fecha de la última cotización. Reutiliza la caché de precios para evitar repetir la descarga al guardar o abrir el gráfico. El backend también valida las referencias nuevas o modificadas al crear o actualizar un activo, incluso si se escribieron manualmente; si falla, conserva la referencia anterior. Se puede retirar una referencia sin consultar al proveedor. Al crear un activo, **Usar datos del activo sin histórico** permite conservar nombre, tipo y divisa del resultado sin asignarle una cotización inaccesible. Algunos fondos aparecen en el catálogo, pero Twelve Data responde 404 porque requieren otro plan: ahora se comunica la restricción de acceso, sin confundirla con un ISIN o ticker incorrecto.

Los históricos muestran errores específicos cuando Twelve Data rechaza el símbolo, la clave o el acceso del plan, se alcanza el límite de consultas o falla la conexión. Un error de la clave del proveedor no cierra la sesión de Trackinv. Los mensajes no incluyen la clave ni la URL de la petición. Si ya hay cotizaciones guardadas, se conservan como respaldo cuando falla su actualización; comprueba siempre la fecha del último precio. Tras un intento sin histórico disponible, espera un minuto antes de consultar de nuevo el mismo símbolo.

Las respuestas de históricos pueden repetir fechas. Las filas con fecha y cierre numéricamente idénticos se consolidan antes de guardar. Si el proveedor comunica cierres distintos para una misma fecha, esa fecha se excluye de la actualización y se conserva la cotización anterior si ya existía; no se elige un precio arbitrariamente. El gráfico muestra el aviso de calidad y la caché lo conserva en sus metadatos. Las actualizaciones parciales mantienen ese aviso; una descarga completa sin conflictos lo retira. La caché actualiza las filas existentes y mantiene la restricción única de símbolo, fecha y divisa. Un conflicto de integridad se comunica como tal, sin atribuirlo a una caída de PostgreSQL.

La columna opcional del aviso está recogida en la migración aditiva `infrastructure/migrations/002_market_history_warning.sql`; en desarrollo `ddl-auto=update` la crea al arrancar. No se eliminan cotizaciones ni se modifican las operaciones de inversión.

Las pruebas de servicio y de los endpoints de operaciones se pueden ejecutar sin PostgreSQL desde `backend`:

```powershell
.\mvnw.cmd "-Dtest=InvestmentTransactionServiceTest,InvestmentTransactionControllerTest,MarketSymbolSearchServiceTest,MarketSymbolControllerTest" test
```

### Acceso privado y varias carteras

Cada usuario puede tener varias carteras privadas con un nombre y una descripción del objetivo, como «Largo plazo», «Corto plazo» o «Para mi hijo». El mismo instrumento y plataforma pueden existir como activos independientes en varias carteras. Después de configurar el primer propietario, el acceso ofrece **Crear cuenta** en `/register`.

En el selector del encabezado, abre **Editar cartera → Eliminar cartera** y revisa el nombre antes de confirmar. Se eliminan en una única transacción los activos, operaciones, objetivos, planes de aportación y seguimiento de esa cartera. Las demás carteras y la caché compartida de precios se conservan. Se selecciona la primera cartera disponible. Si era la última, puedes crear otra desde **Nueva cartera**. Las copias JSON descargadas pueden recuperarse de nuevo. La API usa `DELETE /api/portfolios/{id}` y exige sesión, propiedad de la cartera y CSRF.

Para configurar una instalación existente:

1. Guarda una clave aleatoria de al menos 24 caracteres en `TRACKINV_SETUP_TOKEN` dentro de `backend/.env`. No utilices el valor de ejemplo. Si ya hay una clave válida en ese archivo, consérvala.
2. Reinicia el backend desde la carpeta `backend` y abre el frontend.
3. En **Crea tu cuenta privada**, indica nombre, email, contraseña de al menos 12 caracteres y la clave de configuración.
4. Confirma expresamente que los datos existentes son tuyos. Se vincularán a **Mi cartera actual**, dentro de tu cuenta, en una sola transacción. No se modifican las operaciones históricas, los importes ni sus referencias de importación.
5. Usa **Nueva cartera** para crear las demás. El selector **Cartera activa** cambia el dashboard, activos, operaciones, importaciones y análisis. El botón de edición permite cambiar nombre y objetivo. Las carteras nuevas comienzan vacías; cambiar de cartera descarta los formularios sin guardar.

La clave de configuración solo sirve para el alta inicial y deja de permitir crear cuentas cuando ya existe un usuario. Puedes retirarla del entorno después de completar el alta. Las siguientes cuentas se registran con nombre, email y contraseña de al menos 12 caracteres (máximo 72 bytes UTF-8), con confirmación en el formulario. Cada alta crea una cartera vacía propia, sin reclamar inversiones existentes, y exige verificar el email antes de acceder. El enlace caduca en 24 horas, es de un solo uso y puede solicitarse de nuevo desde el acceso. No hay recuperación de contraseña por correo ni traslado de posiciones entre carteras. No borres usuarios, carteras o activos directamente en la base de datos para reorganizar inversiones.

El registro está habilitado por defecto después del alta inicial cuando hay un remitente y un proveedor de correo configurados. En producción, el backend envía las verificaciones mediante la API HTTPS de Brevo (`BREVO_API_KEY`); en desarrollo local conserva SMTP para el buzón de pruebas. Si falta el envío de correo, no se aceptan altas públicas. Para mantener la instalación cerrada, configura `TRACKINV_REGISTRATION_ENABLED=false` en el backend y reinícialo; esto bloquea tanto el formulario como la API, conservando el acceso de las cuentas existentes.

Desde **Perfil → Seguridad de la cuenta** se puede activar un segundo factor TOTP, confirmando la contraseña y un código de una aplicación autenticadora. La activación incluye diez códigos de recuperación de un solo uso, que solo se muestran al crearlos. Cambiar o desactivar el segundo factor exige contraseña y un código válido y revoca las otras sesiones. La contraseña sola no concede acceso a las inversiones cuando está activado: el segundo paso caduca en cinco minutos. La clave TOTP se almacena cifrada con AES-GCM; los enlaces y códigos de recuperación se almacenan como huellas SHA-256. Las cuentas anteriores a esta versión y el propietario inicial protegido con la clave de configuración conservan acceso como cuentas de confianza; no se les impone una confirmación retroactiva.

Consulta **[configuración y pruebas de correo y segundo factor](AUTH_SECURITY.md)** para configurar Brevo en producción, probar el correo con el buzón local, y generar la clave de cifrado. La clave de cifrado debe conservarse entre reinicios y respaldarse fuera de Git.

Las sesiones caducan tras **30 minutos sin actividad**, con un máximo de **8 horas desde el acceso**, aunque se siga utilizando la web. El login correcto reinicia ambos plazos. Son configurables con `TRACKINV_SESSION_IDLE_TIMEOUT=30m` y `TRACKINV_SESSION_ABSOLUTE_TIMEOUT=8h`; el plazo absoluto debe ser al menos igual al de inactividad. Al caducar se vuelve al formulario con un aviso. Las sesiones están en memoria: reiniciar el backend también obliga a volver a entrar.

El acceso permite cinco intentos por cuenta en una ventana de 15 minutos. Después aplica esperas progresivas de 30, 60, 120 segundos, hasta 15 minutos; un acceso correcto limpia el contador de esa cuenta. Hay además un límite independiente de 30 intentos por IP cada 15 minutos, cinco solicitudes de registro por IP cada hora y cinco de configuración inicial por IP cada 15 minutos. Las solicitudes bloqueadas responden `429` con `Retry-After`, que el formulario muestra como una cuenta atrás. Los contadores se guardan en PostgreSQL, usando claves SHA-256 sin almacenar el email ni la IP en texto, y resisten reinicios e intentos simultáneos. Los registros de más de un día se limpian periódicamente cuando llegan nuevos intentos. Las peticiones sin CSRF válido se rechazan antes de consumir la cuota. En producción, Tomcat obtiene la IP a través de los proxies internos de confianza; al cambiar de proveedor hay que revisar esa configuración.

La sesión utiliza una cookie `HttpOnly`; la contraseña se almacena como hash BCrypt. La API comprueba la propiedad de cada cartera y recurso y requiere el encabezado `X-Portfolio-Id` en las consultas de inversiones. La selección guardada en el navegador es solo una preferencia: no concede acceso a una cartera ajena. Las referencias nuevas de importación se separan por cartera, conservando la detección de duplicados de las referencias antiguas dentro de la cartera que las recibió.

Antes de desplegar sobre una base existente, realiza una copia de seguridad y revisa `infrastructure/migrations/001_accounts_and_portfolios.sql`. Es una migración aditiva para las tablas de usuarios y carteras y la relación de activos; no asigna propietarios ni elimina datos. El entorno de desarrollo mantiene `ddl-auto=update`; la asignación de datos antiguos se realiza únicamente al confirmar la configuración inicial. En un despliegue HTTPS configura `SESSION_COOKIE_SECURE=true`.

Para actualizar una instalación existente en producción, aplica también la migración aditiva `infrastructure/migrations/006_auth_security.sql` antes de desplegar esta versión. Crea únicamente la tabla de contadores de acceso. Una base nueva inicializada con `production-schema.sql` ya la incluye.

Para la verificación de correo y segundo factor aplica también `infrastructure/migrations/007_email_verification_mfa.sql`. Es aditiva y mantiene el acceso de las cuentas existentes. Las bases nuevas con el esquema actual ya incluyen ambas migraciones.

Las pruebas de integración de seguridad necesitan PostgreSQL local. Las cuentas e inversiones de prueba se revierten; las pruebas nuevas de límites limpian sus propios contadores persistentes:

```powershell
cd backend
.\mvnw.cmd test
```

## 9. Diseño y experiencia de usuario

La aplicación debe tener una interfaz moderna, limpia y profesional.

Se busca una experiencia similar a la de un gestor financiero o plataforma de seguimiento de inversiones.

Las secciones principales previstas son:

### Dashboard

Vista general de la cartera.

Debe mostrar información como:

- Patrimonio actual.
- Capital invertido.
- Beneficio o pérdida.
- Evolución temporal de la cartera.
- Distribución por tipo de activo.
- Distribución por plataforma.
- Últimas operaciones.

### Portfolio

Vista detallada de los activos.

Debe permitir consultar las posiciones, cantidades, capital invertido, valoración y rentabilidad.

### Transactions

Historial de operaciones.

Debe permitir registrar, consultar, modificar y eliminar operaciones, manteniendo la integridad de los datos históricos.

### Analysis

Sección de análisis de la cartera.

Permitirá estudiar la distribución, evolución, rentabilidad y otros indicadores financieros.

### Import

Sección para importar operaciones desde archivos externos, inicialmente Excel y CSV.

## 10. Criterios para los cálculos financieros

Es importante mantener una separación entre:

- Capital aportado.
- Valor actual de la cartera.
- Beneficio o pérdida.
- Rentabilidad porcentual.
- Dividendos recibidos.
- Comisiones pagadas.

No se deben confundir las aportaciones realizadas con el valor actual de una inversión.

Las valoraciones de mercado dependerán de disponer de precios actuales o históricos fiables.

Si todavía no existe una fuente de precios conectada, la aplicación deberá distinguir claramente entre los datos calculados a partir de operaciones y las valoraciones de mercado pendientes de actualizar.

No se deben inventar precios ni presentar datos ficticios como si fueran datos reales.

Para los cálculos monetarios se debe utilizar `BigDecimal` en Java, evitando los errores de precisión de los tipos `float` y `double`.

## 11. Importación de operaciones

Una de las funcionalidades importantes será poder importar operaciones desde archivos Excel o CSV.

La idea es facilitar la incorporación de movimientos históricos procedentes de diferentes plataformas.

En particular, se quiere estudiar la posibilidad de adaptar posteriormente las exportaciones de MyInvestor.

La importación deberá:

- Permitir seleccionar un archivo.
- Reconocer o configurar las columnas.
- Validar los datos.
- Detectar posibles operaciones duplicadas.
- Mostrar una vista previa antes de confirmar.
- Informar de los errores encontrados.
- Guardar las operaciones válidas.

La importación no debe introducir operaciones incorrectas o duplicadas silenciosamente.

## 12. Roadmap orientativo

El desarrollo se organizará progresivamente:

**Fase 1 – MVP funcional**

- Gestión de activos.
- Gestión de operaciones.
- Persistencia en PostgreSQL.
- Conexión frontend-backend.
- Dashboard con datos reales.

**Fase 2 – Cálculos financieros**

- Cálculo de posiciones.
- Capital invertido.
- Coste medio.
- Beneficio y pérdida.
- Rentabilidad.
- Dividendos y comisiones.

**Fase 3 – Valoración de mercado**

- Integración de fuentes de precios.
- Actualización de cotizaciones.
- Histórico de valoraciones.
- Evolución temporal de la cartera.

**Fase 4 – Importación**

- Importación Excel.
- Importación CSV.
- Adaptación a exportaciones de MyInvestor.
- Detección de duplicados y validaciones.

**Fase 5 – Análisis avanzado**

- Distribución por plataformas.
- Distribución por categorías.
- Evolución histórica.
- Comparativas.
- Métricas adicionales de rendimiento.

Este roadmap es orientativo y podrá modificarse según las necesidades que aparezcan durante el desarrollo.

## 13. Instrucciones para asistentes de IA (Codex, ChatGPT, etc.)

Este apartado es especialmente importante.

Cuando un asistente de IA trabaje en este proyecto, deberá tener en cuenta las siguientes instrucciones:

1. Leer este README antes de proponer o realizar cambios importantes.
2. Respetar la arquitectura y las tecnologías existentes.
3. No sustituir tecnologías ni introducir dependencias innecesarias sin justificarlo.
4. Mantener separadas las responsabilidades del frontend, backend y base de datos.
5. Seguir buenas prácticas de Java, Spring Boot, React y TypeScript.
6. Evitar duplicar lógica de negocio en el frontend y backend.
7. Utilizar DTOs para las comunicaciones de la API.
8. Validar los datos recibidos por el backend.
9. Mantener la precisión de los cálculos financieros utilizando BigDecimal.
10. No inventar datos financieros, cotizaciones ni resultados.
11. Evitar modificaciones destructivas en la base de datos.
12. No eliminar funcionalidades existentes al implementar nuevas.
13. Mantener el código organizado, reutilizable y fácil de mantener.
14. Explicar los cambios realizados y los archivos afectados.
15. Proporcionar los comandos necesarios para ejecutar y probar cada funcionalidad.
16. Priorizar implementaciones pequeñas y verificables frente a grandes cambios difíciles de depurar.

### Forma de trabajar

El desarrollo debe ser incremental.

Antes de implementar una funcionalidad compleja, el asistente deberá explicar brevemente el enfoque propuesto y las modificaciones necesarias.

Después deberá implementar la solución, indicar cómo probarla y comprobar que no rompe las funcionalidades existentes.

Si una decisión de arquitectura puede afectar a futuras funcionalidades, deberá explicarse antes de aplicarla.

No se debe asumir que una funcionalidad está implementada simplemente porque aparece descrita en este documento. El apartado de estado actual es la referencia para distinguir lo que existe de lo que está pendiente.

## 14. Visión a largo plazo

La visión de Trackinv es convertirse en un gestor personal de inversiones que permita controlar todo el patrimonio financiero desde una única aplicación.

No se busca únicamente registrar compras y ventas, sino disponer de una herramienta que ayude a entender:

- Cuánto dinero se ha invertido.
- Dónde está invertido.
- Cómo está distribuida la cartera.
- Cuánto vale actualmente.
- Cómo evoluciona con el tiempo.
- Qué rentabilidad se está obteniendo.
- Cómo afectan las aportaciones, ventas, dividendos y comisiones.

La prioridad inicial es construir una base sólida, fiable y funcional. Las funcionalidades avanzadas se incorporarán progresivamente.
