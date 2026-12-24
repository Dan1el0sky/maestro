package dev.bot.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** The mod's name and id. Both come from gradle.properties, so change them there. */
public final class Brand {
    public static final String ID;
    public static final String NAME;

    static {
        Properties properties = new Properties();
        try (InputStream in = Brand.class.getResourceAsStream("/brand.properties")) {
            properties.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("brand.properties is missing", e);
        }
        ID = properties.getProperty("id");
        NAME = properties.getProperty("name");
    }

    private Brand() {
    }
}
