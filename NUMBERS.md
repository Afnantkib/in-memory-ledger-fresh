# Numbers

These are the numbers this ledger will use. Half of a required value is not used unless the brief says so.

| Constant | Value | Why this value and not half |
| --- | --- | --- |
| AED precision | 2 decimals | AED is a 2-decimal currency. 1 decimal would drop fils. |
| BHD precision | 3 decimals | BHD is a 3-decimal currency. 2 decimals would drop the third place. |
| Money type | `BigDecimal` | Money must stay exact. `double` cannot store values like 0.10 cleanly. BHD `10.008` is stored as `10.008`, not as `10008` minor units. The brief asked for `BigDecimal` and currency precision. |
| Currency type | enum `AED`, `BHD` | An enum keeps the two currencies distinct. A string would allow a typo such as `AE D` or `BHDD`. |
| Rounding | HALF_UP | The brief asks for HALF_UP. HALF_EVEN would change midpoint cases such as 0.165 to 0.16. |
| ACC-001 opening | AED 0.00 | Given opening balance. |
| ACC-002 opening | BHD 0.000 | Given opening balance. |
| Overdraft fee | AED 25.00 | The brief sets 25.00. 12.50 would be a different rule. |
| Fee frequency | Once per account per day | The brief says at most once per account per day. |
| Fee value date | The negative day | Later decisions set this. The original statement used the assessment day. Using the assessment day would put all three fees on Day 5. |
| BHD overdraft fee | None | No BHD fee is defined, so none is charged. |
| Daily interest rate | 0.04% (`0.0004`) | The brief sets 0.04% per day. 0.02% would be a different rule. |
| Interest rounding | Each day, then sum | Daily accruals are rounded first. The Day 6 credit is that sum. |
| Interest posting | One credit on Day 6 | The brief asks for one credit at the end of Day 6. |
| Window | Day 1 to Day 6 | Given event window. A 3-day window would drop E7 to E10. |
| E10 instalments | 3 parts: 3.334, 3.333, 3.333 | E10 is paid in 3 parts. The first part takes the leftover 0.001 so the parts add to 10.000. |
| Hold expiry | 7 days after approval | Given constant. The 6-day replay never reaches it. |
| Hold expiry day | Approval day + 7 | Auth-A on Day 2 expires on Day 9. Day 8 would be only 6 days later. |
| Auth approval | Available stays >= 0 | The brief allows a hold only if available does not go below zero. |
| Available | Ledger minus hold | Available is calculated. It is not a third stored balance. |
| Movement directions | -1, 0, or 1 | YAML may only use these three values. Any other number stops startup. |
| Concurrency case 1 | Balance 100, 100 threads, 10 each | Given test. Exactly 10 holds can fit. |
| Concurrency case 2 | Same event id, 20 threads | Given test. The event must post once. |
| Concurrency case 3 | Settle and cancel race on one hold | Given test. Exactly one of settle or cancel wins. |
| Concurrency wait | 5 seconds | Test timeout so a stuck lock fails the test. |
| Java version | 21 | Required by the brief. |

Event order is not a money constant, but it changes the numbers: events run by booked day, and input order is kept inside a day. That is why E10 runs on Day 5, before E9 on Day 6, and ACC-002 earns interest on both days.
