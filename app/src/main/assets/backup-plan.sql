CREATE TEMP TABLE pickedTrips(id TEXT PRIMARY KEY);
CREATE TEMP TABLE pickedOrders(id TEXT PRIMARY KEY);
CREATE TEMP TABLE similarOrders(id TEXT PRIMARY KEY);
CREATE TEMP TABLE localSignatures(day TEXT,cents INTEGER,meters INTEGER,PRIMARY KEY(day,cents,meters)) WITHOUT ROWID;
INSERT OR IGNORE INTO localSignatures SELECT day,cents,coalesce(meters,-1) FROM ledger.orders b WHERE cents IS NOT NULL AND NOT EXISTS (SELECT 1 FROM main.orders a WHERE a.id=b.id);
INSERT INTO similarOrders SELECT id FROM main.orders a WHERE NOT EXISTS (SELECT 1 FROM ledger.orders b WHERE b.id=a.id)
 AND EXISTS (SELECT 1 FROM localSignatures s WHERE a.day=s.day AND a.cents=s.cents AND coalesce(a.meters,-1)=s.meters);
INSERT INTO pickedOrders SELECT id FROM main.orders a WHERE NOT EXISTS (SELECT 1 FROM ledger.orders b WHERE b.id=a.id)
 AND NOT EXISTS (SELECT 1 FROM similarOrders s WHERE s.id=a.id);
CREATE TEMP TABLE localRoutes AS SELECT id,count,last FROM routes.trips WHERE count>0;
CREATE INDEX temp.localEnds ON localRoutes(last,count);
INSERT INTO pickedTrips SELECT id FROM main.trips a
 WHERE NOT EXISTS (SELECT 1 FROM routes.trips b WHERE a.id=b.id)
 AND NOT EXISTS (SELECT 1 FROM localRoutes b WHERE a.count=b.count AND a.last=b.last
 AND NOT EXISTS (SELECT 1 FROM main.points p LEFT JOIN routes.points q ON q.trip=b.id AND q.seq=p.seq
 WHERE p.trip=a.id AND (q.seq IS NULL OR p.t!=q.t OR p.lat!=q.lat OR p.lon!=q.lon)));
