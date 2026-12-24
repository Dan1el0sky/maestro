package dev.bot.client.task;

/** Something that takes many game ticks, such as walking somewhere or crafting. */
public abstract class Task {
    public enum Status {
        RUNNING, DONE, FAILED
    }

    private String problem = "";

    /** Called once per game tick (20 times a second) until it stops returning RUNNING. */
    public abstract Status tick();

    public abstract String describe();

    /** Puts things back the way they were when the task is interrupted. */
    public void cancel() {
        Actions.stopMoving();
    }

    public String problem() {
        return problem;
    }

    protected Status fail(String why) {
        problem = why;
        cancel();
        return Status.FAILED;
    }
}
