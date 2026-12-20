CREATE TEMP TABLE pickedTrips(id TEXT PRIMARY KEY);
CREATE TEMP TABLE localRoutes AS SELECT id,count,last FROM routes.trips WHERE count>0;
CREATE INDEX temp.localEnds ON localRoutes(last,count);
INSERT INTO pickedTrips SELECT id FROM main.trips a
 WHERE NOT EXISTS (SELECT 1 FROM routes.trips b WHERE a.id=b.id)
 AND NOT EXISTS (SELECT 1 FROM localRoutes b WHERE a.count=b.count AND a.last=b.last
 AND NOT EXISTS (SELECT 1 FROM main.points p LEFT JOIN routes.points q ON q.trip=b.id AND q.seq=p.seq
 WHERE p.trip=a.id AND (q.seq IS NULL OR p.t!=q.t OR p.lat!=q.lat OR p.lon!=q.lon)));
