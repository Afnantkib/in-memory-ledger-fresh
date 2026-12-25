package ledger;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ProjectSetupTest {

    @Test
    void runsOnJava21() {
        // The assignment requires Java 21. Fail if the suite is run on another JDK.
        assertEquals(21, Runtime.version().feature());
    }

    @Test
    void snakeYamlIsOnTheClasspath() {
        // movement-codes.yml is loaded with SnakeYAML at startup, so the dependency must resolve.
        Yaml yaml = new Yaml();
        assertNotNull(yaml);
    }
}
