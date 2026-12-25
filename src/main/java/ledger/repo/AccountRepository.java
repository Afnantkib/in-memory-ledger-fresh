package ledger.repo;

import ledger.model.Account;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AccountRepository {

    private final Map<String, Account> accounts = new LinkedHashMap<>();

    public synchronized void append(Account account) {
        if (accounts.containsKey(account.id())) {
            throw new IllegalArgumentException("Account already exists: " + account.id());
        }
        accounts.put(account.id(), account);
    }

    public synchronized Account find(String accountId) {
        return accounts.get(accountId);
    }

    public synchronized List<Account> all() {
        return new ArrayList<>(accounts.values());
    }
}
