package dev.bot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CameraAndSettingsTest {
    private final CameraFollow camera = new CameraFollow();
    private final List<CameraFollow.Point> route = new ArrayList<>(List.of(new CameraFollow.Point(0, 0)));
    private final List<Double> turns = new ArrayList<>();
    private final List<Integer> turnedAt = new ArrayList<>();

    /** Adds this many steps to the route, each one (dx, dz). */
    private void steps(int count, int dx, int dz) {
        for (int i = 0; i < count; i++) {
            CameraFollow.Point last = route.get(route.size() - 1);
            route.add(new CameraFollow.Point(last.x() + dx, last.z() + dz));
        }
    }

    private void walkTheRoute() {
        camera.route(route);
        for (int i = 0; i < route.size(); i++) {
            int position = i;
            camera.at(i).ifPresent(heading -> {
                turns.add(heading);
                turnedAt.add(position);
            });
        }
    }

    private void expectTurns(double... headings) {
        assertEquals(headings.length, turns.size(), turns.toString());
        for (int i = 0; i < headings.length; i++) {
            assertEquals(0, CameraFollow.difference(headings[i], turns.get(i)), 2, turns.toString());
        }
    }

    @Test
    void turnsOnceForAStraightLine() {
        steps(20, 1, 0);
        walkTheRoute();
        expectTurns(-90);
    }

    @Test
    void turnsExactlyAtACorner() {
        steps(10, 1, 0);
        steps(10, 0, 1);
        walkTheRoute();
        expectTurns(-90, 0);
        assertEquals(List.of(0, 10), turnedAt);
    }

    @Test
    void turnsWhenAStraightLineBecomesDiagonal() {
        steps(12, 1, 0);
        steps(8, 1, 1);
        walkTheRoute();
        expectTurns(-90, -45);
    }

    @Test
    void facesTheAverageOfAZigzag() {
        for (int i = 0; i < 8; i++) {
            steps(1, 1, 0);
            steps(1, 1, 1);
        }
        walkTheRoute();
        expectTurns(-90 + Math.toDegrees(Math.atan(0.5)));
    }

    @Test
    void ignoresAStepAroundSomething() {
        steps(10, 1, 0);
        steps(2, 0, 1);
        steps(10, 1, 0);
        walkTheRoute();
        expectTurns(-90);
    }

    @Test
    void aNewRouteTheSameWayDoesNotMoveTheView() {
        steps(20, 1, 0);
        walkTheRoute();
        camera.route(route.subList(7, route.size()));
        assertTrue(camera.at(0).isEmpty());
    }

    @Test
    void turnsAgainAfterBeingReset() {
        steps(20, 1, 0);
        walkTheRoute();
        camera.reset();
        assertEquals(-90, camera.at(5).getAsDouble(), 0.01);
    }

    @Test
    void doesNothingForAClimbStraightUp() {
        steps(5, 0, 0);
        walkTheRoute();
        assertTrue(turns.isEmpty());
    }

    @Test
    void settingsAreSavedAndDefaultToFollow(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("sub/settings.properties");
        Settings settings = new Settings(file);
        assertEquals("follow", settings.get("camera"));
        assertEquals("always", settings.get("grab"));
        assertTrue(settings.set("camera", "blocks"));
        assertTrue(settings.set("camera", "free"));
        assertFalse(settings.set("camera", "sideways"));
        assertFalse(settings.set("nothing", "free"));
        assertEquals("free", new Settings(file).get("camera"));
    }

    @Test
    void settingsComplete() {
        assertEquals(List.of("camera", "grab", "throw"), Completion.complete("@settings ", List.of()).options());
        // listed alphabetically, as the game does
        assertEquals(List.of("blocks", "follow", "free"),
                Completion.complete("@settings camera ", List.of()).options());
        assertEquals(List.of("free"), Completion.complete("@settings camera fre", List.of()).options());
    }
}
