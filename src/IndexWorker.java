import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * IndexWorker is the JOB that one thread runs while building the search index.
 *
 * Concepts used:
 *  - Multithreading: implements Runnable, so a Thread can execute run().
 *  - File I/O: BufferedReader reads each file line by line (try-with-resources
 *    closes the file automatically, even if an error happens).
 *  - Regex: a pre-compiled Pattern splits each line into clean lowercase words.
 *  - Collections: ConcurrentHashMap is a thread-safe map, so many workers can
 *    write into the same shared index at the same time without corrupting it.
 *
 * The shared INVERTED INDEX has this shape:
 *      word  ->  ( fileName -> how many times the word appears in that file )
 *      "timeout" -> { "log_001.log" = 12, "log_044.log" = 3 }
 */
public class IndexWorker implements Runnable {

    // Matches ANY run of characters that is not a lowercase letter or digit.
    // Splitting a line on this pattern removes punctuation and separates words.
    // Compiled once (static final) because compiling a regex is expensive.
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");

    private final List<File> assignedFiles;
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Integer>> sharedInvertedIndex;
    private final ConcurrentHashMap<String, Integer> sharedDocumentWordCounts;

    /**
     * @param assignedFiles            the files THIS worker must index
     * @param sharedInvertedIndex      the index shared by all workers
     * @param sharedDocumentWordCounts total number of words in each file (needed for TF)
     */
    public IndexWorker(List<File> assignedFiles,
                       ConcurrentHashMap<String, ConcurrentHashMap<String, Integer>> sharedInvertedIndex,
                       ConcurrentHashMap<String, Integer> sharedDocumentWordCounts) {
        this.assignedFiles = assignedFiles;
        this.sharedInvertedIndex = sharedInvertedIndex;
        this.sharedDocumentWordCounts = sharedDocumentWordCounts;
    }

    /**
     * run() is called automatically when the thread starts.
     * It simply indexes every file assigned to this worker, one after another.
     */
    @Override
    public void run() {
        for (File file : assignedFiles) {
            try {
                indexSingleFile(file);
            } catch (IOException exception) {
                // A broken or unreadable file must not crash the whole program.
                System.err.println("Skipping unreadable file " + file.getName()
                        + " (" + exception.getMessage() + ")");
            }
        }
    }

    /**
     * Reads ONE file, counts its words in a private (local) map first, and only
     * then merges the totals into the shared index.
     *
     * Why a local map first? Updating a shared map for every single word would
     * make threads constantly wait for each other. Counting locally and merging
     * once per distinct word is MUCH faster and still 100% thread-safe.
     */
    private void indexSingleFile(File file) throws IOException {
        String fileName = file.getName();
        Map<String, Integer> localWordCounts = new HashMap<>(); // private to this thread
        int totalWordsInFile = 0;

        // try-with-resources: reader.close() is called automatically at the end.
        try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                // Lowercase the line, then split it into words using the regex.
                String[] words = NON_ALPHANUMERIC.split(line.toLowerCase(Locale.ROOT));
                for (String word : words) {
                    if (word.isEmpty()) {
                        continue; // splitting can produce an empty first piece; ignore it
                    }
                    localWordCounts.merge(word, 1, Integer::sum); // count this word
                    totalWordsInFile++;
                }
            }
        }

        // Merge the local counts into the shared inverted index.
        for (Map.Entry<String, Integer> entry : localWordCounts.entrySet()) {
            // computeIfAbsent is ATOMIC: if two threads add the same new word at the
            // same moment, only one inner map is created and both threads use it.
            sharedInvertedIndex
                    .computeIfAbsent(entry.getKey(), newWord -> new ConcurrentHashMap<>())
                    .put(fileName, entry.getValue());
        }
        sharedDocumentWordCounts.put(fileName, totalWordsInFile);
    }
}