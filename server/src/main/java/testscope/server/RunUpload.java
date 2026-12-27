package testscope.server;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** The report.json that "testscope run" writes. */
record RunUpload(
        @NotBlank @Size(max = 200) String project,
        @NotNull String commit,
        @NotNull String branch,
        @NotNull String title,
        @NotNull Instant startedAt,
        @NotNull Mode mode,
        @PositiveOrZero double seconds,
        @NotNull List<@NotNull String> runEverything,
        @NotNull Map<@NotBlank String, @NotNull String> changes,
        @NotEmpty List<@Valid @NotNull TestResult> tests) {

    enum Mode { SELECT, SHADOW }

    enum Outcome { PASSED, FAILED, SKIPPED }

    record TestResult(@NotBlank String name, boolean selected, @NotNull String reason, @NotNull List<@NotNull String> path,
                      @NotNull Outcome outcome, @PositiveOrZero double seconds) {

        boolean missed() {
            return !selected && outcome == Outcome.FAILED;
        }
    }
}
