CREATE TABLE fix_sessions(
 seq INTEGER PRIMARY KEY,
 trip TEXT NOT NULL REFERENCES trips(id) ON DELETE CASCADE,
 initial INTEGER NOT NULL,
 since INTEGER NOT NULL,
 firstMs INTEGER,
 durationMs INTEGER,
 tailMs INTEGER,
 outcome TEXT NOT NULL DEFAULT 'open' CHECK(outcome IN ('open','pause','save','interrupted'))
);
CREATE INDEX sessions_by_trip ON fix_sessions(trip,seq);
CREATE UNIQUE INDEX one_open_session ON fix_sessions(trip) WHERE outcome='open';
