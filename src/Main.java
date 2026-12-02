import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Scanner;

/**
 * Main is the ENTRY POINT of ChronosSearch. When you run the program it:
 *   1. Creates 100 sample .log / .txt files in the "data" folder (only if missing).
 *   2. Benchmarks 1-thread vs 4-thread indexing (with a warm-up and averaging).
 *   3. Starts an interactive search console that uses a Lambda filter.
 */
public class Main {

    private static final String DATA_FOLDER = "data";
    private static final int SAMPLE_FILE_COUNT = 100;       // 50 .log + 50 .txt
    private static final int LINES_PER_SAMPLE_FILE = 1500;
    private static final int BENCHMARK_ROUNDS = 3;
    private static final int MULTI_THREAD_COUNT = 4;
    private static final int MAX_RESULTS_TO_SHOW = 5;

    // ---- Word banks used to generate realistic sample data ----
    private static final String[] LOG_LEVELS = {"INFO", "INFO", "INFO", "DEBUG", "WARN", "ERROR"};
    private static final String[] SERVICES = {
            "auth-service", "payment-gateway", "database", "cache-server",
            "load-balancer", "scheduler", "notification-service", "api-gateway"};
    private static final String[] LOG_MESSAGES = {
            "connection timeout while contacting upstream server",
            "request completed successfully",
            "disk usage above threshold",
            "failed to acquire database lock",
            "memory usage high during garbage collection",
            "user login rejected because of invalid password",
            "network packet loss detected on primary link",
            "retrying failed request after short delay",
            "security certificate will expire soon",
            "cache miss rate increased unexpectedly",
            "thread pool exhausted and tasks are queued",
            "health check passed for all instances"};
    private static final String[] DOCUMENT_TOPICS = {
            "distributed systems", "machine learning models", "compiler design",
            "operating systems", "computer networks", "database indexing",
            "cloud computing", "applied cryptography", "graph algorithms", "software testing"};
    private static final String[] DOCUMENT_STATEMENTS = {
            "improve performance when they are carefully designed",
            "require reliable monitoring and clear documentation",
            "depend on efficient data structures",
            "reduce latency for very large workloads",
            "help engineers diagnose network timeout problems",
            "scale across many servers using parallel processing",
            "become easier to maintain with modular code"};
    // Each file gets 2 random "focus" words so TF-IDF ranking has something to rank.
    private static final String[] FOCUS_WORDS = {
            "kubernetes", "blockchain", "quantum", "firewall", "encryption", "throughput",
            "deadlock", "checkpoint", "failover", "latency", "bandwidth", "replication",
            "sharding", "heartbeat", "rollback", "semaphore", "bottleneck", "throttling"};

    public static void main(String[] args) {
        SearchEngine engine = new SearchEngine();

        try {
            System.out.println("=== ChronosSearch: Multi-Threaded Java Search Engine ===");

            createSampleDataIfMissing();

            runBenchmark(engine);

            runInteractiveSearch(engine);

        } catch (InvalidDirectoryException exception) {
            System.err.println("Directory problem: " + exception.getMessage());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt(); // good practice: keep the interrupt flag
            System.err.println("Program was interrupted: " + exception.getMessage());
        } catch (IOException exception) {
            System.err.println("File problem: " + exception.getMessage());
        }
    }

    /**
     * Creates the data folder and 100 sample files, but ONLY if no .txt/.log
     * files exist yet. This is why you never get a "File Not Found" error.
     */
    private static void createSampleDataIfMissing() throws IOException {
        File folder = new File(DATA_FOLDER);
        File[] existingFiles = folder.listFiles(
                (dir, name) -> name.endsWith(".txt") || name.endsWith(".log"));

        if (existingFiles != null && existingFiles.length > 0) {
            System.out.println("Found " + existingFiles.length + " existing files in '" + DATA_FOLDER + "'.");
            return;
        }

        System.out.println("No data found. Generating " + SAMPLE_FILE_COUNT + " sample files...");
        Files.createDirectories(Paths.get(DATA_FOLDER));
        Random random = new Random(2027L); // fixed seed => same files every time

        for (int fileNumber = 1; fileNumber <= SAMPLE_FILE_COUNT; fileNumber++) {
            boolean isLogFile = fileNumber % 2 == 1; // odd = .log, even = .txt
            String fileName = String.format(isLogFile ? "server_log_%03d.log" : "tech_notes_%03d.txt", fileNumber);
            Path filePath = Paths.get(DATA_FOLDER, fileName);

            // Pick two focus words that appear often in THIS file only.
            String focusOne = FOCUS_WORDS[random.nextInt(FOCUS_WORDS.length)];
            String focusTwo = FOCUS_WORDS[random.nextInt(FOCUS_WORDS.length)];

            try (BufferedWriter writer = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8)) {
                for (int lineNumber = 0; lineNumber < LINES_PER_SAMPLE_FILE; lineNumber++) {
                    String line = isLogFile
                            ? buildLogLine(random)
                            : buildDocumentLine(random);

                    // About 6% of lines mention a focus word.
                    if (random.nextInt(100) < 6) {
                        line = line + " " + (random.nextBoolean() ? focusOne : focusTwo);
                    }
                    writer.write(line);
                    writer.newLine();
                }
            }
        }
        System.out.println("Sample data created in the '" + DATA_FOLDER + "' folder.");
    }

    /** Builds one realistic server log line. */
    private static String buildLogLine(Random random) {
        return String.format("2026-12-01 %02d:%02d:%02d %s [%s] request %d on node %d: %s",
                random.nextInt(24), random.nextInt(60), random.nextInt(60),
                LOG_LEVELS[random.nextInt(LOG_LEVELS.length)],
                SERVICES[random.nextInt(SERVICES.length)],
                1000 + random.nextInt(9000), 1 + random.nextInt(12),
                LOG_MESSAGES[random.nextInt(LOG_MESSAGES.length)]);
    }

    /** Builds one sentence of technical prose for the .txt files. */
    private static String buildDocumentLine(Random random) {
        return "Modern " + DOCUMENT_TOPICS[random.nextInt(DOCUMENT_TOPICS.length)] + " "
                + DOCUMENT_STATEMENTS[random.nextInt(DOCUMENT_STATEMENTS.length)] + ".";
    }

    /**
     * Compares 1-thread and 4-thread indexing fairly:
     *  - one warm-up run (the JVM is slow on its very first run),
     *  - then several alternating rounds, averaged.
     */
    private static void runBenchmark(SearchEngine engine)
            throws InvalidDirectoryException, InterruptedException {

        System.out.println("Warming up the JVM...");
        engine.buildIndex(DATA_FOLDER, MULTI_THREAD_COUNT); // result ignored on purpose

        long singleThreadTotalMs = 0;
        long multiThreadTotalMs = 0;
        for (int round = 1; round <= BENCHMARK_ROUNDS; round++) {
            singleThreadTotalMs += engine.buildIndex(DATA_FOLDER, 1);
            multiThreadTotalMs += engine.buildIndex(DATA_FOLDER, MULTI_THREAD_COUNT);
        }

        long singleThreadAverageMs = singleThreadTotalMs / BENCHMARK_ROUNDS;
        long multiThreadAverageMs = multiThreadTotalMs / BENCHMARK_ROUNDS;
        // Math.max(..., 1) avoids dividing by zero on extremely fast machines.
        double speedup = (double) singleThreadAverageMs / Math.max(multiThreadAverageMs, 1);

        System.out.println("--------------------------------------------------------");
        System.out.println("CPU cores available        : " + Runtime.getRuntime().availableProcessors());
        System.out.println("Documents indexed          : " + engine.getTotalDocuments());
        System.out.println("Unique words indexed       : " + engine.getVocabularySize());
        System.out.println("1-Thread Indexing Time     : " + singleThreadAverageMs + " ms (avg of " + BENCHMARK_ROUNDS + " runs)");
        System.out.println(MULTI_THREAD_COUNT + "-Thread Indexing Time     : " + multiThreadAverageMs + " ms (avg of " + BENCHMARK_ROUNDS + " runs)");
        System.out.printf("Speedup                    : %.2fx%n", speedup);
        System.out.println("--------------------------------------------------------");
    }

    /**
     * Interactive console. Type words to search, "min N" to set a minimum match
     * count (applied through a LAMBDA filter), or "exit" to quit.
     */
    private static void runInteractiveSearch(SearchEngine engine) {
        int minimumMatches = 1;

        // try-with-resources closes the Scanner automatically.
        try (Scanner scanner = new Scanner(System.in)) {
            System.out.println("Commands: type words to search | 'min 20' = only files with 20+ matches | 'exit' = quit");
            System.out.println("Try: network timeout   or   kubernetes   or   database lock");

            while (true) {
                System.out.print("\nSearch> ");
                if (!scanner.hasNextLine()) {
                    break; // input ended (for example Ctrl+Z / Ctrl+D)
                }
                String input = scanner.nextLine().trim();

                if (input.equalsIgnoreCase("exit")) {
                    break;
                }
                if (input.isEmpty()) {
                    continue;
                }
                if (input.toLowerCase(Locale.ROOT).startsWith("min ")) {
                    try {
                        minimumMatches = Integer.parseInt(input.substring(4).trim());
                        System.out.println("Minimum matches per file is now " + minimumMatches);
                    } catch (NumberFormatException exception) {
                        System.out.println("Please type a whole number, for example: min 20");
                    }
                    continue;
                }

                // A lambda can only use variables that never change, so copy the value.
                final int threshold = minimumMatches;
                ResultFilter enoughMatches = result -> result.getTotalMatchCount() >= threshold;

                long searchStart = System.nanoTime();
                List<SearchResult> results = engine.search(input, enoughMatches);
                double searchMicros = (System.nanoTime() - searchStart) / 1000.0;

                if (results.isEmpty()) {
                    System.out.println("No matching documents found.");
                } else {
                    System.out.printf("Found %d matching files in %.0f microseconds. Top %d:%n",
                            results.size(), searchMicros, Math.min(MAX_RESULTS_TO_SHOW, results.size()));
                    for (int i = 0; i < Math.min(MAX_RESULTS_TO_SHOW, results.size()); i++) {
                        System.out.println((i + 1) + ". " + results.get(i));
                    }
                }
            }
        }
        System.out.println("Goodbye!");
    }
}