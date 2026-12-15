package asmeta.asmeta_zeromq.registry;

import asmeta.asmeta_zeromq.parser.CompositionParser;
import java.util.List;

public final class StepInboxCheck {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        ChoreographyPlan plan = ChoreographyPlan.from(new CompositionParser().parse("(A || B) | C"));
        StepInbox inbox = new StepInbox(plan.dependencies().get("C"));
        inbox.receive("A", 2, "a2");
        inbox.receive("A", 1, "a1");
        check(!inbox.ready(), "join must wait for B");
        inbox.receive("B", 1, "b1");
        check(inbox.ready() && inbox.take().containsAll(List.of("a1", "b1")), "first step");
        inbox.end("A", 2);
        inbox.receive("B", 2, "b2");
        inbox.end("B", 2);
        check(!inbox.finished(), "last step must run before termination");
        check(inbox.take().containsAll(List.of("a2", "b2")), "second step");
        check(inbox.finished(), "both predecessors ended");

        StepInbox feedback = new StepInbox(ChoreographyPlan.from(
                new CompositionParser().parse("A <||> B")).dependencies().get("A"));
        feedback.receive(ChoreographyPlan.ENVIRONMENT, 1, "e1");
        check(feedback.ready(), "first step must not wait for nonexistent feedback");
        feedback.take();
        feedback.receive(ChoreographyPlan.ENVIRONMENT, 2, "e2");
        check(!feedback.ready(), "second step must wait for previous feedback");
        feedback.receive("B", 1, "b1");
        check(feedback.take().containsAll(List.of("e2", "b1")), "previous feedback");
        feedback.end(ChoreographyPlan.ENVIRONMENT, 2);
        check(feedback.finished(), "feedback edge must not create end-marker cycle");
        System.out.println("Step inbox checks passed");
    }
}
