INSERT INTO routes.trips(id,state,started,updated,last,elapsed,meters,count,gaps,options)
 SELECT id,'saved',started,updated,last,elapsed,meters,count,gaps,options FROM main.trips WHERE id IN (SELECT id FROM pickedTrips);
INSERT INTO routes.points(trip,seq,lat,lon,t,v,a,h,cut,screenOff,saver,battery,plugged,temp,verticalAccuracy,bearing,turnProfile)
 SELECT trip,seq,lat,lon,t,v,a,h,cut,screenOff,saver,battery,plugged,temp,verticalAccuracy,bearing,turnProfile FROM main.points WHERE trip IN (SELECT id FROM pickedTrips);
INSERT INTO routes.fix_sessions(trip,initial,since,firstMs,durationMs,tailMs,outcome)
 SELECT trip,initial,since,firstMs,durationMs,tailMs,outcome FROM main.fix_sessions WHERE trip IN (SELECT id FROM pickedTrips) ORDER BY seq;
INSERT INTO ledger.orders(id,day,cents,meters,estimateCents,estimateMeters,meta)
 SELECT id,day,cents,meters,estimateCents,estimateMeters,meta FROM main.orders WHERE id IN (SELECT id FROM pickedOrders) ORDER BY rowid;
