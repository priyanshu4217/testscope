package testscope;

import java.util.List;
import testscope.Selection.Decision;

/** Turns decisions into words. */
final class Explainer {
    private final Recording recording;
    private final Selection selection;
    private final ReferencePath paths;

    Explainer(Recording recording, Selection selection, Snapshot now) {
        this.recording = recording;
        this.selection = selection;
        this.paths = new ReferencePath(now.classFiles());
    }

    /** Why a test runs, such as "uses PaymentService via CheckoutService, which changed". */
    String reason(String test) {
        Decision decision = selection.decisions().get(test);
        if (decision.reason() != null) return decision.reason();
        if (decision.changedUsed().isEmpty()) return "none of the classes it uses changed";
        String first = decision.changedUsed().contains(test) ? test : decision.changedUsed().get(0);
        List<String> path = path(test, first);
        String how = path.size() > 2 ? " via " + simple(path.get(path.size() - 2)) : "";
        int others = decision.changedUsed().size() - 1;
        String more = others > 0 ? ", and " + others + " more" : "";
        return (first.equals(test) ? "the test itself changed"
                : "uses " + simple(first) + how + ", which " + Selection.word(selection.changes().get(first))) + more;
    }

    /** How the test reaches the class, or an empty list if the code has no direct chain of references. */
    List<String> path(String test, String target) {
        return paths.find(test, target, recording.tests().get(test).classes());
    }

    static String simple(String className) {
        return className.substring(className.lastIndexOf('.') + 1);
    }
}
