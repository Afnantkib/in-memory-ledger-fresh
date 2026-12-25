package ledger.model;

/**
 * Names of the movement codes. Directions live in movement-codes.yml, not here,
 * so a wrong YAML value can be caught at startup.
 */
public enum MovementCode {
    CREDIT,
    DEBIT,
    AUTH,
    SETTLE,
    HOLD_RELEASE,
    FEE,
    INTEREST,
    REVERSAL_DR,
    REVERSAL_CR
}
