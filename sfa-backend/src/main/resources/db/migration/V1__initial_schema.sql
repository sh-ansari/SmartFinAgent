-- SmartFinAgent initial schema (compatible with PostgreSQL and H2 MODE=PostgreSQL)

CREATE TABLE users (
    id UUID NOT NULL,
    email VARCHAR(180) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    role VARCHAR(30) NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE TABLE refresh_tokens (
    id UUID NOT NULL,
    user_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    revoked_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT pk_refresh_tokens PRIMARY KEY (id),
    CONSTRAINT uk_refresh_tokens_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);

CREATE TABLE conversations (
    id UUID NOT NULL,
    user_id VARCHAR(100) NOT NULL,
    title VARCHAR(120) NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_conversations PRIMARY KEY (id)
);
CREATE INDEX idx_conversations_user_updated ON conversations (user_id, updated_at);

CREATE TABLE expenses (
    id UUID NOT NULL,
    user_id VARCHAR(100) NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    merchant VARCHAR(150),
    description VARCHAR(500),
    category VARCHAR(40) NOT NULL,
    expense_date DATE NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL,
    CONSTRAINT pk_expenses PRIMARY KEY (id),
    CONSTRAINT chk_expenses_amount_positive CHECK (amount >= 0.01),
    CONSTRAINT chk_expenses_category CHECK (
        category IN (
            'FOOD', 'GROCERIES', 'TRANSPORT', 'UTILITIES', 'RENT', 'HEALTHCARE',
            'ENTERTAINMENT', 'SHOPPING', 'EDUCATION', 'TRAVEL', 'SUBSCRIPTIONS',
            'PERSONAL_CARE', 'INVESTMENTS', 'OTHER'
        )
    )
);
CREATE INDEX idx_expenses_user_date ON expenses (user_id, expense_date);
CREATE INDEX idx_expenses_user_category ON expenses (user_id, category);

CREATE TABLE budgets (
    id UUID NOT NULL,
    user_id VARCHAR(100) NOT NULL,
    category VARCHAR(40),
    scope_key VARCHAR(40) NOT NULL,
    monthly_limit NUMERIC(14, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    budget_month DATE NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL,
    CONSTRAINT pk_budgets PRIMARY KEY (id),
    CONSTRAINT uk_budgets_user_scope_month UNIQUE (user_id, scope_key, budget_month),
    CONSTRAINT chk_budgets_limit_positive CHECK (monthly_limit >= 0.01),
    CONSTRAINT chk_budgets_category CHECK (
        category IS NULL OR category IN (
            'FOOD', 'GROCERIES', 'TRANSPORT', 'UTILITIES', 'RENT', 'HEALTHCARE',
            'ENTERTAINMENT', 'SHOPPING', 'EDUCATION', 'TRAVEL', 'SUBSCRIPTIONS',
            'PERSONAL_CARE', 'INVESTMENTS', 'OTHER'
        )
    )
);
CREATE INDEX idx_budgets_user_month ON budgets (user_id, budget_month);

CREATE TABLE budget_alert_events (
    id UUID NOT NULL,
    budget_id UUID NOT NULL,
    user_id VARCHAR(100) NOT NULL,
    budget_month DATE NOT NULL,
    threshold_percent INTEGER NOT NULL,
    utilization_percent NUMERIC(14, 2) NOT NULL,
    spent_amount NUMERIC(14, 2) NOT NULL,
    limit_amount NUMERIC(14, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    triggered_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_budget_alert_events PRIMARY KEY (id),
    CONSTRAINT uk_budget_alert_event_unique UNIQUE (budget_id, budget_month, threshold_percent),
    CONSTRAINT chk_budget_alert_threshold CHECK (threshold_percent IN (50, 75, 90, 100))
);
CREATE INDEX idx_budget_alert_events_user_month ON budget_alert_events (user_id, budget_month);

CREATE TABLE confirmations (
    id UUID NOT NULL,
    user_id VARCHAR(100) NOT NULL,
    transaction_id UUID NOT NULL,
    operation_type VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    target_summary VARCHAR(300) NOT NULL,
    expires_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    confirmed_at TIMESTAMP(6) WITH TIME ZONE,
    consumed_at TIMESTAMP(6) WITH TIME ZONE,
    version BIGINT NOT NULL,
    CONSTRAINT pk_confirmations PRIMARY KEY (id),
    CONSTRAINT uk_confirmations_token_hash UNIQUE (token_hash),
    CONSTRAINT chk_confirmations_operation_type CHECK (operation_type IN ('DELETE_EXPENSE', 'DELETE_BUDGET')),
    CONSTRAINT chk_confirmations_status CHECK (status IN ('PENDING', 'CONSUMED', 'EXPIRED', 'CANCELLED'))
);
CREATE INDEX idx_confirmations_user_status ON confirmations (user_id, status);
CREATE INDEX idx_confirmations_expires_at ON confirmations (expires_at);
