ALTER TABLE buildings
  ADD COLUMN latitude numeric(8,6),
  ADD COLUMN longitude numeric(9,6),
  ADD CONSTRAINT ck_building_weather_location CHECK (
    (latitude IS NULL AND longitude IS NULL) OR
    (latitude IS NOT NULL AND longitude IS NOT NULL
      AND latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
  );
