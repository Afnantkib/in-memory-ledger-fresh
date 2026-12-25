# Rejected

## Criterion 2: E7 causes exactly one overdraft fee, on Day 2

Rejected. After E7, Day 2 is `-370.00` before fees. The Day 2 fee of `25.00` then makes Day 4 and Day 5 negative as well. The replay charges three fees, value dated Days 2, 4 and 5.

## Criterion 6: after E9, all balances and fees return to their pre-E7 values

Rejected. E9 puts back the `620.00` debit. The three fees stay, because there is no refund rule. Day 6 closes at `390.93`, not at the pre-E7 path.

## Criterion 7: the three BHD instalments must each be 3.334

Rejected. `3.334 * 3 = 10.002`, which is more than `10.000`. The split used here is `3.334`, `3.333`, `3.333`.

## Criterion 8: if rounded daily accruals do not sum to the capitalized total, discard the remainder

Rejected. Each day is rounded first, then the rounded values are added. ACC-001 interest is `0.93`. ACC-002 interest is `0.008`. Nothing is discarded.

## Rejecting unknown settlements

This core rejects E6 because Auth-Z was never approved. A real card network may still force the charge through. That force-post path is not in this code.

## Integer minor units

Storing BHD `10.008` as `10008` was not used. That approach is valid, but the brief asked for `BigDecimal` and for amounts stored at their own precision.
