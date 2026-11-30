# Trackinv – Personal Investment Tracker

## 1. Descripción del proyecto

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

- [x] Creación del proyecto frontend con React y TypeScript.
- [x] Configuración de Vite.
- [x] Instalación de Tailwind CSS.
- [x] Configuración de React Router.
- [x] Instalación de Axios, Recharts y Lucide React.
- [x] Creación de la estructura básica de navegación.
- [x] Creación de las páginas iniciales.
- [x] Dashboard visual con datos ficticios.
- [x] Configuración del proyecto Spring Boot.
- [x] Configuración de Java 21.
- [x] Configuración de PostgreSQL mediante Docker.
- [x] Creación de las entidades Asset e InvestmentTransaction.
- [x] Creación de los enums AssetType y TransactionType.
- [x] Creación de los repositorios JPA.
- [x] Creación automática de las tablas assets e investment_transactions.

### Pendiente

- [ ] Crear los DTOs y servicios de activos.
- [ ] Crear los endpoints REST para gestionar activos.
- [ ] Crear los DTOs y servicios de operaciones.
- [ ] Crear los endpoints REST para gestionar operaciones.
- [ ] Validar y probar la API.
- [ ] Conectar React con Spring Boot mediante Axios.
- [ ] Sustituir los datos ficticios del dashboard por datos reales.
- [ ] Implementar la gestión de activos desde la interfaz.
- [ ] Implementar la gestión de operaciones desde la interfaz.
- [ ] Calcular las posiciones actuales.
- [ ] Implementar estadísticas y rentabilidad.
- [ ] Implementar importación de Excel y CSV.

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
