package ledger;

import ledger.service.ReplayEngine;

public final class ReplayRunner {

    public static void main(String[] args) {
        ReplayEngine engine = new ReplayEngine();
        engine.replay(ReplayEngine.officialStream());
        for (ReplayEngine.DayReport report : engine.reports()) {
            System.out.println("Day " + report.day());
            for (ReplayEngine.AccountDay account : report.accounts()) {
                System.out.println("  " + account.accountId()
                        + " closing ledger " + account.closingLedger()
                        + " holds " + account.holds()
                        + " available " + account.available());
            }
            System.out.println("  fees assessed today: " + report.fees());
            System.out.println("  fees still posted: " + report.feesStillPosted());
            System.out.println("  authorizations: " + report.authorizations());
            System.out.println("  errors: " + report.errors());
        }
    }
}
