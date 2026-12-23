package es.boffmedia.teras.util;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The config template is filled by position, so a value added out of order lands under another key.
 * Each setting gets a value of its own here and must come back under its own name.
 */
class TerasConfigTemplateTest {

    @Test
    void everyValueLandsUnderItsOwnKey() throws Exception {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("home", "http://home.test/smartrotom");
        values.put("apiUrl", "http://api.test");
        values.put("apiToken", "api-token");
        values.put("requireHttps", true);
        values.put("httpEnabled", false);
        values.put("wigglypopTakeRoutes", true);
        values.put("httpBind", "10.0.0.7");
        values.put("httpPort", 4321);
        values.put("httpToken", "http-token");
        values.put("gobiernoAuctionCloser", false);

        Map<String, Object> before = new LinkedHashMap<>();
        try {
            for (Map.Entry<String, Object> entry : values.entrySet()) {
                Field field = field(entry.getKey());
                before.put(entry.getKey(), field.get(null));
                field.set(null, entry.getValue());
            }
            Map<String, Object> read = new Yaml().load(TerasConfig.renderTemplate());

            for (Map.Entry<String, Object> entry : values.entrySet()) {
                String key = entry.getKey().equals("apiUrl") ? "apiURL" : entry.getKey();
                assertEquals(entry.getValue(), read.get(key), key);
            }
            assertEquals(TerasConfig.sql().use(), ((Map<?, ?>) read.get("sql")).get("use"), "sql.use");
        } finally {
            for (Map.Entry<String, Object> entry : before.entrySet()) {
                field(entry.getKey()).set(null, entry.getValue());
            }
        }
    }

    private static Field field(String name) throws NoSuchFieldException {
        Field field = TerasConfig.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
