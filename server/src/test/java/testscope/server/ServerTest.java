package testscope.server;

import static org.assertj.core.api.Assertions.assertThat;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Uses the whole server with a real PostgreSQL. */
@SpringBootTest(properties = "testscope.token=secret")
@AutoConfigureMockMvc
class ServerTest {
    @TestConfiguration
    static class Database {
        @Bean(destroyMethod = "close")
        EmbeddedPostgres postgres() throws IOException {
            return EmbeddedPostgres.start();
        }

        @Bean
        DataSource dataSource(EmbeddedPostgres postgres) {
            return postgres.getPostgresDatabase();
        }
    }

    @Autowired MockMvcTester http;
    @Autowired JdbcClient db;

    @BeforeEach
    void clear() {
        db.sql("truncate run cascade").update();
    }

    @Test
    void anUploadedRunCanBeReadBack() {
        assertThat(upload(run("c1", "SELECT", 60, "", test("PayTest", true, "FAILED"), test("LoginTest", false, "SKIPPED")))).hasStatus(201);

        assertThat(get("/api/projects")).bodyJson().extractingPath("$[0].name").isEqualTo("shop/web");
        long id = db.sql("select id from run").query(Long.class).single();
        var page = assertThat(get("/api/runs/" + id)).hasStatusOk().bodyJson();
        page.extractingPath("$.run.selected").isEqualTo(1);
        page.extractingPath("$.run.total").isEqualTo(2);
        page.extractingPath("$.run.startedAt").isEqualTo("2026-12-27T10:00:00Z");
        page.extractingPath("$.changes[0].name").isEqualTo("shop.Pay");
        page.extractingPath("$.tests[0].name").isEqualTo("PayTest"); // failures come first
        page.extractingPath("$.tests[0].path[1]").isEqualTo("shop.Pay");
    }

    @Test
    void theSummaryLeadsWithMissedFailuresAndMeasuredTimes() {
        upload(run("c1", "SHADOW", 300, "", test("PayTest", true, "PASSED"), test("LoginTest", false, "FAILED")));
        upload(run("c2", "SELECT", 320, "\"pom.xml changed\"", test("PayTest", true, "PASSED"), test("LoginTest", true, "PASSED")));
        upload(run("c3", "SELECT", 50, "", test("PayTest", true, "PASSED"), test("LoginTest", false, "SKIPPED")));

        var summary = assertThat(get("/api/project?name=shop/web")).hasStatusOk().bodyJson();
        summary.extractingPath("$.summary.missedFailures").isEqualTo(1);
        summary.extractingPath("$.summary.shadowRuns").isEqualTo(1);
        summary.extractingPath("$.summary.fullSeconds").isEqualTo(310.0);
        summary.extractingPath("$.summary.selectedSeconds").isEqualTo(50.0);
        summary.extractingPath("$.runs.length()").isEqualTo(3);
    }

    @Test
    void aTestIsFlakyIfItBothPassedAndFailedOnOneCommit() {
        upload(run("c1", "SELECT", 1, "", test("PayTest", true, "FAILED"), test("LoginTest", true, "FAILED")));
        upload(run("c1", "SELECT", 1, "", test("PayTest", true, "PASSED"), test("LoginTest", false, "SKIPPED")));
        upload(run("c2", "SELECT", 1, "", test("LoginTest", true, "PASSED"))); // another commit may have fixed it

        var flaky = assertThat(get("/api/project?name=shop/web")).bodyJson();
        flaky.extractingPath("$.flakyTests.length()").isEqualTo(1);
        flaky.extractingPath("$.flakyTests[0].name").isEqualTo("PayTest");
    }

    @Test
    void uploadsNeedTheToken() {
        String body = run("c1", "SELECT", 1, "", test("PayTest", true, "PASSED"));
        assertThat(http.post().uri("/api/runs").contentType(MediaType.APPLICATION_JSON).content(body)).hasStatus(401);
        assertThat(http.post().uri("/api/runs").header("Authorization", "Bearer wrong").contentType(MediaType.APPLICATION_JSON).content(body)).hasStatus(401);
        assertThat(db.sql("select count(*) from run").query(Long.class).single()).isZero();
    }

    @Test
    void anIncompleteRunIsRefused() {
        assertThat(upload("{\"project\":\"shop/web\"}")).hasStatus(400);
        assertThat(upload(run("c1", "OTHER", 1, "", test("PayTest", true, "PASSED")))).hasStatus(400);
    }

    @Test
    void unknownPagesAreNotFound() {
        assertThat(get("/api/runs/999")).hasStatus(404);
        assertThat(get("/api/project?name=nothing")).hasStatus(404);
    }

    private MvcTestResult get(String uri) {
        return http.get().uri(uri).exchange();
    }

    private MvcTestResult upload(String body) {
        return http.post().uri("/api/runs").header("Authorization", "Bearer secret").contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private static String run(String commit, String mode, int seconds, String everything, String... tests) {
        return """
                {"project":"shop/web","commit":"%s","branch":"main","title":"Change","startedAt":"2026-12-27T10:00:00Z","mode":"%s",
                 "seconds":%d,"runEverything":[%s],"changes":{"shop.Pay":"changed"},"tests":[%s]}"""
                .formatted(commit, mode, seconds, everything, String.join(",", tests));
    }

    private static String test(String name, boolean selected, String outcome) {
        return """
                {"name":"%s","selected":%b,"reason":"uses Pay","path":["%s","shop.Pay"],"outcome":"%s","seconds":0.5}"""
                .formatted(name, selected, name, outcome);
    }
}
