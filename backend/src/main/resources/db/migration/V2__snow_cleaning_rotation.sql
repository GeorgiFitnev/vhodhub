CREATE TABLE snow_cleaning_seasons (
  id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id        uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  start_date         date NOT NULL,
  end_date           date NOT NULL,
  created_by_user_id uuid NOT NULL REFERENCES users(id),
  created_at         timestamptz NOT NULL DEFAULT now(),
  CHECK (end_date >= start_date),
  UNIQUE (id, building_id)
);
CREATE INDEX ix_snow_cleaning_seasons_building
  ON snow_cleaning_seasons(building_id, start_date);

CREATE TABLE snow_cleaning_assignments (
  id                       uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  season_id                uuid NOT NULL,
  building_id              uuid NOT NULL,
  assignment_date          date NOT NULL,
  apartment_id             uuid NOT NULL,
  scheduled_apartment_id   uuid NOT NULL,
  status                   text NOT NULL DEFAULT 'SCHEDULED'
                           CHECK (status IN ('SCHEDULED','SKIPPED')),
  created_at               timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (season_id, building_id)
    REFERENCES snow_cleaning_seasons(id, building_id) ON DELETE CASCADE,
  FOREIGN KEY (apartment_id, building_id)
    REFERENCES apartments(id, building_id),
  FOREIGN KEY (scheduled_apartment_id, building_id)
    REFERENCES apartments(id, building_id),
  UNIQUE (season_id, assignment_date)
);
CREATE INDEX ix_snow_cleaning_assignments_building_date
  ON snow_cleaning_assignments(building_id, assignment_date);
