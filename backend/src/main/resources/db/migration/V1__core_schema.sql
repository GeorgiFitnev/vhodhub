-- =====================================================================
-- VhodHub V1 core schema (PostgreSQL 14+)
-- Conventions:
--  * Money = bigint minor units (euro cents). No floats, no rounding drift.
--  * Enums = text + CHECK (cheap to evolve via migration).
--  * Tenancy integrity: every apartment-scoped table carries building_id and a
--    COMPOSITE FK (apartment_id, building_id) -> apartments(id, building_id),
--    so a row can never reference an apartment of another building.
--  * One `buildings` row = one managed entrance ("вход"): one manager, one IBAN, one fund.
-- =====================================================================
CREATE EXTENSION IF NOT EXISTS citext;

-- ---------- Identity ----------
CREATE TABLE users (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email         citext NOT NULL UNIQUE,
  password_hash text   NOT NULL,
  full_name     text   NOT NULL,
  phone         text,
  locale        text   NOT NULL DEFAULT 'bg',
  status        text   NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','DISABLED')),
  created_at    timestamptz NOT NULL DEFAULT now(),
  updated_at    timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE refresh_tokens (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash  text NOT NULL UNIQUE,
  expires_at  timestamptz NOT NULL,
  revoked_at  timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE device_tokens (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id      uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  fcm_token    text NOT NULL UNIQUE,
  platform     text NOT NULL CHECK (platform IN ('ANDROID','IOS')),
  last_seen_at timestamptz NOT NULL DEFAULT now(),
  created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_device_tokens_user ON device_tokens(user_id);

-- ---------- Buildings & apartments ----------
CREATE TABLE buildings (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name         text NOT NULL,
  address_line text NOT NULL,
  city         text NOT NULL,
  postal_code  text,
  country      char(2) NOT NULL DEFAULT 'BG',
  entrance     text,                                   -- "вход" label, e.g. 'А', '2'
  iban         text CHECK (iban IS NULL OR iban ~ '^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$'),
  bank_name    text,
  currency     char(3) NOT NULL DEFAULT 'EUR',
  fee_due_day  smallint NOT NULL DEFAULT 10 CHECK (fee_due_day BETWEEN 1 AND 28),
  created_at   timestamptz NOT NULL DEFAULT now(),
  updated_at   timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE apartments (
  id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id          uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  number               text NOT NULL,
  floor                smallint,
  resident_count       smallint NOT NULL DEFAULT 1 CHECK (resident_count >= 0),
  ownership_share      numeric(7,4) NOT NULL DEFAULT 0 CHECK (ownership_share >= 0 AND ownership_share <= 100), -- "идеални части" in %
  tenant_can_view_fees boolean NOT NULL DEFAULT false,
  created_at           timestamptz NOT NULL DEFAULT now(),
  updated_at           timestamptz NOT NULL DEFAULT now(),
  UNIQUE (building_id, number),
  UNIQUE (id, building_id)                              -- target for composite FKs
);

-- Sum of ownership shares per building must not exceed 100% (checked at commit so bulk rebalancing works)
CREATE FUNCTION check_ownership_total() RETURNS trigger AS $$
BEGIN
  IF (SELECT COALESCE(SUM(ownership_share),0) FROM apartments WHERE building_id = NEW.building_id) > 100.0001 THEN
    RAISE EXCEPTION 'Ownership shares of building % exceed 100%%', NEW.building_id USING ERRCODE = 'check_violation';
  END IF;
  RETURN NULL;
END $$ LANGUAGE plpgsql;
CREATE CONSTRAINT TRIGGER trg_ownership_total
  AFTER INSERT OR UPDATE OF ownership_share ON apartments
  DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_ownership_total();

-- ---------- Invites & memberships (a membership = one "active context") ----------
CREATE TABLE invites (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id         uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  apartment_id        uuid,
  role                text NOT NULL CHECK (role IN ('MANAGER','OWNER','TENANT','PORTER')),
  invited_email       citext,
  token_hash          text NOT NULL UNIQUE,              -- SHA-256 of the one-time code; raw code never stored
  created_by_user_id  uuid NOT NULL REFERENCES users(id),
  expires_at          timestamptz NOT NULL,
  redeemed_at         timestamptz,
  redeemed_by_user_id uuid REFERENCES users(id),
  revoked_at          timestamptz,
  created_at          timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (apartment_id, building_id) REFERENCES apartments(id, building_id),
  CONSTRAINT ck_invite_scope CHECK (
    (role IN ('MANAGER','PORTER') AND apartment_id IS NULL) OR
    (role IN ('OWNER','TENANT')   AND apartment_id IS NOT NULL))
);
CREATE INDEX ix_invites_building ON invites(building_id) WHERE redeemed_at IS NULL AND revoked_at IS NULL;

CREATE TABLE memberships (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id      uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  building_id  uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  apartment_id uuid,
  role         text NOT NULL CHECK (role IN ('MANAGER','OWNER','TENANT','PORTER')),
  status       text NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','REVOKED')),
  invite_id    uuid REFERENCES invites(id),
  created_at   timestamptz NOT NULL DEFAULT now(),
  revoked_at   timestamptz,
  FOREIGN KEY (apartment_id, building_id) REFERENCES apartments(id, building_id),
  CONSTRAINT ck_membership_scope CHECK (
    (role IN ('MANAGER','PORTER') AND apartment_id IS NULL) OR
    (role IN ('OWNER','TENANT')   AND apartment_id IS NOT NULL))
);
CREATE UNIQUE INDEX ux_membership_active
  ON memberships (user_id, building_id, role, COALESCE(apartment_id, '00000000-0000-0000-0000-000000000000'::uuid))
  WHERE status = 'ACTIVE';
CREATE INDEX ix_memberships_user ON memberships(user_id) WHERE status = 'ACTIVE';
CREATE INDEX ix_memberships_building_role ON memberships(building_id, role) WHERE status = 'ACTIVE';

-- ---------- Finance ----------
CREATE TABLE fee_templates (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id        uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  name               text NOT NULL,
  category           text NOT NULL CHECK (category IN ('OPERATIONAL','REPAIR_FUND','OTHER')),
  kind               text NOT NULL CHECK (kind IN ('MONTHLY','ONE_OFF')),
  split_rule         text NOT NULL CHECK (split_rule IN ('EQUAL_PER_UNIT','PER_RESIDENT','BY_OWNERSHIP_SHARE')),
  total_amount_minor bigint NOT NULL CHECK (total_amount_minor > 0),
  start_period       date,                                -- first day of month
  end_period         date,
  active             boolean NOT NULL DEFAULT true,
  created_by_user_id uuid NOT NULL REFERENCES users(id),
  created_at         timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_fee_templates_building ON fee_templates(building_id) WHERE active;

-- One generation batch. UNIQUE(template_id, period) makes monthly generation idempotent.
CREATE TABLE charge_runs (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id        uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  template_id        uuid REFERENCES fee_templates(id),
  period             date,
  name               text NOT NULL,
  category           text NOT NULL CHECK (category IN ('OPERATIONAL','REPAIR_FUND','OTHER')),
  split_rule         text NOT NULL CHECK (split_rule IN ('EQUAL_PER_UNIT','PER_RESIDENT','BY_OWNERSHIP_SHARE')),
  total_amount_minor bigint NOT NULL CHECK (total_amount_minor > 0),
  due_date           date NOT NULL,
  created_by_user_id uuid NOT NULL REFERENCES users(id),
  created_at         timestamptz NOT NULL DEFAULT now(),
  UNIQUE (template_id, period)
);

CREATE TABLE unit_charges (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id   uuid NOT NULL,
  apartment_id  uuid NOT NULL,
  charge_run_id uuid NOT NULL REFERENCES charge_runs(id) ON DELETE CASCADE,
  category      text NOT NULL CHECK (category IN ('OPERATIONAL','REPAIR_FUND','OTHER')),
  description   text NOT NULL,
  amount_minor  bigint NOT NULL CHECK (amount_minor >= 0),
  basis_value   numeric(12,4) NOT NULL,                   -- snapshot: 1, residents, or share% used for the split
  due_date      date NOT NULL,
  period        date,
  created_at    timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (apartment_id, building_id) REFERENCES apartments(id, building_id),
  UNIQUE (charge_run_id, apartment_id)
);
CREATE INDEX ix_unit_charges_apt ON unit_charges(building_id, apartment_id, due_date);

CREATE TABLE payments (
  id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id          uuid NOT NULL,
  apartment_id         uuid NOT NULL,
  amount_minor         bigint NOT NULL CHECK (amount_minor > 0),
  method               text NOT NULL CHECK (method IN ('CASH','BANK_TRANSFER')),
  status               text NOT NULL CHECK (status IN ('PENDING_REVIEW','CONFIRMED','REJECTED')),
  paid_on              date NOT NULL,
  reference            text,
  proof_object_key     text,                              -- S3 key of uploaded receipt
  submitted_by_user_id uuid NOT NULL REFERENCES users(id),
  reviewed_by_user_id  uuid REFERENCES users(id),
  reviewed_at          timestamptz,
  reject_reason        text,
  created_at           timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (apartment_id, building_id) REFERENCES apartments(id, building_id),
  CONSTRAINT ck_reject_reason CHECK (status <> 'REJECTED' OR reject_reason IS NOT NULL)
);
CREATE INDEX ix_payments_apt ON payments(building_id, apartment_id, paid_on DESC);
CREATE INDEX ix_payments_review ON payments(building_id) WHERE status = 'PENDING_REVIEW';

CREATE TABLE payment_allocations (
  payment_id   uuid NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
  charge_id    uuid NOT NULL REFERENCES unit_charges(id) ON DELETE CASCADE,
  amount_minor bigint NOT NULL CHECK (amount_minor > 0),
  PRIMARY KEY (payment_id, charge_id)
);
CREATE INDEX ix_alloc_charge ON payment_allocations(charge_id);

CREATE TABLE issues (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id         uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  apartment_id        uuid,
  scope               text NOT NULL CHECK (scope IN ('COMMON_AREA','LOBBY','UNIT')),
  title               text NOT NULL,
  description         text,
  status              text NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','IN_PROGRESS','RESOLVED','REJECTED')),
  reported_by_user_id uuid NOT NULL REFERENCES users(id),
  reporter_role       text NOT NULL CHECK (reporter_role IN ('MANAGER','OWNER','TENANT','PORTER')),
  manager_note        text,
  created_at          timestamptz NOT NULL DEFAULT now(),
  updated_at          timestamptz NOT NULL DEFAULT now(),
  resolved_at         timestamptz,
  FOREIGN KEY (apartment_id, building_id) REFERENCES apartments(id, building_id)
);
CREATE INDEX ix_issues_building_status ON issues(building_id, status, created_at DESC);

CREATE TABLE issue_photos (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  issue_id     uuid NOT NULL REFERENCES issues(id) ON DELETE CASCADE,
  object_key   text NOT NULL,
  content_type text NOT NULL,
  created_at   timestamptz NOT NULL DEFAULT now()
);

-- Repair costs / building expenses (optionally linked to an issue)
CREATE TABLE expenses (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id        uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  issue_id           uuid REFERENCES issues(id),
  fund               text NOT NULL CHECK (fund IN ('OPERATIONAL','REPAIR_FUND')),
  description        text NOT NULL,
  amount_minor       bigint NOT NULL CHECK (amount_minor > 0),
  spent_on           date NOT NULL,
  receipt_object_key text,
  recorded_by_user_id uuid NOT NULL REFERENCES users(id),
  created_at         timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_expenses_building ON expenses(building_id, spent_on DESC);

-- ---------- Read models ----------
CREATE VIEW unit_charge_status AS
SELECT uc.id AS charge_id, uc.building_id, uc.apartment_id, uc.category, uc.description,
       uc.amount_minor, uc.due_date, uc.period,
       COALESCE(al.allocated, 0)                    AS allocated_minor,
       uc.amount_minor - COALESCE(al.allocated, 0)  AS outstanding_minor
FROM unit_charges uc
LEFT JOIN (SELECT pa.charge_id, SUM(pa.amount_minor) AS allocated
           FROM payment_allocations pa JOIN payments p ON p.id = pa.payment_id AND p.status = 'CONFIRMED'
           GROUP BY pa.charge_id) al ON al.charge_id = uc.id;

CREATE VIEW apartment_balances AS
SELECT a.building_id, a.id AS apartment_id,
       COALESCE(c.charged, 0)                         AS charged_minor,
       COALESCE(p.paid, 0)                            AS paid_minor,
       COALESCE(c.charged, 0) - COALESCE(p.paid, 0)   AS balance_minor,   -- >0 = owes, <0 = credit
       COALESCE(c.overdue, 0)                         AS overdue_minor
FROM apartments a
LEFT JOIN (SELECT apartment_id, SUM(amount_minor) AS charged,
                  SUM(outstanding_minor) FILTER (WHERE due_date < CURRENT_DATE) AS overdue
           FROM unit_charge_status GROUP BY apartment_id) c ON c.apartment_id = a.id
LEFT JOIN (SELECT apartment_id, SUM(amount_minor) AS paid
           FROM payments WHERE status = 'CONFIRMED' GROUP BY apartment_id) p ON p.apartment_id = a.id;

CREATE VIEW building_fund_summary AS
SELECT b.id AS building_id,
       COALESCE((SELECT SUM(pa.amount_minor) FROM payment_allocations pa
                 JOIN payments p ON p.id = pa.payment_id AND p.status = 'CONFIRMED'
                 JOIN unit_charges uc ON uc.id = pa.charge_id
                 WHERE p.building_id = b.id AND uc.category = 'REPAIR_FUND'), 0) AS repair_collected_minor,
       COALESCE((SELECT SUM(e.amount_minor) FROM expenses e
                 WHERE e.building_id = b.id AND e.fund = 'REPAIR_FUND'), 0)       AS repair_spent_minor
FROM buildings b;

-- ---------- Governance & communication ----------
CREATE TABLE announcements (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id        uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  title              text NOT NULL,
  body               text NOT NULL,
  severity           text NOT NULL DEFAULT 'INFO' CHECK (severity IN ('INFO','URGENT')),
  audience           text NOT NULL DEFAULT 'ALL_RESIDENTS' CHECK (audience IN ('ALL_RESIDENTS','OWNERS_ONLY')),
  created_by_user_id uuid NOT NULL REFERENCES users(id),
  published_at       timestamptz NOT NULL DEFAULT now(),
  expires_at         timestamptz
);
CREATE INDEX ix_announcements_building ON announcements(building_id, published_at DESC);

CREATE TABLE documents (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id         uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  title               text NOT NULL,
  description         text,
  object_key          text NOT NULL,
  file_name           text NOT NULL,
  content_type        text NOT NULL,
  size_bytes          bigint NOT NULL CHECK (size_bytes >= 0),
  audience            text NOT NULL DEFAULT 'ALL_RESIDENTS' CHECK (audience IN ('ALL_RESIDENTS','OWNERS_ONLY')),
  uploaded_by_user_id uuid NOT NULL REFERENCES users(id),
  created_at          timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_documents_building ON documents(building_id, created_at DESC);

CREATE TABLE polls (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id        uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  title              text NOT NULL,
  description        text,
  audience           text NOT NULL DEFAULT 'OWNERS_ONLY' CHECK (audience IN ('ALL_RESIDENTS','OWNERS_ONLY')),
  weighting          text NOT NULL DEFAULT 'PER_UNIT' CHECK (weighting IN ('PER_UNIT','BY_OWNERSHIP_SHARE')),
  status             text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','OPEN','CLOSED')),
  opens_at           timestamptz,
  closes_at          timestamptz,
  created_by_user_id uuid NOT NULL REFERENCES users(id),
  created_at         timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE poll_options (
  id       uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  poll_id  uuid NOT NULL REFERENCES polls(id) ON DELETE CASCADE,
  label    text NOT NULL,
  position smallint NOT NULL,
  UNIQUE (id, poll_id)
);

-- One vote per apartment per poll; option must belong to the same poll (composite FK)
CREATE TABLE poll_votes (
  poll_id          uuid NOT NULL,
  apartment_id     uuid NOT NULL,
  building_id      uuid NOT NULL,
  option_id        uuid NOT NULL,
  voted_by_user_id uuid NOT NULL REFERENCES users(id),
  weight           numeric(7,4) NOT NULL,                  -- snapshot at vote time
  voted_at         timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (poll_id, apartment_id),
  FOREIGN KEY (poll_id) REFERENCES polls(id) ON DELETE CASCADE,
  FOREIGN KEY (option_id, poll_id) REFERENCES poll_options(id, poll_id),
  FOREIGN KEY (apartment_id, building_id) REFERENCES apartments(id, building_id)
);

-- ---------- Front desk (porter) ----------
CREATE TABLE parcels (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id         uuid NOT NULL,
  apartment_id        uuid NOT NULL,
  carrier             text,
  tracking_ref        text,
  description         text,
  status              text NOT NULL DEFAULT 'AWAITING_PICKUP' CHECK (status IN ('AWAITING_PICKUP','COLLECTED')),
  received_at         timestamptz NOT NULL DEFAULT now(),
  logged_by_user_id   uuid NOT NULL REFERENCES users(id),
  collected_at        timestamptz,
  collected_by_name   text,
  closed_by_user_id   uuid REFERENCES users(id),
  FOREIGN KEY (apartment_id, building_id) REFERENCES apartments(id, building_id),
  CONSTRAINT ck_parcel_collected CHECK ((status = 'COLLECTED') = (collected_at IS NOT NULL))
);
CREATE INDEX ix_parcels_pending ON parcels(building_id, apartment_id) WHERE status = 'AWAITING_PICKUP';

CREATE TABLE visitors (
  id                          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id                 uuid NOT NULL,
  apartment_id                uuid NOT NULL,
  kind                        text NOT NULL CHECK (kind IN ('GUEST','CONTRACTOR','DELIVERY')),
  visitor_name                text NOT NULL,
  company                     text,
  vehicle_plate               text,
  purpose                     text,
  status                      text NOT NULL DEFAULT 'EXPECTED' CHECK (status IN ('EXPECTED','ARRIVED','DEPARTED','CANCELLED','DENIED')),
  valid_from                  timestamptz,
  valid_until                 timestamptz,
  pre_authorized_by_user_id   uuid REFERENCES users(id),   -- null = walk-in logged by porter
  logged_by_user_id           uuid REFERENCES users(id),
  arrived_at                  timestamptz,
  departed_at                 timestamptz,
  created_at                  timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (apartment_id, building_id) REFERENCES apartments(id, building_id)
);
CREATE INDEX ix_visitors_building ON visitors(building_id, status, valid_from);

CREATE TABLE shift_notes (
  id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id    uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  author_user_id uuid NOT NULL REFERENCES users(id),
  shift_date     date NOT NULL DEFAULT CURRENT_DATE,
  body           text NOT NULL,
  created_at     timestamptz NOT NULL DEFAULT now()
);

-- ---------- Notifications (inbox + transactional outbox for FCM) ----------
-- Written in the SAME transaction as the business event; a dispatcher polls
-- `WHERE push_status='PENDING' ... FOR UPDATE SKIP LOCKED` and calls FCM.
CREATE TABLE notifications (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id         uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  building_id     uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  type            text NOT NULL,                           -- PARCEL_RECEIVED, ANNOUNCEMENT_URGENT, ...
  title           text NOT NULL,
  body            text NOT NULL,
  data            jsonb NOT NULL DEFAULT '{}',
  push_status     text NOT NULL DEFAULT 'PENDING' CHECK (push_status IN ('PENDING','SENT','FAILED','SKIPPED')),
  push_attempts   smallint NOT NULL DEFAULT 0,
  next_attempt_at timestamptz NOT NULL DEFAULT now(),
  sent_at         timestamptz,
  read_at         timestamptz,
  created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_notifications_pending ON notifications(next_attempt_at) WHERE push_status = 'PENDING';
CREATE INDEX ix_notifications_user ON notifications(user_id, created_at DESC);

CREATE TABLE audit_log (
  id            bigserial PRIMARY KEY,
  building_id   uuid,
  actor_user_id uuid REFERENCES users(id),
  actor_role    text,
  action        text NOT NULL,
  entity_type   text NOT NULL,
  entity_id     uuid,
  details       jsonb NOT NULL DEFAULT '{}',
  created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_building ON audit_log(building_id, created_at DESC);
