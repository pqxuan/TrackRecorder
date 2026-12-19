ALTER TABLE points ADD COLUMN verticalAccuracy REAL CHECK(verticalAccuracy IS NULL OR verticalAccuracy>=0);
