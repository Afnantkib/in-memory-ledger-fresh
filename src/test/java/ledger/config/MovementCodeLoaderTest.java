package ledger.config;

import ledger.model.MovementCode;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MovementCodeLoaderTest {

    @Test
    void realFileHasADirectionForEveryCode() {
        Map<MovementCode, MovementDirections> codes = MovementCodeLoader.loadFromClasspath();

        assertDirection(codes, MovementCode.CREDIT, 1, 0);
        assertDirection(codes, MovementCode.DEBIT, -1, 0);
        assertDirection(codes, MovementCode.AUTH, 0, 1);
        assertDirection(codes, MovementCode.SETTLE, -1, 0);
        assertDirection(codes, MovementCode.HOLD_RELEASE, 0, -1);
        assertDirection(codes, MovementCode.FEE, -1, 0);
        assertDirection(codes, MovementCode.INTEREST, 1, 0);
        assertDirection(codes, MovementCode.REVERSAL_DR, -1, 0);
        assertDirection(codes, MovementCode.REVERSAL_CR, 1, 0);
        assertEquals(MovementCode.values().length, codes.size());
    }

    @Test
    void missingCodeStopsStartup() {
        String yaml = """
                CREDIT:
                  ledger: 1
                  hold: 0
                """;
        assertThrows(IllegalStateException.class, () -> load(yaml));
    }

    @Test
    void unknownCodeStopsStartup() {
        String yaml = validYaml() + """
                BONUS:
                  ledger: 1
                  hold: 0
                """;
        assertThrows(IllegalStateException.class, () -> load(yaml));
    }

    @Test
    void missingFieldStopsStartup() {
        String yaml = validYaml().replace("CREDIT:\n  ledger: 1\n  hold: 0\n", "CREDIT:\n  ledger: 1\n");
        assertThrows(IllegalStateException.class, () -> load(yaml));
    }

    @Test
    void invalidDirectionStopsStartup() {
        String yaml = validYaml().replace("CREDIT:\n  ledger: 1\n  hold: 0\n", "CREDIT:\n  ledger: 2\n  hold: 0\n");
        assertThrows(IllegalStateException.class, () -> load(yaml));
    }

    private static void assertDirection(
            Map<MovementCode, MovementDirections> codes, MovementCode code, int ledger, int hold) {
        assertEquals(ledger, codes.get(code).ledger(), code + " ledger");
        assertEquals(hold, codes.get(code).hold(), code + " hold");
    }

    private static Map<MovementCode, MovementDirections> load(String yaml) {
        return MovementCodeLoader.load(new ByteArrayInputStream(yaml.getBytes(StandardCharsets.UTF_8)));
    }

    private static String validYaml() {
        return """
                CREDIT:
                  ledger: 1
                  hold: 0
                DEBIT:
                  ledger: -1
                  hold: 0
                AUTH:
                  ledger: 0
                  hold: 1
                SETTLE:
                  ledger: -1
                  hold: 0
                HOLD_RELEASE:
                  ledger: 0
                  hold: -1
                FEE:
                  ledger: -1
                  hold: 0
                INTEREST:
                  ledger: 1
                  hold: 0
                REVERSAL_DR:
                  ledger: -1
                  hold: 0
                REVERSAL_CR:
                  ledger: 1
                  hold: 0
                """;
    }
}
