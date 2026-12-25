package ledger.model;

public final class Account {

    private final String id;
    private final Currency currency;
    private final Money openingBalance;

    public Account(String id, Currency currency, Money openingBalance) {
        if (currency != openingBalance.currency()) {
            throw new IllegalArgumentException("Opening balance currency does not match account " + id);
        }
        this.id = id;
        this.currency = currency;
        this.openingBalance = openingBalance;
    }

    public String id() {
        return id;
    }

    public Currency currency() {
        return currency;
    }

    public Money openingBalance() {
        return openingBalance;
    }
}
