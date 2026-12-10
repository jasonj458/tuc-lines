package gr.tuc.tuclines.integration;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Ελέγχει τον κανόνα του F1: το jar του mock server επιτρέπεται μόνο στο
 * {@code gr.tuc.tuclines.integration}. Τα υπόλοιπα πακέτα βλέπουν μόνο τα
 * interfaces.
 */
class IntegrationIsolationTest {

    private static final String JAR_PACKAGE = "gr.tuc.plh302";

    @Test
    void onlyIntegrationPackageMayImportTheMockClient() throws IOException {
        Path root = Path.of("src", "main", "java");
        assertTrue(Files.isDirectory(root), "Δεν βρέθηκε ο φάκελος " + root);

        List<String> violations;
        try (Stream<Path> files = Files.walk(root)) {
            violations = files
                    .filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> !isIntegration(path))
                    .filter(IntegrationIsolationTest::importsMockClient)
                    .map(Path::toString)
                    .sorted()
                    .collect(Collectors.toList());
        }

        assertTrue(violations.isEmpty(),
                () -> "Το " + JAR_PACKAGE + " χρησιμοποιείται εκτός integration: " + violations);
    }

    private static boolean isIntegration(Path path) {
        return path.toString().replace('\\', '/').contains("/integration/");
    }

    private static boolean importsMockClient(Path path) {
        try {
            return Files.readString(path).contains("import " + JAR_PACKAGE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
