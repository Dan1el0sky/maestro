package dev.bot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class WoodsTest {
    private static WorldView seeing(Map<String, Double> blocks) {
        return new WorldView() {
            @Override
            public OptionalDouble distanceTo(List<String> wanted) {
                return wanted.stream().filter(blocks::containsKey).mapToDouble(blocks::get).min();
            }

            @Override
            public boolean stationNearby(String item) {
                return false;
            }
        };
    }

    private static final WorldView SNOW = seeing(Map.of("spruce_log", 10.0, "birch_log", 40.0));

    @Test
    void offersTheSameThingInTheNearestWood() {
        for (String kind : List.of("boat", "chest_boat", "door", "sign", "hanging_sign", "planks", "log", "fence_gate")) {
            assertEquals(Optional.of("spruce_" + kind),
                    Woods.instead("acacia_" + kind, "acacia_log", SNOW, name -> true), kind);
        }
    }

    @Test
    void goesOnToTheNextWoodIfTheNearestWillNotDo() {
        assertEquals(Optional.of("birch_door"),
                Woods.instead("acacia_door", "acacia_log", SNOW, name -> !name.startsWith("spruce_")));
    }

    @Test
    void asksNothingWhenTheWoodIsThereOrTheItemIsNotNamedAfterIt() {
        assertEquals(Optional.empty(), Woods.instead("spruce_door", "spruce_log", SNOW, name -> true));
        assertEquals(Optional.empty(), Woods.instead("chest", "oak_log", SNOW, name -> true));
        assertEquals(Optional.empty(), Woods.instead("dark_oak_door", "oak_log", SNOW, name -> true));
        assertEquals(Optional.empty(), Woods.instead("acacia_door", "acacia_log", seeing(Map.of()), name -> true));
    }

    @Test
    void knowsTheNetherNamesThingsDifferently() {
        WorldView forest = seeing(Map.of("warped_stem", 5.0));
        assertEquals(Optional.of("warped_stem"), Woods.instead("oak_log", "oak_log", forest, name -> true));
        assertEquals(Optional.of("warped_hyphae"), Woods.instead("oak_wood", "oak_log", forest, name -> true));
        assertEquals(Optional.of("stripped_spruce_log"),
                Woods.instead("stripped_crimson_stem", "crimson_stem", SNOW, name -> true));
    }
}
