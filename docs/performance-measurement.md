# Measuring the structuring back-fill (for your README / CV)

Goal: a **measured** before/after number you can quote honestly. Run it on your own machine
and write down your own figures. Do not quote anyone else's.

## 1. Load a larger synthetic data set

The generator accepts at most 10,000 events per call, so loop. In PowerShell (app running):

```powershell
1..30 | ForEach-Object { Invoke-RestMethod -Method Post "http://localhost:8080/api/generator/run?events=10000" | Out-Null }
```

That gives about 300,000 transactions. Wait until the consumer has caught up (check the count
twice, a few seconds apart, until it stops growing):

```powershell
docker exec -it aml-postgres psql -U aml -d aml -c "select count(*) from transactions;"
```

## 2. Measure WITHOUT the partial index

```powershell
docker exec -it aml-postgres psql -U aml -d aml -c "drop index if exists idx_tx_structuring_band;"
docker exec -it aml-postgres psql -U aml -d aml -c "analyze transactions;"
```

Then run this query three times and note the "Execution Time" of the last two:

```powershell
docker exec -it aml-postgres psql -U aml -d aml -c "explain (analyze) select t.id, count(*) over w from transactions t where t.amount >= 9000 and t.amount < 10000 and t.booked_at >= now() - interval '8 days' window w as (partition by t.account_id, t.direction order by t.booked_at range between interval '24 hours' preceding and interval '24 hours' following);"
```

## 3. Measure WITH the partial index

```powershell
docker exec -it aml-postgres psql -U aml -d aml -c "create index idx_tx_structuring_band on transactions(account_id, direction, booked_at) where amount >= 9000 and amount < 10000;"
docker exec -it aml-postgres psql -U aml -d aml -c "analyze transactions;"
```

Run the same `explain (analyze)` query again, three times.

## 4. Write down

| | Rows in table | Execution time |
|---|---|---|
| Without index | | ms |
| With index | | ms |

Also note the plan type (`Seq Scan` vs `Index Scan` / `Bitmap Index Scan`) in each case.

## 5. How to put it on the CV

Only after you have your own numbers, for example:

> Optimised the nightly structuring re-scan with a PostgreSQL partial index, reducing query
> time from X ms to Y ms on N rows (measured with EXPLAIN ANALYZE).

## Sandbox check

While building this step the same index was tested on a throw-away PostgreSQL 16 with 1,000,000
generated rows. The scan went from roughly 100-150 ms to roughly 10 ms. That machine and data
are not yours, so use it only as a sign of what to expect, and do not quote it.
