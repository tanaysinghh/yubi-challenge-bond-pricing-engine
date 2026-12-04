package com.yubi.bondengine.cli;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;

import static org.assertj.core.api.Assertions.assertThat;

class CliFailureMessageTest {

    @Test
    void permissionDeniedNamesTheFileAndTheCause() {
        assertThat(CliCommand.failureMessage(new AccessDeniedException("out/results.csv")))
                .isEqualTo("Batch failed: cannot access out/results.csv (permission denied)");
    }

    @Test
    void otherFileSystemFailuresGiveTheirReasonOrType() {
        assertThat(CliCommand.failureMessage(new FileSystemException("out", null, "Read-only file system")))
                .isEqualTo("Batch failed: cannot access out (Read-only file system)");
        assertThat(CliCommand.failureMessage(new FileAlreadyExistsException("out")))
                .isEqualTo("Batch failed: cannot access out (FileAlreadyExistsException)");
    }

    @Test
    void otherFailuresKeepTheirMessage() {
        assertThat(CliCommand.failureMessage(new IOException("Unknown column 'foo'")))
                .isEqualTo("Batch failed: Unknown column 'foo'");
    }
}
