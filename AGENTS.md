# SmartFinAgent — Agent Instructions

> **Purpose:** This file defines the mandatory working rules for AI coding assistants and contributors working on SmartFinAgent. Read it before making changes. Detailed system design belongs in `ARCHITECTURE.md`; verified implementation progress belongs in `DEVELOPMENT_STATUS.md`.

## 1. Project identity and objective

**SmartFinAgent** is an AI-powered personal finance management application. Users manage expenses, budgets, and spending insights through natural-language conversations and conventional dashboard screens.

The core execution principle is:

> **Gemini interprets the request. Java validates and executes the business operation. The database persists the result. React presents the result.**

The LLM is not the source of truth. The backend is the authority for financial data, calculations, authorization, and operation outcomes.

## 2. Mandatory technology stack

### Backend
- Java 21
- Spring Boot 3.x
- Spring AI for LLM integration and tool/function calling
- Google Gemini as the reasoning model
- Spring MVC for REST APIs
- Spring Security for authentication and authorization
- Spring Data JPA and Hibernate
- H2 for local development
- PostgreSQL for production
- Maven
- JUnit 5, Mockito, and Spring Boot Test
- Springdoc OpenAPI
- Flyway for database migrations

### Frontend
- React with TypeScript (strict mode)
- Vite
- Tailwind CSS
- shadcn/ui
- React Router
- Axios
- Recharts
- Lucide React

Keep backend and frontend as separate applications. The backend is a modular monolith. Do not introduce microservices or unrelated AI/orchestration frameworks unless the user explicitly approves the change.

Verify compatibility among Java, Spring Boot, Spring AI, and the selected Gemini integration before adding or changing dependencies. Do not invent dependency versions, annotations, methods, or APIs. Prefer official documentation and Maven Central for verification.

## 3. Non-negotiable architecture and security rules

1. Gemini must never connect directly to the database, execute SQL, receive database credentials, or access repositories.
2. Gemini may invoke only explicitly registered Java tools.
3. Java services own validation, financial calculations, business rules, authorization, transaction boundaries, persistence, budget alerts, and destructive-operation confirmation.
4. Tools are thin adapters. They validate tool inputs and delegate to services; they do not contain repository or business logic.
5. The authenticated user identity must come from the server-side security context, never from model-generated arguments or an untrusted client-supplied user ID.
6. Every financial read and write must be scoped to the authenticated user. Verify ownership before returning, changing, or deleting a record.
7. Treat all LLM-generated arguments and user-provided natural language as untrusted input.
8. Destructive operations require explicit, server-validated confirmation. Never rely solely on the model's interpretation of a conversational “yes”.
9. Prevent confirmation replay and ensure confirmation consumption and the destructive operation are transactionally safe.
10. Never expose Gemini credentials, database credentials, passwords, access tokens, or other secrets to the frontend, logs, prompts, or tool responses.
11. React must communicate with Spring Boot APIs; it must not call Gemini directly or access the database.
12. The backend is the single source of truth for financial data and calculations.
13. Use `BigDecimal` for money; never use `double` or `float` for authoritative financial calculations.
14. Do not claim an operation, build, test, or deployment succeeded unless it was actually verified.

## 4. Product scope

Implement functionality incrementally in the following domains:

- **Expenses:** create, retrieve, list, filter, update, and safely delete transactions.
- **Analytics:** daily, weekly, monthly, and yearly summaries; category totals; top categories; largest expenses; date-range filtering; month-over-month comparisons.
- **Budgets:** create, retrieve, update, and delete budgets; calculate utilization; detect threshold crossings and overruns.
- **AI assistant:** understand intent, extract arguments, choose registered tools, ask clarifying questions, explain backend results, and communicate failures without fabricating data.
- **Dashboard and chat UI:** display backend-provided summaries, transactions, budgets, alerts, and conversational interactions.

Initial currency is INR. Initial application timezone is `Asia/Kolkata`, but do not assume the server timezone is the user's timezone. See `ARCHITECTURE.md` for detailed requirements.

## 5. Financial and date/time correctness

- Use `BigDecimal` for amounts and define a consistent currency/scale policy.
- Use `LocalDate` for expense dates.
- Use `Instant` or `LocalDateTime` for timestamps, with a documented timezone policy.
- Resolve natural-language dates into validated Java date ranges.
- Handle month boundaries, leap years, and inclusive/exclusive range semantics consistently.
- Java, not Gemini or React, performs authoritative totals, comparisons, and budget-utilization calculations.
- Consider database constraints and indexes for user-scoped queries and uniqueness rules.

## 6. Coding standards

### Backend
- Use constructor injection.
- Keep controllers thin and business logic in services.
- Use DTOs; do not expose JPA entities directly through APIs or to Gemini.
- Keep AI tools thin and delegate to services.
- Use meaningful names, SOLID principles, and appropriate `@Transactional` boundaries.
- Validate request and tool inputs.
- Use centralized, safe exception handling.
- Avoid duplicated logic, unnecessary abstractions, and unnecessary dependencies.
- Use Lombok only when it improves readability.

### Frontend
- Use functional components and hooks.
- Keep TypeScript strict mode enabled.
- Separate API calls into service modules.
- Define types for request and response contracts.
- Handle loading, empty, success, and error states.
- Keep secrets out of frontend environment variables and bundles.
- Follow responsive design and accessibility practices.
- Do not duplicate authoritative financial rules in the UI.

## 7. Required development workflow

For every implementation or debugging task:

1. Read this file and the relevant sections of `ARCHITECTURE.md`.
2. Read `DEVELOPMENT_STATUS.md` to understand the last recorded state.
3. Inspect the actual repository, existing source files, dependency versions, and Git changes before editing.
4. Identify the affected layers and existing API/data contracts.
5. Explain the proposed approach briefly when it affects architecture or multiple files.
6. Make the smallest coherent change; preserve existing working behavior and avoid unrelated rewrites.
7. Provide complete, compilable code with exact paths and required imports when generating code.
8. Add or update relevant tests.
9. Run the appropriate verification commands where the environment permits.
10. Report exactly what was changed, what was tested, the actual results, and anything not verified.
11. Update `DEVELOPMENT_STATUS.md` with verified progress, known issues, and actual build/test outcomes.

Do not assume something is implemented because it was discussed. Treat the checked-out source code and executed test results as the implementation truth. Do not regenerate completed modules unnecessarily.

### Debugging
- Find the root cause before changing code.
- Do not randomly upgrade dependencies or change unrelated architecture.
- Explain the fix and how to verify it.
- If a dependency/API is uncertain, verify it against documentation for the project's actual version.

### Conflicting requirements
If a request conflicts with the mandatory stack, security rules, or architecture, explain the conflict and ask for approval before making the conflicting change. Do not silently substitute technologies or frameworks.

## 8. Project documentation

Maintain these three documents:

- `AGENTS.md`: concise, mandatory contributor/AI instructions.
- `ARCHITECTURE.md`: detailed requirements, architecture, data model, APIs, security design, and implementation roadmap.
- `DEVELOPMENT_STATUS.md`: current implementation state, completed/pending work, issues, versions, and verified test/build results.

Keep the architecture document stable unless an approved design change is made. Keep the status document factual and current.

## 9. Initial implementation sequence

Start with **Phase 1: backend foundation**. Do not jump directly to advanced AI features or frontend work.

Phase 1 should establish a working Java 21 / Spring Boot 3.x Maven application with H2, JPA, the initial Expense model, repository, service, validation, and tests. Verify dependency resolution, compilation, application startup, H2 connectivity, and expense persistence/retrieval.

Keep Gemini integration for Phase 2, after the core backend foundation is working. Do not begin frontend implementation until requested or until the agreed backend contracts are ready.

See `ARCHITECTURE.md` for the full phased roadmap and Phase 1 definition of done.
