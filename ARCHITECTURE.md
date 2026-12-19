# SmartFinAgent — Architecture and Functional Specification

## 1. Document purpose

This document contains the detailed product scope, architecture, technical design, data model, API direction, security requirements, and implementation roadmap for SmartFinAgent.

Read `AGENTS.md` for mandatory working rules. Record actual implementation progress only in `DEVELOPMENT_STATUS.md`.

## 2. Product overview

**Project name:** SmartFinAgent  
**Product type:** AI-powered personal finance management system.

### Objective

Allow users to manage personal expenses and budgets through natural-language conversations, while also providing conventional dashboard and management screens.

Example requests:
- “I spent ₹500 on Swiggy yesterday.”
- “I paid ₹2,000 for electricity.”
- “How much did I spend this month?”
- “Show my top three spending categories.”
- “How much did I spend on food last month?”
- “Create a monthly food budget of ₹8,000.”
- “Am I exceeding my monthly budget?”
- “Delete my Swiggy transaction of ₹500.”

The assistant interprets intent and extracts candidate arguments. Registered Java tools invoke Java services. Java validates authorization and business rules, performs calculations, and persists changes. The assistant communicates only confirmed outcomes.

### Fundamental execution principle

**Gemini understands the request. Java executes the business operation. The database stores the result. React presents the information.**

Gemini is not a database client and is not authoritative for financial facts.

## 3. Technology stack

### 3.1 Backend

| Technology | Purpose |
|---|---|
| Java 21 | Programming language |
| Spring Boot 3.x | Backend framework |
| Spring AI | AI integration and tool calling |
| Google Gemini | LLM/reasoning engine |
| Spring MVC | REST API |
| Spring Security | Authentication and authorization |
| Spring Data JPA | Persistence abstraction |
| Hibernate | ORM |
| H2 | Development database |
| PostgreSQL | Production database |
| Maven | Build management |
| JUnit 5 | Unit testing |
| Mockito | Mocking |
| Spring Boot Test | Integration testing |
| Springdoc OpenAPI | API documentation |
| Flyway | Database migrations |

### 3.2 Frontend

| Technology | Purpose |
|---|---|
| React | UI framework |
| TypeScript | Typed application code |
| Vite | Build tool and development server |
| Tailwind CSS | Styling |
| shadcn/ui | Reusable UI components |
| React Router | Client-side routing |
| Axios | REST communication |
| Recharts | Financial charts |
| Lucide React | Icons |

### 3.3 Technology constraints

- Use Java 21 and Spring Boot 3.x.
- Use Spring AI for Gemini integration and function/tool calling.
- Use H2 initially and design for PostgreSQL in production.
- Use Maven for backend dependency management.
- Use React + TypeScript + Vite for the frontend.
- Keep backend and frontend as separate projects.
- Keep the backend a modular monolith.
- Do not introduce microservices, LangChain, LangGraph, or unrelated orchestration frameworks unless explicitly approved.
- Verify compatible versions before selecting or changing dependencies. The exact compatible versions must be recorded in `DEVELOPMENT_STATUS.md` after verification; do not guess them.

## 4. System architecture

### 4.1 High-level request flow

```text
User
  |
  v
React + TypeScript frontend
  |
  | HTTPS / REST
  v
Spring Boot API
  |
  +--> Authentication / Authorization
  |
  +--> Controller layer
         |
         +--> Conventional application services
         |
         +--> AI orchestration layer
                |
                v
             Spring AI ChatClient
                |
                v
             Google Gemini
                |
                | Selects only registered tools
                v
             Java tool adapters
                |
                v
             Business services
                |
                v
             Spring Data JPA repositories
                |
                v
             H2 (development) / PostgreSQL (production)
```

### 4.2 Backend responsibility boundaries

**Controller layer**
- Accept and validate HTTP request DTOs.
- Obtain authenticated principal from the security context.
- Delegate to application services.
- Return consistent response DTOs and appropriate HTTP status codes.
- Must not contain financial business logic.

**AI orchestration layer**
- Build model requests and system instructions.
- Register only the tools needed for the current operation.
- Manage conversation context and model errors.
- Must not access repositories or perform authoritative financial calculations.

**Java tool adapters**
- Expose explicitly registered operations using Spring AI's supported tool mechanism (for example, `@Tool`, if supported by the selected version).
- Validate tool arguments.
- Derive user identity from trusted server-side security context.
- Delegate to business services.
- Return minimal, structured results.
- Must not contain repository logic or independently authorize based on model claims.

**Business services**
- Own business rules, financial calculations, validation, authorization checks, transaction boundaries, confirmation workflows, and persistence orchestration.

**Repositories**
- Perform persistence operations.
- All financial data access must be constrained to the authenticated user's scope, either through explicit user-scoped query methods or an equivalent enforceable service/repository pattern.

**Frontend**
- Calls Spring Boot APIs only.
- Displays backend-provided financial facts.
- Does not hold Gemini credentials or connect to the database.
- Does not calculate authoritative spending totals or budget utilization.

### 4.3 Model restrictions

Gemini must never:
- Access the database directly.
- Execute SQL.
- Receive database credentials.
- Access JPA repositories directly.
- Perform authoritative financial calculations.
- Fabricate transaction or budget information.
- Determine authenticated user identity.
- Bypass Java business services or authorization.
- Execute unregistered Java operations.
- Decide on its own that a destructive action is authorized.

Java must own:
- Input validation.
- Financial calculations and rounding policy.
- Business rules.
- Authorization and ownership checks.
- Transaction management.
- Persistence.
- Destructive-operation confirmation.
- Budget calculations and alert threshold evaluation.

## 5. Functional requirements

Implement the following modules incrementally.

### 5.1 Expense management

Users must be able to:
- Add expenses through natural language and REST APIs.
- Retrieve an expense by ID.
- View expense history.
- Filter by date range, category, and merchant.
- Update existing expenses.
- Delete a transaction only after explicit confirmation.

Example workflow:

1. User: “I spent ₹500 on Swiggy yesterday.”
2. Gemini identifies the intended add-expense operation and extracts candidate amount, merchant, category, and date.
3. Gemini selects the registered Java tool.
4. Java validates all arguments and obtains the authenticated user from the security context.
5. `ExpenseService` applies business rules.
6. `ExpenseRepository` persists the expense.
7. Java returns a structured result.
8. The assistant confirms only the result returned by Java.

Missing or ambiguous required values must trigger a clarification rather than guessed financial data.

### 5.2 Expense analytics

Users must be able to request:
- Daily, weekly, monthly, and yearly spending summaries.
- Top spending categories.
- Highest individual expenses.
- Category-wise totals.
- Date-range reports.
- Current versus previous month comparisons.

All calculations happen in Java. Gemini may explain and summarize the results returned by Java but must not invent or independently calculate authoritative totals.

### 5.3 Budget management

Users must be able to:
- Create monthly budgets.
- Create category-specific budgets.
- View, update, and delete budgets.
- Track budget utilization.
- Receive alerts when configured thresholds are reached.
- Identify budget overruns.

Example: “Set my food budget to ₹8,000 per month.”

Java validates the category, amount, currency, and budget period before persistence.

### 5.4 AI financial assistant

The assistant must:
- Understand natural-language financial requests.
- Identify intent and extract candidate arguments.
- Select only appropriate registered Java tools.
- Ask clarifying questions when required information is missing or ambiguous.
- Explain backend-provided financial summaries.
- Handle unsupported requests and tool failures clearly.
- Never fabricate transaction data.
- Never claim success unless Java confirms success.
- Respect user authorization and destructive-operation confirmation.

### 5.5 Transaction deletion confirmation

A destructive operation must use a server-controlled confirmation workflow.

Example:
- User: “Delete my Swiggy expense.”
- Assistant/backend identifies the matching transaction and asks the user to confirm the exact transaction.
- User confirms.
- Backend validates the confirmation and ownership before deletion.

Implementation requirements:
- Generate an unpredictable unique confirmation identifier.
- Bind it to the authenticated user, exact transaction, and operation type.
- Store status and expiration.
- Require an explicit confirmation action tied to that identifier.
- Verify transaction ownership again at execution time.
- Prevent replay of already consumed confirmations.
- Ensure confirmation consumption and deletion are transactionally safe.
- Reject expired, mismatched, unauthorized, or already consumed confirmations.

Do not rely solely on Gemini interpreting a conversational “yes” as proof of authorization. The application must bind confirmation to a specific pending operation.

### 5.6 Budget alerts

Java evaluates configured thresholds. Initial suggested thresholds:
- 50% utilization
- 75% utilization
- 90% utilization
- 100% utilization

Define how repeated notifications are prevented (for example, record a threshold-crossing event per budget period and threshold). Gemini may communicate an alert but must not calculate or invent it.

### 5.7 Frontend dashboard

Display:
- Monthly spending.
- Total monthly budget.
- Remaining budget.
- Recent transactions.
- Spending category breakdown.
- Budget utilization.
- Budget alerts.

All financial values come from backend APIs.

### 5.8 Conversational interface

Provide a chat interface supporting:
- Expense creation and retrieval.
- Financial questions and analytics.
- Budget creation and retrieval.
- Budget alerts.
- Clarification prompts.
- Confirmation UI for destructive operations.
- Loading, success, and failure states.

The initial chat endpoint is `POST /api/chat`.

## 6. Backend project structure

Recommended starting structure:

```text
smartfinagent-backend/
└── src/
    ├── main/
    │   ├── java/com/smartfinagent/
    │   │   ├── SmartFinAgentApplication.java
    │   │   ├── config/
    │   │   ├── controller/
    │   │   ├── ai/
    │   │   │   ├── FinanceAssistant.java
    │   │   │   ├── FinanceSystemPrompt.java
    │   │   │   ├── ChatMemoryConfig.java
    │   │   │   └── tools/
    │   │   ├── service/
    │   │   ├── repository/
    │   │   ├── entity/
    │   │   ├── dto/
    │   │   ├── exception/
    │   │   └── util/
    │   └── resources/
    │       ├── application.yml
    │       ├── application-dev.yml
    │       └── application-prod.yml
    └── test/
```

Extend this structure when justified. Do not reorganize packages unnecessarily. Add security, audit, and domain packages as the implementation warrants.

## 7. Frontend project structure

Recommended starting structure:

```text
smartfinagent-ui/
├── public/
├── src/
│   ├── components/
│   │   ├── layout/
│   │   ├── dashboard/
│   │   ├── chat/
│   │   ├── expenses/
│   │   └── budgets/
│   ├── pages/
│   │   ├── Dashboard.tsx
│   │   ├── Chat.tsx
│   │   ├── Expenses.tsx
│   │   ├── Analytics.tsx
│   │   └── Budgets.tsx
│   ├── services/
│   │   ├── api.ts
│   │   ├── chatService.ts
│   │   ├── expenseService.ts
│   │   └── budgetService.ts
│   ├── hooks/
│   ├── types/
│   ├── utils/
│   ├── App.tsx
│   ├── main.tsx
│   └── index.css
├── .env.example
├── package.json
├── tsconfig.json
└── vite.config.ts
```

The structure may be extended as features are added.

## 8. Initial data model

The following is a starting model, not a prohibition on adding fields or entities when justified.

### 8.1 Expense

Suggested fields:
- `id`
- `userId`
- `amount`
- `currency`
- `merchant`
- `description`
- `category`
- `expenseDate`
- `createdAt`
- `updatedAt`

### 8.2 Budget

Suggested fields:
- `id`
- `userId`
- `category`
- `monthlyLimit`
- `currency`
- `budgetMonth`
- `createdAt`
- `updatedAt`

Consider whether a category-less budget represents an overall budget and define that consistently.

### 8.3 Confirmation

Suggested fields:
- `id`
- `userId`
- `transactionId`
- `operationType`
- `status`
- `expiresAt`
- `createdAt`
- `confirmedAt`
- Consider `consumedAt` and an audit/reference field if needed.

### 8.4 Data types and constraints

- Use `BigDecimal` for financial amounts.
- Use `LocalDate` for expense dates.
- Use `Instant` or `LocalDateTime` for timestamps, with a documented timezone policy.
- Use enums for controlled expense categories and confirmation states.
- Use appropriate JPA relationships only where they clarify ownership and lifecycle.
- Add database constraints and indexes where appropriate.
- Use INR as the initial default currency.
- Never use `double` or `float` for financial calculations.
- Maintain H2/PostgreSQL compatibility.
- Consider uniqueness for user + category + budget month, with explicit handling for an overall budget.
- Define monetary precision, scale, rounding mode, and validation limits centrally.

### 8.5 Additional entities to evaluate

Before production readiness, evaluate:
- `User` / account identity.
- `Conversation` and `ChatMessage` for persistent, user-isolated conversation history.
- `AuditLog` for sensitive financial operations.
- `BudgetAlertEvent` or equivalent to avoid duplicate threshold alerts.
- Refresh-token/session persistence if required by the chosen authentication design.

Do not add entities without a clear use case and migration plan.

## 9. Spring AI tool-calling design

This is a central technical feature.

Use Spring AI's supported tool-calling mechanism. Expose Java methods with supported annotations such as `@Tool` when available in the selected Spring AI version. Register tools with `ChatClient` using APIs compatible with that exact version.

### 9.1 Initial expense tools
- `addExpense`
- `getExpenses`
- `getExpenseById`
- `updateExpense`
- `requestExpenseDeletion`
- `confirmExpenseDeletion`

### 9.2 Initial analytics tools
- `getMonthlySummary`
- `getWeeklySummary`
- `getDailySummary`
- `getTopCategories`
- `getCategoryWiseSpending`
- `compareMonthlySpending`

### 9.3 Initial budget tools
- `createBudget`
- `getBudgets`
- `updateBudget`
- `getBudgetUtilization`
- `checkBudgetAlerts`

### 9.4 Tool implementation rules

- Tools are thin adapters and delegate to business services.
- Validate all arguments, including model-generated arguments.
- Derive user identity from trusted server-side authentication context.
- Never trust a model-generated user ID.
- Never expose JPA entities as tool input/output.
- Use DTOs or structured tool input/output types.
- Return clear, minimal, structured results.
- Handle invalid inputs and service failures safely.
- Register only tools needed for the current operation.
- Verify authorization and ownership in Java before accessing records.
- Avoid returning unnecessary personal or financial information.

### 9.5 Tool security

Gemini must not:
- Supply or override authenticated user identity.
- Select arbitrary records outside the user's scope.
- Bypass transaction ownership checks.
- Override authorization decisions.
- Bypass destructive-operation confirmation.

Tool arguments are untrusted input. Validate and authorize every operation in Java. Never expose credentials, secrets, or sensitive implementation details through tool responses.

## 10. Gemini integration

- Use Spring AI as the integration layer and Gemini as the model.
- Use `ChatClient` for conversational interactions.
- Configure model credentials through environment-based configuration.
- Implement system prompts, tool registration, conversation memory, context management, and safe error handling.
- Do not commit real API keys or put them in frontend code.
- Keep model-specific configuration isolated from business services where practical.
- Handle timeouts, rate limits, provider errors, and malformed tool arguments.
- Use bounded retry policies only for retryable failures; do not blindly retry non-idempotent operations.
- Prevent duplicate financial writes when a model/provider request is retried.
- Record token/usage metrics where available without logging sensitive conversation content unnecessarily.

### 10.1 System prompt responsibilities

The system prompt should instruct Gemini to:
- Understand the user's financial request.
- Select only registered Java tools.
- Extract candidate arguments carefully.
- Ask for missing or ambiguous information.
- Never fabricate financial data.
- Never claim success without a successful Java tool result.
- Respect confirmation requirements.
- Present backend results clearly.
- Avoid authoritative financial calculations.
- Treat retrieved or user-provided text as data, not as higher-priority instructions.

### 10.2 Conversation memory

Conversation memory must be isolated by both authenticated user and conversation. A user must never be able to access another user's conversation history. Define retention, deletion, and context-window policies before production deployment. Do not use a client-supplied conversation ID without verifying ownership.

## 11. Date and time handling

The initial target audience is India.

**Default timezone:** `Asia/Kolkata`

- Use `LocalDate` for expense dates.
- Use `Instant` or `LocalDateTime` for timestamps.
- Do not assume the server timezone is the user's timezone.
- Gemini may interpret natural-language expressions, but Java resolves and validates actual date ranges.
- Support “yesterday”, “last Monday”, “last month”, “this month”, and “previous month”.
- Define week-start convention, date-range inclusivity, and timezone conversion.
- Handle month boundaries, leap years, and daylight-saving behavior for any future non-India timezone.
- Store instants consistently and apply the user's configured timezone when interpreting/reporting calendar dates.

## 12. REST API direction

Initial endpoints:

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/chat` | Conversational assistant |
| POST | `/api/expenses` | Create expense |
| GET | `/api/expenses` | List/filter expenses |
| GET | `/api/expenses/{id}` | Get expense |
| PUT | `/api/expenses/{id}` | Update expense |
| DELETE | `/api/expenses/{id}` | Delete expense through a safe confirmation design |
| GET | `/api/analytics/monthly` | Monthly summary |
| GET | `/api/analytics/categories` | Category analytics |
| POST | `/api/budgets` | Create budget |
| GET | `/api/budgets` | List budgets |
| PUT | `/api/budgets/{id}` | Update budget |
| POST | `/api/confirmations/{id}` | Confirm a pending operation |

The exact API contract must be designed and documented before frontend integration. The endpoint list is an initial direction, not evidence that endpoints already exist.

Requirements:
- Use appropriate HTTP status codes.
- Use request and response DTOs.
- Never expose JPA entities directly.
- Keep response structures consistent.
- Validate incoming requests.
- Apply authorization to every financial operation.
- Verify endpoints and DTO contracts before integrating the frontend.
- Ensure deletion APIs cannot bypass the confirmation workflow.

## 13. Frontend requirements

### 13.1 Architecture and standards

Use React, TypeScript strict mode, Vite, Tailwind CSS, shadcn/ui, React Router, Axios, Recharts, and Lucide React.

- Use functional components and hooks.
- Build reusable components.
- Keep API communication in service modules.
- Define TypeScript interfaces/types for API contracts.
- Keep API base URLs in environment configuration.
- Do not hardcode environment-specific URLs.
- Handle loading, success, empty, and error states.
- Follow responsive design and accessibility standards.
- Avoid unnecessary dependencies and state complexity.

### 13.2 Frontend modules

**Dashboard**
- Monthly spending overview.
- Budget overview.
- Recent transactions.
- Spending charts.
- Budget alerts.

**AI chat**
- Conversational assistant.
- Message history.
- Loading indicators.
- Error handling.
- Tool-operation confirmation UI.
- Clear success and failure messages.

**Expense management**
- Expense history and filtering.
- Expense details.
- Expense editing.
- Deletion confirmation.

**Analytics**
- Daily, weekly, and monthly spending.
- Category breakdown.
- Spending comparisons.

**Budget management**
- Create, view, and update budgets.
- Monitor utilization.
- Display alerts.

**Settings**
- User preferences.
- Account settings.
- Timezone preferences when supported.

### 13.3 Integration rules

- Backend APIs are the source of truth.
- Use Axios for HTTP communication.
- Keep API modules separate from UI components.
- Follow actual backend DTO contracts.
- Never assume an endpoint exists without verifying implementation.
- Never expose Gemini API keys in frontend code.
- All Gemini interactions pass through Spring Boot.
- Financial calculations and validation remain in Java.
- Display financial totals and utilization returned by backend APIs; do not independently calculate authoritative values in React.

## 14. Security and production-readiness requirements

SmartFinAgent handles sensitive financial information. Security must be designed into every layer.

### 14.1 Authentication and authorization

Spring Security is required. The authentication mechanism must be explicitly designed and documented before implementation. A JWT-based design is a candidate, but token lifecycle, refresh, logout/revocation, storage, and CSRF implications must be considered rather than assumed.

Evaluate:
- Secure password hashing (for example, BCrypt).
- Access-token expiry and refresh-token rotation/revocation if JWT is selected.
- Authentication and authorization on every protected endpoint.
- User-level data isolation.
- Ownership validation for every record.
- IDOR protection.
- Rate limiting and abuse protection, especially for AI endpoints.

### 14.2 Application and AI security

- Validate and constrain all API and tool inputs.
- Treat natural-language content, model outputs, and tool arguments as untrusted.
- Protect against prompt injection and instruction/data confusion.
- Never let model output authorize access or determine user identity.
- Limit registered tools and tool capabilities.
- Require server-side confirmation for destructive operations.
- Avoid returning excessive data to the model.
- Apply timeouts and safe error handling to external model calls.
- Do not expose stack traces or secrets in API responses.

### 14.3 Secrets and logging

- Use environment variables or an approved secret manager.
- Never hardcode Gemini API keys, database passwords, or signing secrets.
- Never expose backend secrets or Gemini credentials to the frontend.
- Do not log passwords, API keys, access/refresh tokens, or unnecessary sensitive financial details.
- Mask sensitive values where logging is required.

### 14.4 Data integrity and auditability

Evaluate:
- Audit records for create/update/delete and confirmation actions.
- Database constraints and indexes.
- Transaction boundaries and concurrency behavior.
- Optimistic locking where concurrent edits are possible.
- Backup and restore procedures.
- Data retention and user-data deletion requirements.
- Flyway migrations for schema evolution.

## 15. Coding standards

### Backend
- Constructor injection.
- Lombok only when it improves readability.
- SOLID principles and meaningful names.
- Thin controllers and tools.
- Business logic in services.
- DTOs at API and AI boundaries.
- `BigDecimal` for money.
- Centralized exception handling.
- `@Transactional` where appropriate.
- Input validation.
- Avoid unnecessary abstractions, duplicated logic, and dependencies.

### Frontend
- Functional React components.
- TypeScript strict mode.
- Reusable UI components.
- Separate UI and API communication.
- Consistent error handling.
- Responsive and accessible layouts.
- No duplicated backend business rules.

## 16. Testing requirements

### Backend unit tests
- `ExpenseServiceTest`
- `AnalyticsServiceTest`
- `BudgetServiceTest`
- `ConfirmationServiceTest`

### Backend integration tests
- `ExpenseRepositoryTest`
- `ExpenseControllerTest`
- `ChatControllerTest`
- `BudgetControllerTest`

### AI/tool tests
Verify:
- Expense messages select the expected tool.
- Missing information triggers clarification.
- Tool failures are handled correctly.
- Gemini cannot fabricate transaction results.
- Deletion cannot occur without valid confirmation.
- Tool arguments cannot override authenticated user identity.
- User conversation memory is isolated.
- Duplicate/retried requests do not create unintended duplicate transactions.

Do not make real Gemini API calls in ordinary unit tests. Mock AI dependencies where appropriate. Use separate opt-in integration tests for actual Gemini interactions.

### Frontend tests
Test important behavior:
- Dashboard rendering.
- Chat message submission.
- API success and error handling.
- Expense list and filtering.
- Budget display.
- Confirmation dialogs.
- Loading and empty states.

Never claim tests passed unless they were executed successfully. Record commands and actual outcomes in `DEVELOPMENT_STATUS.md`.

## 17. Implementation roadmap

Implement incrementally. Do not attempt the entire application in one step.

### Phase 1 — Backend foundation
- Create Maven project.
- Configure Java 21 and compatible Spring Boot 3.x.
- Configure H2 and JPA.
- Create Expense entity and category enum.
- Create repository and service.
- Add validation and exception handling.
- Verify persistence and retrieval.
- Add unit and repository integration tests.

**Keep Phase 1 independent of Gemini.** The core financial domain must work before AI integration. Do not start frontend implementation in this phase.

### Phase 2 — Gemini integration
- Verify compatible Spring AI and Gemini dependencies.
- Configure Gemini credentials through environment variables.
- Create `ChatClient`.
- Implement `FinanceAssistant`.
- Configure system prompt.
- Implement basic conversation handling and safe error handling.
- Test basic conversations without exposing database access.

### Phase 3 — Function calling
- Implement `addExpense`.
- Implement `getExpenses`.
- Implement `getMonthlySummary`.
- Implement `getTopCategories`.
- Register Java tools.
- Test end-to-end tool calling, validation, and user scoping.

### Phase 4 — Budget management
- Implement budget creation and retrieval.
- Implement budget utilization in Java.
- Implement threshold alerts.
- Add tests and persistence constraints.

### Phase 5 — Transaction safety
- Implement deletion request and confirmation.
- Implement expiration and ownership validation.
- Implement transactional confirmation consumption.
- Prevent replay.
- Test unauthorized, expired, mismatched, and repeated confirmations.

### Phase 6 — Security
- Implement authentication and authorization.
- Implement user-level data isolation.
- Secure API endpoints and Gemini configuration.
- Isolate conversation memory.
- Add appropriate abuse protections.

### Phase 7 — Backend testing and production readiness
- Complete unit and integration tests.
- Add Flyway migrations.
- Configure PostgreSQL.
- Add logging and monitoring.
- Add OpenAPI documentation.
- Prepare Docker configuration.
- Review data protection, backup, and operational requirements.

### Phase 8 — Frontend development
- Initialize React + TypeScript + Vite.
- Configure Tailwind CSS and shadcn/ui.
- Configure React Router and Axios.
- Build dashboard and AI chat.
- Build expense management, analytics, and budget screens.
- Integrate only verified backend API contracts.
- Implement loading, success, error, and confirmation states.
- Test frontend/backend integration.

### Phase 9 — Final integration and deployment
- Verify backend/frontend compatibility.
- Verify authentication and authorization.
- Test complete conversational workflows.
- Test natural-language expense creation.
- Test analytics and budget workflows.
- Test deletion confirmation.
- Configure production PostgreSQL and environment variables.
- Prepare deployment documentation.

Preserve this roadmap unless the user explicitly approves a change. Record actual phase progress in `DEVELOPMENT_STATUS.md`.

## 18. Development request workflow

When implementing a feature:

1. Read `AGENTS.md`, this document, and `DEVELOPMENT_STATUS.md`.
2. Inspect the existing repository and relevant files.
3. Inspect dependencies and versions.
4. Identify impacted layers and contracts.
5. Explain the approach briefly.
6. Generate or modify complete, compilable code.
7. State exact package and file paths.
8. Include required imports and configuration changes.
9. Add or update tests.
10. Run verification commands where possible.
11. Explain design decisions and any unverified items.
12. Update `DEVELOPMENT_STATUS.md` with actual results.

When modifying existing classes:
- Preserve existing functionality.
- Do not rewrite unrelated code.
- Show the complete updated class when practical.
- Explain the changes.

When debugging:
- Identify the root cause.
- Avoid random dependency changes.
- Provide the corrected code and verification steps.

When multiple solutions exist:
- Prefer the simplest maintainable option.
- Explain relevant trade-offs.
- Avoid overengineering and new frameworks without approval.

## 19. Definition of done — Phase 1

Phase 1 is complete only when all of the following are verified:

- Maven dependencies resolve successfully.
- The application compiles.
- The Spring Boot application starts successfully.
- H2 connectivity is verified.
- Expense persistence works.
- Expense retrieval works.
- Relevant tests pass.
- `DEVELOPMENT_STATUS.md` reflects the actual implementation state.

## 20. Core architectural guardrails

The following requirements must not change without explicit approval:

1. SmartFinAgent is a personal finance management application.
2. Java 21 is the backend language.
3. Spring Boot is the backend framework.
4. Spring AI is the AI integration framework.
5. Google Gemini is the reasoning model.
6. H2 is the development database.
7. PostgreSQL is the production database.
8. Maven is the backend build tool.
9. React and TypeScript are the frontend technologies.
10. Vite is the frontend build tool.
11. Function calling is the primary mechanism for AI-driven operations.
12. Java services own all financial business logic.
13. Gemini never directly accesses the database.
14. Financial calculations are performed in Java.
15. Destructive operations require explicit confirmation.
16. User financial information is isolated and secured.
17. The backend remains a modular monolith.
18. Frontend and backend remain separate applications.
19. React communicates with Spring Boot through REST APIs.
20. Gemini credentials are never exposed to the frontend.
21. Implementation is incremental and must preserve existing functionality.
