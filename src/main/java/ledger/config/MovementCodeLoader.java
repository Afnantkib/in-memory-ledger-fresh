package ledger.config;

import ledger.model.MovementCode;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;

/**
 * Loads movement-codes.yml once. Startup must stop if the file is wrong,
 * because every later balance depends on these directions.
 */
public final class MovementCodeLoader {

    private MovementCodeLoader() {
    }

    public static Map<MovementCode, MovementDirections> loadFromClasspath() {
        InputStream in = MovementCodeLoader.class.getClassLoader().getResourceAsStream("movement-codes.yml");
        if (in == null) {
            throw new IllegalStateException("movement-codes.yml is missing from the classpath");
        }
        return load(in);
    }

    public static Map<MovementCode, MovementDirections> load(InputStream in) {
        Yaml yaml = new Yaml();
        Object raw = yaml.load(in);
        if (!(raw instanceof Map<?, ?> root)) {
            throw new IllegalStateException("movement-codes.yml must be a map of codes");
        }

        Map<MovementCode, MovementDirections> loaded = new EnumMap<>(MovementCode.class);

        for (Map.Entry<?, ?> entry : root.entrySet()) {
            String name = String.valueOf(entry.getKey());
            MovementCode code;
            try {
                code = MovementCode.valueOf(name);
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("Unknown movement code: " + name);
            }
            if (!(entry.getValue() instanceof Map<?, ?> fields)) {
                throw new IllegalStateException("Movement code " + name + " must have ledger and hold fields");
            }
            int ledger = readDirection(name, fields, "ledger");
            int hold = readDirection(name, fields, "hold");
            loaded.put(code, new MovementDirections(ledger, hold));
        }

        for (MovementCode code : MovementCode.values()) {
            if (!loaded.containsKey(code)) {
                throw new IllegalStateException("Missing movement code: " + code);
            }
        }
        return loaded;
    }

    private static int readDirection(String code, Map<?, ?> fields, String field) {
        if (!fields.containsKey(field) || fields.get(field) == null) {
            throw new IllegalStateException("Movement code " + code + " is missing field " + field);
        }
        Object value = fields.get(field);
        int direction;
        if (value instanceof Integer number) {
            direction = number;
        } else {
            throw new IllegalStateException("Movement code " + code + " field " + field + " must be -1, 0 or 1");
        }
        if (direction != -1 && direction != 0 && direction != 1) {
            throw new IllegalStateException("Movement code " + code + " field " + field + " must be -1, 0 or 1");
        }
        return direction;
    }
}
