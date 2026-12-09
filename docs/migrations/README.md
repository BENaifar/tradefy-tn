# Database migrations (MySQL 8 / MariaDB 10.4+)

## Which case are you in?

| Situation | What to do |
|---|---|
| **New, empty database** (recommended for a new team member) | Nothing. Start the backend: `spring.jpa.hibernate.ddl-auto=update` creates every table and the demo data/accounts are seeded automatically, in English. |
| **Existing Tradefy database** created before the integration | Back it up, then apply the missing scripts below, **in this order**. |
| **Production-like run** (`prod` profile, `ddl-auto=validate`) | The schema must already be complete: apply every missing script before starting. |

> Never run these scripts on a shared or personal main database without its owner's agreement.
> Always take a backup first:
> `mysqldump -u root -p <database> > backup_<database>_<date>.sql`

## Order

| # | Script | Module | Replayable? | Notes |
|---|---|---|---|---|
| 1 | `2026-11-learning-security-updates-mysql.sql` | Learning | **No** (plain `ALTER TABLE ADD COLUMN` / `CREATE TABLE`) | Only for databases created before November 2026. Skip it if `learning_enrollments.certified_at` already exists. |
| 2 | `2026-11-learning-practical-attempts-enrollment-mysql.sql` | Learning | **No** | Requires #1. Skip it if `learning_practical_exercise_attempts.enrollment_id` already exists. |
| 3 | `2026-12-trading-integration-mysql.sql` | Markets, Portfolio, Trading | Yes (`CREATE TABLE IF NOT EXISTS`) | Adds 17 tables (market data, portfolio, `trading_*`). Additive only. |
| 4 | `V2026_12_08__actuarial_module_mariadb.sql` | Actuarial | Yes (`CREATE TABLE IF NOT EXISTS`) | Adds 5 tables (`insurance_products`, `actuarial_simulations`, `insurance_portfolios`, `reserve_simulations`, `reserve_investments`) with foreign keys to `users`. Additive only. |
| 5 (optional) | `../learning-i18n-en-tradefy_it_demo.sql` | Learning content | Yes | Translates the **seeded** Learning content of an old French database into English. It targets the original seed ids: only use it on a copy of the original demo database. New databases are already seeded in English. |

## Check what is missing

```sql
-- 1 and 2 already applied?  (1 = yes)
SELECT COUNT(*) FROM information_schema.columns
 WHERE table_schema = DATABASE() AND table_name = 'learning_enrollments' AND column_name = 'certified_at';
SELECT COUNT(*) FROM information_schema.columns
 WHERE table_schema = DATABASE() AND table_name = 'learning_practical_exercise_attempts' AND column_name = 'enrollment_id';

-- 3 applied?  (6 = yes)
SELECT COUNT(*) FROM information_schema.tables
 WHERE table_schema = DATABASE() AND table_name LIKE 'trading\_%';

-- 4 applied?  (5 = yes)
SELECT COUNT(*) FROM information_schema.tables
 WHERE table_schema = DATABASE()
   AND table_name IN ('insurance_products','actuarial_simulations','insurance_portfolios','reserve_simulations','reserve_investments');
```

## Apply

```bash
mysql -u root -p <database> < docs/migrations/2026-12-trading-integration-mysql.sql
mysql -u root -p <database> < docs/migrations/V2026_12_08__actuarial_module_mariadb.sql
```

With XAMPP on Windows, `mysql` is `C:\xampp\mysql\bin\mysql.exe` (root has no password by default: drop `-p`).

Then validate the schema against the entities by starting the backend once with
`SPRING_JPA_HIBERNATE_DDL_AUTO=validate`: it refuses to start if a table or column is missing.
