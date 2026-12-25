# Ambiguities

## Event order

The original statement says events are replayed in the listed order. The event table lists E10 after E9, but E10 is booked on Day 5 and E9 on Day 6.

This ledger keeps three orders separate:
- ingestion order: the input list
- processing order: booked day, then input order inside that day
- accounting effect: value date

E10 therefore runs on Day 5. ACC-002 earns `0.004` on Day 5 and Day 6, total `0.008`. Strict listed-order replay would put E10 on Day 6 and interest would be `0.004`.

The brief does not say whether the same engine may replay twice. This ledger rejects a second `replay` on the same engine. A second pass would treat every official id as a duplicate and append six more daily reports.

## Fee look-back

A fee is due when that day's closing ledger is negative. E7 is booked on Day 5 but valued on Day 2, so Day 2 becomes negative after Day 2 has already been printed. Each evening the ledger rechecks Day 1 through today and charges any negative day not yet charged.

The original statement says the fee is booked with `value_date` equal to the day assessed. The later decisions say the fee's value date is the negative day. This ledger follows the later decision. The three official fees are booked on Day 5 and valued on Days 2, 4, and 5.

## Interest knowledge

Daily reports show each day as known that evening. Interest uses the value-dated balances known at the end of Day 6, after E9. Day 2 interest is therefore based on `225.00`, not the `250.00` printed on Day 2 evening.

## Auth-B

The brief says Auth-B is never settled in the window. It does not say whether Auth-B is approved. After E7, Day 5 available is negative, so Auth-B is declined. Auth-B is judged before that evening's fees. The decline does not depend on the fees.

## Unknown settlement

E6 is rejected and posts nothing. A later reversal of E6 is also rejected, because no debit was posted.

## Hold expiry day

A hold expires 7 days after approval. Auth-A approved on Day 2 expires on Day 9. The 6-day replay never reaches that day.

## E10 remainder

`10.000` split three ways cannot be three equal 3-decimal amounts. The first part takes the leftover `0.001`.

## Duplicate event ids

The brief says a duplicate event id is rejected and posts nothing. It does not say whether a retry should return the original result. This ledger treats a retry of a successful id as an error. A failed id can be sent again. The check lives in `LedgerService.post`, so a direct post cannot bypass it. Settlement and E10 may write more than one row for one id; those rows are one event, not duplicates.

## Ledger, hold, and available

The brief talks about ledger balance, holds, and available funds. It does not say whether available is stored.

This ledger stores ledger and hold. Available is calculated as ledger minus hold. An approved hold reduces available, not ledger.

Hold balances are rebuilt from hold status rows. The YAML hold column is loaded and checked, but it is not used to reconstruct holds. A declined AUTH still writes an AUTH ledger row with hold direction `1`, so summing YAML hold directions would count a declined authorization as a hold.

## Money storage

Two common approaches:
- Store `BigDecimal` at the currency scale, so BHD `10.008` is stored as `10.008`.
- Store integer minor units, so BHD `10.008` is stored as `10008`.

This ledger uses `BigDecimal`. The brief requires `BigDecimal`, never `double`, and amounts kept at AED 2 decimals and BHD 3 decimals.
