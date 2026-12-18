package fairgrader.core;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Compiles Java source maps into isolated temporary directories using the
 * system
 * JDK compiler and DiagnosticCollector, and supplies isolated ClassLoaders.
 */
public final class CompilerService {

    /**
     * Result of a single compilation attempt.
     */
    public static final class CompileOutcome {
        public final boolean success;
        public final Path buildDir;
        public final List<Diagnostic<? extends JavaFileObject>> errors;

        public CompileOutcome(
                boolean success,
                Path buildDir,
                List<Diagnostic<? extends JavaFileObject>> errors) {
            this.success = success;
            this.buildDir = buildDir;
            this.errors = errors;
        }

        /**
         * Formats compiler errors into concise single-line entries.
         *
         * @return readable multi-line error summary
         */
        public String formatErrors() {
            StringBuilder sb = new StringBuilder();
            for (Diagnostic<? extends JavaFileObject> d : errors) {
                String fileName = extractFileName(d.getSource());
                long line = d.getLineNumber();
                String msg = d.getMessage(Locale.ENGLISH);
                sb.append(fileName);
                if (line > 0) {
                    sb.append(":").append(line);
                }
                sb.append(": ").append(msg).append("\n");
            }
            return sb.toString();
        }
    }

    private CompilerService() {
    }

    /**
     * Writes the supplied source map to a temporary directory and compiles all
     * files together with UTF-8 encoding and English diagnostics.
     *
     * @param sources map from simple filename (e.g., "Origanum.java") to source
     *                text
     * @return CompileOutcome holding success flag, output directory, and errors
     * @throws IOException if temporary files cannot be written
     */
    public static CompileOutcome compileSources(Map<String, String> sources) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException(
                    "No Java compiler available. Run FairGrader with a JDK (not a JRE).");
        }

        Path tempRoot = Files.createTempDirectory("fairgrader_");
        Path srcDir = tempRoot.resolve("src");
        Path buildDir = tempRoot.resolve("bin");
        Files.createDirectories(srcDir);
        Files.createDirectories(buildDir);

        List<File> files = new ArrayList<>();
        for (Map.Entry<String, String> entry : sources.entrySet()) {
            Path file = srcDir.resolve(entry.getKey());
            Files.writeString(file, entry.getValue(), StandardCharsets.UTF_8);
            files.add(file.toFile());
        }

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        List<String> options = List.of("-encoding", "UTF-8", "-d", buildDir.toString(), "-Xlint:none");

        boolean success;
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(diagnostics, Locale.ENGLISH,
                StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units = fileManager.getJavaFileObjectsFromFiles(files);
            JavaCompiler.CompilationTask task = compiler.getTask(
                    null, fileManager, diagnostics, options, null, units);
            success = Boolean.TRUE.equals(task.call());
        }

        List<Diagnostic<? extends JavaFileObject>> errors = new ArrayList<>();
        for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
            if (d.getKind() == Diagnostic.Kind.ERROR) {
                errors.add(d);
            }
        }

        if (!success) {
            deleteRecursively(tempRoot);
            return new CompileOutcome(false, null, errors);
        }

        return new CompileOutcome(true, buildDir, errors);
    }

    /**
     * Extracts the simple filename from a compiler JavaFileObject.
     *
     * @param source diagnostic source object (may be null)
     * @return simple filename such as "Origanum.java", or "unknown"
     */
    public static String extractFileName(JavaFileObject source) {
        if (source == null) {
            return "unknown";
        }
        String name = source.getName();
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        return (slash >= 0) ? name.substring(slash + 1) : name;
    }

    /**
     * Creates an isolated URLClassLoader that loads classes strictly from buildDir
     * plus standard platform JDK classes, preventing collisions with FairGrader's
     * classpath.
     *
     * @param buildDir compiled output directory
     * @return isolated URLClassLoader
     * @throws IOException if the directory URL cannot be constructed
     */
    public static URLClassLoader createIsolatedLoader(Path buildDir) throws IOException {
        return new URLClassLoader(
                new URL[] { buildDir.toUri().toURL() },
                ClassLoader.getPlatformClassLoader());
    }

    /**
     * Deletes a temporary build directory (or its parent fairgrader_* root) safely.
     *
     * @param dir path to delete recursively
     */
    public static void cleanupBuildDir(Path dir) {
        if (dir == null) {
            return;
        }
        Path target = dir;
        Path parent = dir.getParent();
        if (parent != null && parent.getFileName() != null
                && parent.getFileName().toString().startsWith("fairgrader_")) {
            target = parent;
        }
        deleteRecursively(target);
    }

    private static void deleteRecursively(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(dir)) {
            stream.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort cleanup of temp files
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup
        }
    }
}
