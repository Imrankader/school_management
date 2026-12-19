# Owner login: design

Date: 2026-12-19. Status: the user approved the pages and the approach in chat. Rules marked **(my call)** were
filled in by Claude and can be changed.

## 1. Intent

The user sells this application to schools. They want a separate login that shows how much each school uses the
app, what the server and database cost, what price to charge, and whether the business makes a profit. When there is
a loss it must say what to do about it. It must keep working when hosting moves from AWS to Oracle Cloud, with
Oracle's real prices.

**Goals:** one page that answers "am I making money?"; a fair price suggestion per school; costs that survive a
change of hosting company; advice with numbers.

**Non-goals:** online payment, GST invoices, PDF export (the user said not now), receipts for school fees, reading
bills out of AWS or Neon automatically, the Oracle migration itself.

**It has failed if:** a number looks exact but is a guess, an owner sees a student's personal data, a school admin
sees the profit, or tracking slows down or breaks the schools' own screens.

## 2. Approaches

| Approach | Trade-off | |
|---|---|---|
| New role and pages inside the same app | One deployment, reuses login and schools | **chosen by the user** |
| Pages inside Super Admin | Less work, but everyone who manages schools sees the profit | rejected |
| A separate application | Fully separate, but a second server to pay for and keep in step | rejected |

## 3. Who can do what

- New role `BUSINESS_OWNER`, with no school (`school_id` null). Home page `/business`.
- It can call `/api/business/**` and nothing else. No other role can call `/api/business/**`.
- Super Admin creates, suspends, reactivates and resets owner accounts on a new page, "Owner Accounts". Passwords
  have at least 8 characters. Accounts are suspended, not deleted.
- Every `/api/business` request re-reads the user, so a suspended owner is locked out at once.
- `POST /api/auth/register` accepts only `ADMIN`, `TEACHER` and `PARENT`. Owner, management and super admin accounts
  have their own routes.
- The owner sees school names, counts and sizes. Never names, phones, marks or fees of students, parents or staff.

## 4. Pages

```
 EduCore Business      | Overview                                   [ December 2026 v ]
 ----------------------|----------------------------------------------------------------
  Overview             |  [ Earned  ₹7,500 ] [ Cost ₹3,780 ] [ Profit ₹3,720 ] [ Need 3 schools
  Schools              |                                                          to break even ]
  Payments             |  Earned, cost and profit, last 12 months            (bar chart)
  Costs                |  What to do next
  Future               |   ! 2 schools have no agreed price ...              [Open Schools]
                       |  Where the money goes: Server 59% | Database 41%
                       |  This financial year (2026-27): earned, received, cost, profit
```

| Page | Content |
|---|---|
| Overview | Month picker; four cards; 12-month chart; advice list; cost by category; financial year (April to March) |
| Schools | One row per school: students, active users, requests, data size, agreed price, suggested price, cost share, profit, balance, status. "Set price" dialog. Note under the table about what the share means |
| Payments | Add a payment, list with school and date filter, balance per school, "Void" with a reason |
| Costs | Cost list, add and edit, "Enter real bill" per month, "Move to Oracle" dialog, Oracle price card with refresh, settings |
| Future | Profit at 10, 25 and 50 schools and one number the owner types, with the assumptions listed beside it |

Every estimate is labelled "estimate" and every entered bill "real bill". Empty states say what to enter first.
Phone width (375 px) must work: the menu opens from a button, tables scroll inside their box.

## 5. Data

All new tables are in the auth database, all names start with `business_`. Money is `NUMERIC(12,2)` in rupees unless
a `currency` column says otherwise.

| Table | Columns |
|---|---|
| `business_contracts` | school_id (PK), school_name, agreed_annual_price, setup_fee, start_date, end_date (null = open), note, updated_by, updated_at |
| `business_payments` | id, school_id, school_name, amount, type, paid_on, method, note, created_by, created_at, voided_at, void_reason |
| `business_costs` | id, name, category, provider, calc_mode, amount, currency, billing_cycle, start_date, end_date, covered_by_credits, oracle_ocpus, oracle_memory_gb, oracle_disk_gb, oracle_vpu, oracle_free_allowance, note |
| `business_cost_bills` | cost_id + month (PK, first day of month), amount, currency, note |
| `business_usage_daily` | school_id + usage_date (PK), requests, logins |
| `business_active_users` | month + school_id + user_id (PK) |
| `business_storage_daily` | school_id + snapshot_date (PK), data_bytes |
| `business_oracle_prices` | part_number (PK), label, unit_price, fetched_at |
| `business_settings` | setting_key (PK), setting_value |

Allowed values. Payment type: `SUBSCRIPTION, SETUP, TRAINING, MIGRATION, OTHER`. Cost category: `SERVER, DATABASE,
WEBSITE, DOMAIN, SUPPORT, OTHER`. calc_mode: `MANUAL, ORACLE`. billing_cycle: `MONTHLY, YEARLY, ONE_TIME`. Currency:
`INR, USD`.

School and contract names are copied into the row, so history stays readable after a school is deleted.
Payments are never deleted, only voided.

### Starting values

There is no price list. The first release had one (table `business_plans`, taken from a PDF); the user asked on
2026-12-20 for prices worked out from the real costs only. The old table may still exist and is not read.

Settings: `usd_inr_rate` 93, `target_margin_percent` 40, `oracle_free_ocpu_hours` 1500, `oracle_free_gb_hours` 9000,
`oracle_free_disk_gb` 200, `schools_per_server` 50 **(an assumption, not measured)**,
`support_cost_per_school_month` 0.

Oracle prices (INR, read from Oracle's list on 2026-12-19, used until the first refresh): `B93297` OCPU hour 0.9298;
`B93298` memory GB hour 0.13947; `B91961` disk GB month 2.37099; `B91962` disk performance unit 0.158066.

Costs and contracts start empty. The app must not invent them.

## 6. Calculation rules

"Today" and month borders use Asia/Kolkata. Work with 10 decimals and round to 2 (half up) only in results.

**R1 Yearly cost of a normal year.** Every regular cost still running on the last day of the month, as a full month
(R4, R5) × 12. ONE_TIME costs are left out. A cost that ended during the month is left out, so a move between two
servers is not counted twice. Students are counted with `is_active` true or null.

**R2 Earned in a month.** For each contract: `agreed_annual_price / 12 × active days / days in month`, plus `setup_fee`
in the month of `start_date`, plus payments of type TRAINING, MIGRATION or OTHER dated in that month and not voided.

**R3 Received in a month.** Every payment dated in that month that is not voided.

**R4 Cost in a month.** If a real bill exists for that cost and month, use it. Otherwise, from the active days of the
cost in that month: MONTHLY `amount × share`; YEARLY `amount / 12 × share`; ONE_TIME the whole amount in the month of
`start_date`; ORACLE by R5. USD is multiplied by `usd_inr_rate`. Costs covered by credits count in full, because
credits run out; the part they cover is shown separately.

**R5 Oracle.** `hours = active days × 24`. OCPU = `max(0, ocpus × hours − free OCPU hours) × price`. Memory likewise.
Disk = `max(0, disk − free disk) × (disk price + vpu × performance price) × share`. The free amounts are 0 when the
free allowance is switched off. The free amounts come from settings, not from the price list: the price list still
shows 3,000 / 18,000 hours, while Oracle's reduced free tier is 2 OCPU / 12 GB, and the lower one never hides a cost.
Two OCPU / 12 GB / 50 GB / 10 VPU: 31 days at full price 2,826.31; with the allowance 0.00.
Four OCPU / 24 GB / 250 GB with the allowance: 2,805.11. Only one Oracle cost at a time may use the allowance.

**R6 A school's share of the cost.** Only active schools that still exist. SERVER and WEBSITE by requests in the
month; DATABASE by data size; the rest equally. If a basis is zero for all, split by students; if that is zero too,
equally. The shares add up to the total to the paisa: give the rounding difference to the largest share. It is a
share, not a bill, and the page says so.

**R7 Profit.** `earned − cost`. Margin is `profit / earned × 100`, or empty when nothing was earned.

**R8 Break-even.** `ceil(R1 / average yearly price)`. The average is over current contracts. When there are none it is
over the suggested prices (R9) of the active schools, and empty when those are unknown too.

**R9 Suggested price.** `(R1 × students / students of all active schools + support_cost_per_school_month × 12) /
(1 − target margin / 100)`, rounded up to the next 500. Empty when no cost is entered or the school has no students.
It is split by students and not by the month's use (R6), because use jumps about: early in a month one busy school
would be asked to pay for everyone. The price goes down when more schools share the costs.

**R10 Balance.** `setup_fee + agreed_annual_price × years started − SUBSCRIPTION and SETUP payments not voided`.
Years started is 0 before `start_date`, otherwise 1 plus the full years up to today or `end_date`, whichever is first.
Yearly fees are due in advance.

**R11 School status.** `NO_PRICE` without a contract covering the month; otherwise `LOSS` if earned is below the
share, else `PROFIT`.

**R12 Future.** For N schools: income `N × average yearly price` (R8). Cost per year: recurring costs of this month
× 12, where SERVER and DATABASE costs are multiplied by `k = max(1, ceil(N / schools_per_server))` (an Oracle cost is
recalculated with k times the OCPU, memory and disk), plus `support_cost_per_school_month × 12 × N`.

## 7. Advice

Shown in this order, only when the condition is true. Amounts use Indian grouping.

| Code | When | Text |
|---|---|---|
| `NO_COSTS` | no cost is active in the month | "Enter your hosting costs first. Without them the profit shown here is not real." |
| `LOSS` | profit < 0 | "You are losing ₹{x} a month. {n} more schools at ₹{avg} a year would cover it." n = ceil(loss × 12 / average). ONE_TIME costs of the month are named and left out of n; if they are the whole loss, the text says the regular costs are covered |
| `NO_PRICE` | active schools without a contract | "{n} schools use the app without an agreed price. At the suggested price they would bring ₹{x} a year." The second sentence is left out when no price is known |
| `SCHOOL_LOSS` | one per school whose agreed yearly price is below its yearly cost (R9 before the margin) | "{school} pays ₹{a} a year but costs about ₹{b}. Ask for at least ₹{c} at renewal." c = R9 |
| `OVERDUE` | one per school with balance > 0 | "{school} still has to pay ₹{x}." |
| `RENEWAL` | one per school whose subscription ends within 30 days or has ended | "{school}: the subscription ends on {date}. Agree the renewal now." / "{school}: the subscription ended on {date}." |
| `ORACLE_SAVES` | recurring SERVER + DATABASE costs not on Oracle are above the full-price Oracle estimate for 2 / 12 / 50 | "Moving to Oracle would save about ₹{x} a month, even at full price." |
| `CREDITS` | credits cover a part of the cost | "₹{x} a month is paid by free credits now. You will have to pay it when they run out." |
| `BIG_COST` | one cost is over 60% of the total, and there are at least two costs | "{cost} is {p}% of your costs. Look there first when you want to save." |
| `OLD_DATA` | data of deleted schools exists | "{n} deleted schools still have data in the database ({size})." |

The advice never says a price was agreed or a saving is certain.

## 8. Measuring use

- **Requests:** a filter after the token check counts each `/api/**` request that carries a school. It only adds to a
  counter in memory. At most once every five minutes, on the back of a request, one background thread writes the
  counters to the database, and once more at shutdown. If writing fails the counts are kept and the request is not
  affected. A crash can lose up to five minutes of counting. There is no timer, so the database can still sleep.
- **Active users:** distinct users per school per month, written the same way.
- **Logins:** counted when a login succeeds.
- **Data size:** per database, every table that has `school_id`, adding up `pg_column_size` of each column per school.
  This does not read photos into memory. At most once a day when the owner opens a page, or on "Measure again".
  Tables without `school_id` and database overhead belong to nobody; the page shows the total database size beside it.
- Usage exists only from the day this is released. The pages show "Counting since {date}".

## 9. Oracle

- "Refresh prices" reads Oracle's public price list for the four parts, in INR, with a 10-second limit. A failure or a
  strange answer (missing part, price not above zero) keeps the old prices and tells the owner the date of the prices
  in use. Nothing about the user or the schools is sent.
- "Move to Oracle": pick the date, the server size and which costs end. In one transaction those costs end the day
  before and the Oracle cost starts. Old months keep their old figures.
- Nothing in the feature depends on AWS, Neon or Oracle being the host.

## 10. Errors

- Amounts must be above zero for payments and not negative elsewhere, at most 99,999,999.99. An end date may not be before
  the start date.
- Wrong input gives 400 with a sentence the page shows as it is. An unknown id gives 404.
- If one database cannot be measured, the page still opens, and says the size is incomplete.
- Contract, payment, void, cost, bill and settings changes are written to `audit_log`. Those rows have no school,
  so school admins do not see them.

## 11. Release notes

- Only additive tables, so the previous release still runs.
- The previous release cannot read a user with the new role, and one of its startup jobs reads all users. **Create the
  first owner account only after the new release is confirmed.** To go back to the old release later, the owner rows in
  `users` must be removed first, with the user's OK.
- The role constraint is rewritten at boot by the existing repair job.
