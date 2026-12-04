package com.yubi.bondengine.cli;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(args = {"--input=data/sample-bonds.csv", "--output-dir=target/cli-profile-test"})
@ActiveProfiles("cli")
class CliProfileTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private CliCommand command;

    @Test
    void cliProfileRunsTheBatchWithoutAWebServer() {
        assertThat(command.getExitCode()).isZero();
        assertThat(Files.exists(Path.of("target", "cli-profile-test", BatchFileRunner.CSV_RESULTS))).isTrue();
        assertThat(Files.exists(Path.of("target", "cli-profile-test", BatchFileRunner.JSON_RESULTS))).isTrue();
        assertThat(context.getClass().getSimpleName()).doesNotContain("Web");
    }
}
