# AGENTS.md – Development Instructions for Trackinv

## 1. Project context

Trackinv is a personal investment portfolio management application.

Before making changes, read `README.md` to understand the project's objectives, architecture, current implementation status and roadmap.

The goal is to build a reliable application to manage financial assets, investment transactions, portfolio positions, performance and historical evolution.

The application must prioritize financial accuracy, maintainability, clean architecture and a good user experience.

Do not assume that planned features are already implemented. Always inspect the existing code before making changes.

## 2. Technology stack

### Frontend

- React
- TypeScript
- Vite
- Tailwind CSS
- React Router
- Axios
- Recharts
- Lucide React

### Backend

- Java 21
- Spring Boot
- Spring Data JPA
- Hibernate
- Maven

### Database

- PostgreSQL 17
- Docker Compose

Do not replace or introduce alternative technologies without explaining the reason and obtaining approval.

## 3. Project architecture

The project follows a frontend-backend architecture.

### Frontend responsibilities

The frontend is responsible for:

- User interface and navigation.
- Forms and user interactions.
- Data visualization.
- API communication.
- Client-side validation where appropriate.

The frontend must not contain critical financial business logic.

### Backend responsibilities

The backend is responsible for:

- Business logic.
- Data validation.
- Financial calculations.
- Asset and transaction management.
- Database persistence.
- REST API endpoints.

Financial calculations and data integrity rules must be implemented in the backend.

### Database responsibilities

PostgreSQL stores the application's persistent data.

Use JPA entities and repositories to access the database.

Avoid unnecessary duplication of data.

## 4. Code organization

### Backend

Base package:

`com.trackinv`

Existing packages:

- `config`: application configuration.
- `controller`: REST controllers.
- `dto`: request and response objects.
- `exception`: exception handling.
- `model`: JPA entities and enums.
- `repository`: database repositories.
- `service`: business logic.

Keep controllers lightweight.

Controllers should delegate business operations to services.

Repositories should focus on database access.

Services should contain business rules and validations.

Use DTOs for API communication instead of exposing JPA entities directly.

### Frontend

Existing folders:

- `components`: reusable UI components.
- `components/dashboard`: dashboard-specific components.
- `components/layout`: navigation and layout components.
- `layouts`: application layouts.
- `pages`: application pages.
- `services`: API communication.
- `types`: TypeScript types and interfaces.
- `utils`: reusable utility functions.

Keep components focused and reusable.

Avoid putting all application logic into a single component.

Use the existing structure unless there is a clear reason to improve it.

## 5. Financial data and calculations

Financial accuracy is a critical requirement.

Follow these rules:

- Use Java `BigDecimal` for monetary amounts, quantities and financial calculations where appropriate.
- Never use Java `float` or `double` for financial calculations.
- Define explicit rounding rules when calculating monetary values.
- Preserve the original transaction history.
- Calculate current positions from recorded transactions.
- Handle partial sales correctly.
- Account for commissions and dividends separately.
- Keep transaction dates and currency information.
- Never invent market prices or financial data.

Distinguish clearly between:

- Invested capital.
- Current market value.
- Realized profit or loss.
- Unrealized profit or loss.
- Dividends received.
- Fees paid.
- Portfolio return.

Do not calculate market performance unless the required market valuation data is available.

If information is missing, make that limitation explicit.

## 6. Asset management

An asset represents a financial instrument held on a specific platform.

The same financial instrument can exist as multiple independent asset records when held on different platforms.

For example:

- MSCI World – MyInvestor.
- MSCI World – Another broker.

Do not automatically merge these records.

Initial asset types:

- FUND
- ETF
- STOCK
- CRYPTO
- OTHER

New asset types should be added in a way that remains compatible with the existing architecture.

## 7. Transaction management

Initial transaction types:

- BUY
- SELL
- DIVIDEND
- FEE

Transactions are the source of truth for portfolio positions.

Never overwrite historical transactions to update current positions.

When modifying transaction logic, consider:

- Quantity changes.
- Purchase and sale prices.
- Fees.
- Transaction dates.
- Partial sales.
- Dividends.
- Currency differences.

Validate transactions before persisting them.

Prevent invalid operations, such as selling more units than the available position, unless a specific supported use case requires otherwise.

## 8. API development

Follow REST conventions.

Use appropriate HTTP methods:

- GET: retrieve information.
- POST: create resources.
- PUT/PATCH: update resources.
- DELETE: delete resources.

Use meaningful endpoint names.

Return appropriate HTTP status codes.

Validate incoming requests in the backend.

Use request and response DTOs.

Do not expose internal database entities directly.

Keep API responses consistent across the application.

## 9. Frontend development

Follow React and TypeScript best practices.

- Use functional components and hooks.
- Define explicit TypeScript types.
- Avoid unnecessary use of `any`.
- Reuse components when appropriate.
- Keep API calls in the `services` folder.
- Handle loading, empty and error states.
- Avoid duplicating business logic.
- Keep the interface responsive.
- Use Tailwind CSS consistently.
- Maintain the existing visual style unless a redesign is requested.

Do not use hardcoded mock data in production functionality.

Mock data can be used during development, but it must be clearly identified and eventually replaced by real API responses.

## 10. Database and migrations

Be careful when changing database entities or schemas.

- Avoid destructive schema changes.
- Never delete existing data without explicit authorization.
- Consider the impact of entity changes on existing records.
- Use database migrations when the project adopts a migration tool.
- Do not assume that changing a JPA entity is sufficient for a safe production migration.

The current development environment uses PostgreSQL through Docker Compose.

## 11. Security and configuration

- Never commit passwords, API keys, tokens or secrets.
- Use environment variables for sensitive configuration.
- Do not expose database credentials in frontend code.
- Validate and sanitize user input.
- Do not introduce unnecessary external services.
- Keep development and production configuration separate.

## 12. Development workflow

Work incrementally.

For each task:

1. Inspect the existing implementation.
2. Identify the files that need to change.
3. Explain the proposed approach briefly.
4. Implement the smallest complete solution.
5. Run the relevant tests or build commands.
6. Fix any errors introduced by the changes.
7. Explain what was modified.
8. Explain how to test the functionality manually.

Do not modify unrelated files.

Do not rewrite existing working functionality without a clear reason.

Do not mark a feature as complete unless it has actually been implemented and tested.

If a command cannot be executed, explain that it has not been verified.

## 13. Development commands

### Backend

Run from the `backend` directory:

```powershell
.\mvnw.cmd spring-boot:run
```

Run tests:

```powershell
.\mvnw.cmd test
```

Build:

```powershell
.\mvnw.cmd clean package
```

The project uses Java 21.

### Frontend

Run from the `frontend` directory:

```powershell
npm install
npm run dev
```

Build:

```powershell
npm run build
```

### Database

Run from the project root:

```powershell
docker compose -f infrastructure/docker-compose.yml up -d
```

Check running containers:

```powershell
docker ps
```

Stop the database container:

```powershell
docker compose -f infrastructure/docker-compose.yml down
```

Do not use `docker compose down -v` unless explicitly authorized, because it deletes the database volume and its stored data.

## 14. Testing requirements

Whenever possible, include tests for:

- Service business logic.
- Transaction validation.
- Financial calculations.
- REST endpoints.
- API error responses.
- Frontend components and interactions.

At a minimum, verify that the application builds successfully after significant changes.

Pay particular attention to financial calculation tests.

## 15. Decision-making rules

When several implementation approaches are possible:

1. Prefer the simplest maintainable solution.
2. Prefer established patterns already used in the project.
3. Avoid unnecessary abstractions.
4. Avoid adding dependencies without a clear benefit.
5. Consider future functionality without overengineering the MVP.

If a decision could significantly affect the data model, financial calculations or architecture, explain the alternatives before implementing it.

Do not silently make major architectural decisions.

## 16. Communication

When working with the project, communicate clearly and concisely.

For each implementation task, report:

- What has been implemented.
- Which files have been created or modified.
- Which commands or tests have been executed.
- Whether the tests passed.
- Any remaining limitations or TODOs.

Provide complete code when creating new files or when a full replacement is safer than partial edits.

Do not assume the user wants a large batch of changes. Prefer small, understandable development steps.

## 17. Main development priority

The immediate priority is to complete the MVP.

Recommended implementation order:

1. Asset CRUD operations.
2. Transaction CRUD operations.
3. Frontend-backend integration.
4. Portfolio position calculations.
5. Dashboard with real data.
6. Financial performance calculations.
7. Excel and CSV imports.
8. Market price integration.
9. Advanced portfolio analysis.

Always prioritize a reliable and functional foundation over adding advanced features prematurely.
