package testscope;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.inject.Named;
import javax.inject.Singleton;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.execution.MojoExecutionEvent;
import org.apache.maven.execution.MojoExecutionListener;
import org.apache.maven.plugin.Mojo;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.project.MavenProject;

/**
 * Runs inside Maven for the "run" command. Just before a module's tests start, when its classes are compiled,
 * it decides which tests to skip. This saves a separate Maven run for compiling.
 *
 * If anything goes wrong here, the module's tests all run.
 */
@Named
@Singleton
public class SelectionExtension implements MojoExecutionListener {
    static final String ROOT = "TESTSCOPE_ROOT";
    static final String SHADOW = "TESTSCOPE_SHADOW";
    static final String ARGS = "TESTSCOPE_ARGS";

    private Map<String, String> files; // the same for every module, so only read once

    @Override
    public void beforeMojoExecution(MojoExecutionEvent event) throws MojoExecutionException {
        MojoExecution execution = event.getExecution();
        if (!execution.getArtifactId().equals("maven-surefire-plugin") || !execution.getGoal().equals("test")) return;
        Path root = Path.of(System.getenv(ROOT));
        RunLog log = new RunLog();
        String module = event.getProject().getArtifactId();
        try {
            module = Snapshot.slashes(root.relativize(folder(event.getProject())));
            select(root, module, event.getSession(), event.getProject(), event.getMojo(), log);
        } catch (Exception e) {
            log = new RunLog();
            log.runEverything.add("TestScope failed: " + e);
        }
        try {
            log.save(root, module);
        } catch (IOException e) {
            throw new MojoExecutionException("TestScope couldn't write its results", e);
        }
    }

    private synchronized void select(Path root, String module, MavenSession session, MavenProject project, Mojo surefire,
                                     RunLog log) throws Exception {
        Path recordingFile = Recording.fileIn(root);
        if (!Files.exists(recordingFile)) {
            log.runEverything.add("there is no recording yet");
            return;
        }
        // A module's tests can only use the module itself and those it depends on. Others may not be compiled yet.
        Set<Path> modules = new TreeSet<>(Set.of(folder(project)));
        for (MavenProject upstream : session.getProjectDependencyGraph().getUpstreamProjects(project, true)) {
            modules.add(folder(upstream));
        }
        if (files == null) files = Snapshot.files(root);
        Snapshot now = Snapshot.take(root, files, modules);
        List<String> names = modules.stream().map(m -> Snapshot.slashes(root.relativize(m))).toList();
        Recording recording = Recording.load(recordingFile).only(names);
        String environment = Maven.environment(System.getProperty("java.version"), System.getProperty("java.vendor"),
                System.getProperty("os.name"), System.getenv(ARGS));

        Selection selection = Selection.decide(recording, environment, now);
        Explainer explainer = new Explainer(recording, selection, now);
        log.runEverything.addAll(selection.runEverything());
        selection.changes().forEach((name, change) -> log.changes.put(name, Selection.word(change)));
        List<String> skip = new ArrayList<>();
        for (String test : selection.decisions().keySet()) {
            if (!module.equals(now.modules().get(test))) continue;
            boolean run = selection.runs(test);
            List<String> used = selection.decisions().get(test).changedUsed();
            List<String> path = run && !used.isEmpty() ? explainer.path(test, used.get(0)) : List.of();
            String reason = run && !selection.decisions().get(test).run() ? "every test ran" : explainer.reason(test);
            log.tests.put(test, new RunLog.Choice(run, reason, path));
            if (!run) skip.add(test);
        }

        if (!skip.isEmpty() && !Boolean.parseBoolean(System.getenv(SHADOW))) exclude(surefire, skip);
    }

    private static Path folder(MavenProject project) throws IOException {
        return project.getBasedir().toPath().toRealPath();
    }

    /** Adds to the project's own excludes. Surefire's classes aren't visible from here, so this uses reflection. */
    private static void exclude(Mojo surefire, List<String> tests) throws ReflectiveOperationException {
        Class<?> type = surefire.getClass();
        List<String> excludes = new ArrayList<>();
        if (type.getMethod("getExcludes").invoke(surefire) instanceof List<?> own) own.forEach(e -> excludes.add((String) e));
        boolean defaultRule = excludes.isEmpty() && type.getMethod("getExcludesFile").invoke(surefire) == null;
        excludes.addAll(SkipList.patterns(tests, defaultRule));
        type.getMethod("setExcludes", List.class).invoke(surefire, excludes);
    }

    @Override
    public void afterMojoExecutionSuccess(MojoExecutionEvent event) {}

    @Override
    public void afterExecutionFailure(MojoExecutionEvent event) {}
}
