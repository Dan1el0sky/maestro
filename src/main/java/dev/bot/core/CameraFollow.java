package dev.bot.core;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

/**
 * Decides when the camera should turn to face where the bot is walking. It reads the route the bot
 * is about to walk, cuts it into straight legs and turns once as each leg begins. So there is no
 * delay and no adjusting afterwards, and the mouse stays free in between.
 */
public final class CameraFollow {
    private static final double STRAIGHT = 0.8; // how far a leg's blocks may lie from a straight line
    private static final double OFF = 8;        // a new leg closer than this to the view is left alone
    private static final double SHORT = 2.5;    // shorter legs are just steps around something

    public record Point(double x, double z) {
    }

    /** Route positions from up to (but not including) to, walked on one heading. */
    private record Leg(int from, int to, double length, double heading) {
    }

    private List<Leg> legs = List.of();
    private Double facing;

    /** Call when the route changes. Positions straight above each other count as one. */
    public void route(List<Point> route) {
        List<Integer> kept = new ArrayList<>();
        for (int i = 0; i < route.size(); i++) {
            if (kept.isEmpty() || !route.get(i).equals(route.get(kept.get(kept.size() - 1)))) {
                kept.add(i);
            }
        }
        List<Leg> found = new ArrayList<>();
        if (kept.size() > 1) {
            split(route, kept, 0, kept.size() - 1, found);
        }
        legs = found;
    }

    /** Cuts at the block furthest from the straight line until every leg is straight enough. */
    private static void split(List<Point> route, List<Integer> kept, int first, int last, List<Leg> legs) {
        Point a = route.get(kept.get(first));
        Point b = route.get(kept.get(last));
        double length = Math.hypot(b.x - a.x, b.z - a.z);
        double furthest = 0;
        int corner = -1;
        for (int i = first + 1; i < last; i++) {
            Point p = route.get(kept.get(i));
            double away = length == 0 ? Math.hypot(p.x - a.x, p.z - a.z)
                    : Math.abs((b.x - a.x) * (p.z - a.z) - (b.z - a.z) * (p.x - a.x)) / length;
            if (away > furthest) {
                furthest = away;
                corner = i;
            }
        }
        if (furthest > STRAIGHT) {
            split(route, kept, first, corner, legs);
            split(route, kept, corner, last, legs);
        } else {
            legs.add(new Leg(kept.get(first), kept.get(last), length, heading(a, b)));
        }
    }

    /**
     * @param position how far along the route the bot is
     * @return the direction to turn to (in the game's degrees), if the camera should turn now
     */
    public OptionalDouble at(int position) {
        int now = -1;
        for (int i = 0; i < legs.size() && legs.get(i).from <= position; i++) {
            now = i;
        }
        if (now < 0) {
            return OptionalDouble.empty();
        }
        Leg leg = legs.get(now);
        if (leg.length < SHORT) {
            if (facing != null) {
                return OptionalDouble.empty();
            }
            // setting off with a step or two: face where the walk is really headed
            leg = legs.subList(now, legs.size()).stream().filter(l -> l.length >= SHORT).findFirst().orElse(leg);
        }
        if (facing != null && Math.abs(difference(facing, leg.heading)) <= OFF) {
            return OptionalDouble.empty();
        }
        facing = leg.heading;
        return OptionalDouble.of(leg.heading);
    }

    /** Forgets which way the view was turned, so that the next leg turns it again. */
    public void reset() {
        facing = null;
    }

    /** In the game 0 degrees faces +z and 90 faces -x. */
    private static double heading(Point from, Point to) {
        return Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - 90;
    }

    /** The shortest turn from one direction to another, between -180 and 180. */
    public static double difference(double from, double to) {
        double turn = (to - from) % 360;
        if (turn > 180) {
            turn -= 360;
        } else if (turn < -180) {
            turn += 360;
        }
        return turn;
    }
}
