package asmeta.asmeta_zeromq.registry;

import asmeta.asmeta_zeromq.parser.CompositionParser;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

public final class ChoreographyPlanCheck {
    private static void expect(String formula, String model, String... dependencies) {
        Set<String> actual = ChoreographyPlan.from(new CompositionParser().parse(formula))
                .dependencies().get(model).stream().map(Object::toString).collect(Collectors.toSet());
        Set<String> expected = Arrays.stream(dependencies).collect(Collectors.toSet());
        if (!actual.equals(expected)) throw new AssertionError(formula + " / " + model
                + ": expected " + expected + ", got " + actual);
    }

    public static void main(String[] args) {
        expect("A | B", "A", "__environment__@-0");
        expect("A | B", "B", "A@-0");
        expect("(A || B) | C", "C", "A@-0", "B@-0");
        expect("A <|> B", "A", "__environment__@-0", "B@-1");
        expect("A <|> B", "B", "__environment__@-0", "A@-0");
        expect("A <||> B", "A", "__environment__@-0", "B@-1");
        expect("A <||> B", "B", "__environment__@-0", "A@-1");
        expect("((A || B) <|> C) | D", "D", "A@-0", "B@-0", "C@-0");
        System.out.println("Choreography plan checks passed");
    }
}
