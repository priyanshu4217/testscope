package testscope.server;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import testscope.server.RunUpload.TestResult;

@Repository
class RunStore {
    record Run(long id, String project, String commit, String branch, String title, Instant startedAt, String mode,
               double seconds, List<String> runEverything, int total, int selected, int failed, int missed) {}

    record Change(String name, String change) {}

    record Test(String name, boolean selected, String reason, List<String> path, String outcome, double seconds) {}

    record Project(String name, int runs, Instant lastRunAt) {}

    /**
     * How well selection works for a project.
     *
     * @param shadowRuns        runs that could have found a missed failure
     * @param missedFailures    failures that TestScope would have skipped, over all shadow runs
     * @param fullSeconds       typical time of a run that ran everything, or null if there was none
     * @param selectedSeconds   typical time of a run that skipped tests, or null if there was none
     * @param fullRunShare      share of runs in which TestScope decided that everything had to run
     * @param skippedShare      average share of tests that TestScope left out, or would have
     */
    record Summary(int runs, int shadowRuns, int missedFailures, Double fullSeconds, Double selectedSeconds,
                   double fullRunShare, double skippedShare) {}

    /** A test that both passed and failed on the same commit. */
    record FlakyTest(String name, int commits, Instant lastSeenAt) {}

    private final JdbcClient db;
    private final JdbcTemplate batch;

    RunStore(JdbcClient db, JdbcTemplate batch) {
        this.db = db;
        this.batch = batch;
    }

    @Transactional
    long save(RunUpload run) {
        long id = db.sql("""
                        insert into run (project, commit_id, branch, title, started_at, mode, seconds, run_everything,
                                         total, selected, failed, missed)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) returning id""")
                .params(run.project(), run.commit(), run.branch(), run.title(),
                        run.startedAt().atOffset(java.time.ZoneOffset.UTC), run.mode().name(), run.seconds(),
                        run.runEverything().toArray(String[]::new), run.tests().size(), count(run, TestResult::selected),
                        count(run, t -> t.outcome() == RunUpload.Outcome.FAILED), count(run, TestResult::missed))
                .query(Long.class).single();
        batch.batchUpdate("insert into changed_class (run_id, name, change) values (?, ?, ?)",
                run.changes().entrySet().stream().map(c -> new Object[] {id, c.getKey(), c.getValue()}).toList());
        batch.batchUpdate("insert into test_result (run_id, name, selected, reason, path, outcome, seconds) values (?, ?, ?, ?, ?, ?, ?)",
                run.tests(), 500, (row, t) -> {
                    row.setLong(1, id);
                    row.setString(2, t.name());
                    row.setBoolean(3, t.selected());
                    row.setString(4, t.reason());
                    row.setArray(5, row.getConnection().createArrayOf("text", t.path().toArray()));
                    row.setString(6, t.outcome().name());
                    row.setDouble(7, t.seconds());
                });
        return id;
    }

    private static int count(RunUpload run, java.util.function.Predicate<TestResult> which) {
        return (int) run.tests().stream().filter(which).count();
    }

    List<Project> projects() {
        return db.sql("select project, count(*) runs, max(started_at) last from run group by project order by last desc")
                .query((r, n) -> new Project(r.getString("project"), r.getInt("runs"), time(r, "last"))).list();
    }

    List<Run> runs(String project, int limit) {
        return db.sql("select * from run where project = ? order by started_at desc, id desc limit ?")
                .params(project, limit).query(RunStore::run).list();
    }

    Optional<Run> run(long id) {
        return db.sql("select * from run where id = ?").param(id).query(RunStore::run).optional();
    }

    List<Change> changes(long runId) {
        return db.sql("select name, change from changed_class where run_id = ? order by name").param(runId)
                .query((r, n) -> new Change(r.getString("name"), r.getString("change"))).list();
    }

    /** Most interesting first: failures, then tests that ran, then skipped ones. */
    List<Test> tests(long runId) {
        return db.sql("""
                        select * from test_result where run_id = ?
                        order by outcome <> 'FAILED', not selected, seconds desc, name""").param(runId)
                .query((r, n) -> new Test(r.getString("name"), r.getBoolean("selected"), r.getString("reason"),
                        strings(r, "path"), r.getString("outcome"), r.getDouble("seconds"))).list();
    }

    Summary summary(String project) {
        return db.sql("""
                        select count(*) runs,
                               count(*) filter (where mode = 'SHADOW') shadow_runs,
                               coalesce(sum(missed), 0) missed,
                               percentile_cont(0.5) within group (order by seconds)
                                   filter (where mode = 'SHADOW' or cardinality(run_everything) > 0) full_seconds,
                               percentile_cont(0.5) within group (order by seconds)
                                   filter (where mode = 'SELECT' and cardinality(run_everything) = 0) selected_seconds,
                               coalesce(avg((cardinality(run_everything) > 0)::int), 0) full_run_share,
                               coalesce(avg(1 - selected::float / total), 0) skipped_share
                        from run where project = ?""").param(project)
                .query((r, n) -> new Summary(r.getInt("runs"), r.getInt("shadow_runs"), r.getInt("missed"),
                        r.getObject("full_seconds", Double.class), r.getObject("selected_seconds", Double.class),
                        r.getDouble("full_run_share"), r.getDouble("skipped_share"))).single();
    }

    List<FlakyTest> flakyTests(String project) {
        return db.sql("""
                        select name, count(*) commits, max(last) last from (
                            select t.name, r.commit_id, max(r.started_at) last
                            from test_result t join run r on r.id = t.run_id
                            where r.project = ? and r.commit_id <> '' and t.outcome <> 'SKIPPED'
                            group by t.name, r.commit_id having count(distinct t.outcome) > 1) mixed
                        group by name order by commits desc, last desc limit 50""").param(project)
                .query((r, n) -> new FlakyTest(r.getString("name"), r.getInt("commits"), time(r, "last"))).list();
    }

    private static Run run(ResultSet r, int row) throws SQLException {
        return new Run(r.getLong("id"), r.getString("project"), r.getString("commit_id"), r.getString("branch"),
                r.getString("title"), time(r, "started_at"), r.getString("mode"), r.getDouble("seconds"),
                strings(r, "run_everything"), r.getInt("total"), r.getInt("selected"), r.getInt("failed"), r.getInt("missed"));
    }

    private static Instant time(ResultSet r, String column) throws SQLException {
        return r.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static List<String> strings(ResultSet r, String column) throws SQLException {
        Array array = r.getArray(column);
        return List.of((String[]) array.getArray());
    }
}
