package org.asmeta.cbdcomposer.cli;

import static org.junit.Assert.*;
import java.io.FileNotFoundException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ComposerCLIMissingScriptTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void missingScriptFailsTheRun() {
        Path missing = folder.getRoot().toPath().resolve("missing.asmsh");
        try {
            new ComposerCLI(missing.toString(), true).runcomposition();
            fail("A run without its script must fail");
        } catch (UncheckedIOException failure) {
            assertTrue(failure.getMessage().contains(missing.toString()));
            assertTrue(failure.getCause() instanceof FileNotFoundException);
        }
    }
}
