ALTER TABLE orders RENAME TO orders_v1;
DROP INDEX orders_day;
CREATE TABLE orders (
    id TEXT PRIMARY KEY NOT NULL,
    day TEXT NOT NULL CHECK(length(day)=10),
    cents INTEGER CHECK(cents IS NULL OR (typeof(cents)='integer' AND cents BETWEEN 0 AND 99999999)),
    meters INTEGER CHECK(meters IS NULL OR (typeof(meters)='integer' AND meters BETWEEN 0 AND 99999999)),
    estimateCents INTEGER CHECK(estimateCents IS NULL OR (typeof(estimateCents)='integer' AND estimateCents BETWEEN 0 AND 99999999)),
    estimateMeters INTEGER CHECK(estimateMeters IS NULL OR (typeof(estimateMeters)='integer' AND estimateMeters BETWEEN 0 AND 99999999)),
    meta TEXT,
    CHECK(coalesce(cents,meters,estimateCents,estimateMeters) IS NOT NULL)
);
INSERT INTO orders(id,day,cents,meters) SELECT id,day,cents,meters FROM orders_v1 ORDER BY rowid;
DROP TABLE orders_v1;
CREATE INDEX orders_day ON orders(day);
