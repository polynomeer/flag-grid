# Initial DDL Notes

## 목적
- MVP 핵심 테이블과 제약을 Flyway 구현 전에 문서로 고정합니다.

## 핵심 테이블

### competitions
- `id BIGSERIAL PRIMARY KEY`
- `slug VARCHAR(100) NOT NULL UNIQUE`
- `title VARCHAR(200) NOT NULL`
- `mode VARCHAR(32) NOT NULL`
- `status VARCHAR(32) NOT NULL`
- `starts_at TIMESTAMPTZ NULL`
- `freezes_at TIMESTAMPTZ NULL`
- `ends_at TIMESTAMPTZ NULL`
- `version BIGINT NOT NULL DEFAULT 0`
- CHECK: `starts_at <= freezes_at <= ends_at` when present

### teams
- `id BIGSERIAL PRIMARY KEY`
- `competition_id BIGINT NOT NULL REFERENCES competitions(id)`
- `name VARCHAR(100) NOT NULL`
- `status VARCHAR(32) NOT NULL`
- `score_visibility VARCHAR(32) NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL`
- UNIQUE: `(competition_id, name)`

### team_members
- `id BIGSERIAL PRIMARY KEY`
- `competition_id BIGINT NOT NULL REFERENCES competitions(id)`
- `team_id BIGINT NOT NULL REFERENCES teams(id)`
- `username VARCHAR(100) NOT NULL`
- `role VARCHAR(32) NOT NULL`
- `joined_at TIMESTAMPTZ NOT NULL`
- UNIQUE: `(competition_id, username)`
- UNIQUE: `(team_id, username)`

### challenges
- `id BIGSERIAL PRIMARY KEY`
- `competition_id BIGINT NOT NULL REFERENCES competitions(id)`
- `category_slug VARCHAR(64) NOT NULL`
- `slug VARCHAR(100) NOT NULL`
- `title VARCHAR(200) NOT NULL`
- `body_markdown TEXT NOT NULL`
- `status VARCHAR(32) NOT NULL`
- `score_policy VARCHAR(32) NOT NULL`
- `initial_score INT NOT NULL`
- `version BIGINT NOT NULL DEFAULT 0`
- UNIQUE: `(competition_id, slug)`

### challenge_flags
- `id BIGSERIAL PRIMARY KEY`
- `challenge_id BIGINT NOT NULL REFERENCES challenges(id)`
- `type VARCHAR(32) NOT NULL`
- `secret_hash VARCHAR(255) NOT NULL`
- `matcher_config JSONB NOT NULL DEFAULT '{}'::jsonb`

### hints
- `id BIGSERIAL PRIMARY KEY`
- `challenge_id BIGINT NOT NULL REFERENCES challenges(id)`
- `title VARCHAR(200) NOT NULL`
- `body_markdown TEXT NOT NULL`
- `cost INT NOT NULL`
- `display_order INT NOT NULL DEFAULT 0`

### attachments
- `id BIGSERIAL PRIMARY KEY`
- `challenge_id BIGINT NOT NULL REFERENCES challenges(id)`
- `file_name VARCHAR(255) NOT NULL`
- `storage_key VARCHAR(500) NOT NULL`
- `content_type VARCHAR(150) NOT NULL`
- `size_bytes BIGINT NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL`

### hint_unlocks
- `id BIGSERIAL PRIMARY KEY`
- `competition_id BIGINT NOT NULL REFERENCES competitions(id)`
- `team_id BIGINT NOT NULL REFERENCES teams(id)`
- `hint_id BIGINT NOT NULL REFERENCES hints(id)`
- `cost INT NOT NULL`
- `unlocked_at TIMESTAMPTZ NOT NULL`
- UNIQUE: `(competition_id, team_id, hint_id)`

### submissions
- `id BIGSERIAL PRIMARY KEY`
- `competition_id BIGINT NOT NULL REFERENCES competitions(id)`
- `request_id UUID NOT NULL`
- `team_id BIGINT NOT NULL REFERENCES teams(id)`
- `challenge_id BIGINT NOT NULL REFERENCES challenges(id)`
- `result VARCHAR(32) NOT NULL`
- `submitted_at TIMESTAMPTZ NOT NULL`
- UNIQUE: `(competition_id, request_id)`

### challenge_solves
- `id BIGSERIAL PRIMARY KEY`
- `competition_id BIGINT NOT NULL REFERENCES competitions(id)`
- `team_id BIGINT NOT NULL REFERENCES teams(id)`
- `challenge_id BIGINT NOT NULL REFERENCES challenges(id)`
- `score INT NOT NULL`
- `solved_at TIMESTAMPTZ NOT NULL`
- UNIQUE: `(competition_id, team_id, challenge_id)`

### score_events
- `id BIGSERIAL PRIMARY KEY`
- `competition_id BIGINT NOT NULL REFERENCES competitions(id)`
- `team_id BIGINT NOT NULL REFERENCES teams(id)`
- `type VARCHAR(32) NOT NULL`
- `points INT NOT NULL`
- `reference_type VARCHAR(32) NOT NULL`
- `reference_id VARCHAR(100) NOT NULL`
- `actor_type VARCHAR(32) NOT NULL`
- `actor_id VARCHAR(100) NOT NULL`
- `occurred_at TIMESTAMPTZ NOT NULL`

### audit_logs
- `id BIGSERIAL PRIMARY KEY`
- `actor_username VARCHAR(100) NOT NULL`
- `action VARCHAR(64) NOT NULL`
- `target_type VARCHAR(64) NOT NULL`
- `target_id VARCHAR(100) NOT NULL`
- `detail VARCHAR(500) NOT NULL`
- `occurred_at TIMESTAMPTZ NOT NULL`

### announcements
- `id BIGSERIAL PRIMARY KEY`
- `competition_id BIGINT NOT NULL REFERENCES competitions(id)`
- `title VARCHAR(200) NOT NULL`
- `body_markdown TEXT NOT NULL`
- `author_username VARCHAR(100) NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL`

### team_scores
- `id BIGSERIAL PRIMARY KEY`
- `competition_id BIGINT NOT NULL REFERENCES competitions(id)`
- `team_id BIGINT NOT NULL REFERENCES teams(id)`
- `total_score INT NOT NULL DEFAULT 0`
- `last_solved_at TIMESTAMPTZ NULL`
- `version BIGINT NOT NULL DEFAULT 0`
- UNIQUE: `(competition_id, team_id)`

### outbox_events
- `id BIGSERIAL PRIMARY KEY`
- `event_id UUID NOT NULL UNIQUE`
- `aggregate_type VARCHAR(64) NOT NULL`
- `aggregate_id VARCHAR(100) NOT NULL`
- `event_type VARCHAR(64) NOT NULL`
- `payload JSONB NOT NULL`
- `status VARCHAR(32) NOT NULL`
- `attempts INT NOT NULL DEFAULT 0`
- `available_at TIMESTAMPTZ NOT NULL`
- `created_at TIMESTAMPTZ NOT NULL`

## 필수 인덱스
- `challenge_solves (competition_id, team_id, challenge_id)` unique
- `submissions (competition_id, request_id)` unique
- `submissions (competition_id, team_id, submitted_at desc)`
- `team_members (competition_id, username)` unique
- `score_events (competition_id, team_id, occurred_at)`
- `announcements (competition_id, created_at desc, id desc)`
- `audit_logs (occurred_at desc)`
- `hint_unlocks (competition_id, team_id, hint_id)` unique
- `attachments (challenge_id, id)`
- `outbox_events (status, available_at, created_at)` partial on pending states

## 삭제 정책
- `submissions`, `challenge_solves`, `score_events`, `outbox_events`, `audit_logs`는 hard delete 금지
- 사용자 화면 숨김은 `status` 또는 `deleted_at` 사용
- 핵심 원장 테이블에는 `ON DELETE CASCADE` 사용 금지
