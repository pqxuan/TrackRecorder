CREATE TABLE orders (
    id TEXT PRIMARY KEY NOT NULL,
    day TEXT NOT NULL CHECK(length(day)=10),
    cents INTEGER NOT NULL CHECK(typeof(cents)='integer' AND cents BETWEEN 0 AND 99999999),
    meters INTEGER NOT NULL CHECK(typeof(meters)='integer' AND meters BETWEEN 0 AND 99999999)
);
CREATE INDEX orders_day ON orders(day);
