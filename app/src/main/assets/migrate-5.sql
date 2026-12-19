ALTER TABLE points ADD COLUMN bearing REAL CHECK(bearing IS NULL OR (bearing>=0 AND bearing<360));
ALTER TABLE points ADD COLUMN turnProfile TEXT CHECK(turnProfile IS NULL OR length(turnProfile)<=14);
