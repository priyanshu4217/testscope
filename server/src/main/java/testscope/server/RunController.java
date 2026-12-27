package testscope.server;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class RunController {
    record ProjectPage(RunStore.Summary summary, List<RunStore.Run> runs, List<RunStore.FlakyTest> flakyTests) {}

    record RunPage(RunStore.Run run, List<RunStore.Change> changes, List<RunStore.Test> tests) {}

    private final RunStore store;

    RunController(RunStore store) {
        this.store = store;
    }

    /** Needs the upload token, see {@link UploadToken}. */
    @PostMapping("/runs")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> upload(@Valid @RequestBody RunUpload run) {
        return Map.of("id", store.save(run));
    }

    @GetMapping("/projects")
    List<RunStore.Project> projects() {
        return store.projects();
    }

    /** The name is a parameter because GitHub project names contain a slash. */
    @GetMapping("/project")
    ProjectPage project(@RequestParam String name) {
        RunStore.Summary summary = store.summary(name);
        if (summary.runs() == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return new ProjectPage(summary, store.runs(name, 100), store.flakyTests(name));
    }

    @GetMapping("/runs/{id}")
    RunPage run(@PathVariable long id) {
        RunStore.Run run = store.run(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new RunPage(run, store.changes(id), store.tests(id));
    }
}
