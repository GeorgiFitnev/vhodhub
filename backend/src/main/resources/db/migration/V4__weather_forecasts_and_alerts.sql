CREATE TABLE weather_forecasts (
  building_id                  uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  forecast_date                date NOT NULL,
  weather_code                 smallint NOT NULL,
  min_temperature_c            double precision NOT NULL,
  max_temperature_c            double precision NOT NULL,
  precipitation_probability    smallint NOT NULL CHECK (precipitation_probability BETWEEN 0 AND 100),
  rain_mm                      double precision NOT NULL CHECK (rain_mm >= 0),
  snowfall_cm                  double precision NOT NULL CHECK (snowfall_cm >= 0),
  wind_gust_kmh                double precision NOT NULL CHECK (wind_gust_kmh >= 0),
  fetched_at                   timestamptz NOT NULL,
  PRIMARY KEY (building_id, forecast_date)
);

CREATE TABLE weather_alerts (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  building_id     uuid NOT NULL REFERENCES buildings(id) ON DELETE CASCADE,
  forecast_date   date NOT NULL,
  hazard          text NOT NULL CHECK (hazard IN ('HIGH_WIND','HEAVY_SNOW','HEAVY_RAIN')),
  observed_value  double precision NOT NULL,
  threshold_value double precision NOT NULL,
  unit            text NOT NULL,
  notified_at     timestamptz NOT NULL DEFAULT now(),
  UNIQUE (building_id, forecast_date, hazard)
);
