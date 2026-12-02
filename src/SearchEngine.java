import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * SearchEngine is the BRAIN of the project. It does two jobs:
 *   1. buildIndex(): splits the files among worker threads and runs them in parallel.
 *   2. search():     scores every matching file with TF-IDF and returns a ranked list.
 *
 * TF-IDF in one paragraph (great for interviews):
 *   TF  (term frequency)          = how often the word appears in THIS file,
 *                                   divided by the file's total words.
 *   IDF (inverse doc. frequency)  = how RARE the word is across ALL files.
 *   score = TF * IDF, so a rare word that appears often in a file ranks that
 *   file high, while a very common word (like "the") adds almost nothing.
 */
public class SearchEngine {

    // Same regex idea as IndexWorker: anything that is not a-z or 0-9 is a separator.
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");

    // word -> (fileName -> count of that word in that file)
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, Integer>> invertedIndex =
            new ConcurrentHashMap<>();

    // fileName -> total number of words in that file (the TF denominator)
    private final ConcurrentHashMap<String, Integer> documentWordCounts = new ConcurrentHashMap<>();

    private int totalDocuments = 0; // number of files successfully indexed

    /**
     * Builds the index using the requested number of threads.
     *
     * @param directoryPath  folder that contains the .txt and .log files
     * @param numberOfThreads how many worker threads to use (1 = single-threaded)
     * @return time taken in MILLISECONDS (measured with System.nanoTime)
     * @throws InvalidDirectoryException if the folder is missing or has no usable files
     * @throws InterruptedException      if the thread is interrupted while waiting for workers
     */
    public long buildIndex(String directoryPath, int numberOfThreads)
            throws InvalidDirectoryException, InterruptedException {

        if (numberOfThreads < 1) {
            throw new IllegalArgumentException("numberOfThreads must be at least 1");
        }

        File directory = new File(directoryPath);
        if (!directory.exists() || !directory.isDirectory()) {
            throw new InvalidDirectoryException("Directory not found: " + directoryPath);
        }

        // A lambda used as a FilenameFilter: keep only .txt and .log files.
        File[] foundFiles = directory.listFiles(
                (folder, name) -> name.endsWith(".txt") || name.endsWith(".log"));
        if (foundFiles == null || foundFiles.length == 0) {
            throw new InvalidDirectoryException("No .txt or .log files found in: " + directoryPath);
        }
        Arrays.sort(foundFiles); // fixed order => same split every run

        // Start every build from an empty index (important for repeated benchmarks).
        invertedIndex.clear();
        documentWordCounts.clear();

        // Never create more threads than files.
        int workerCount = Math.min(numberOfThreads, foundFiles.length);

        // Deal the files out like playing cards: file 0 -> worker 0, file 1 -> worker 1, ...
        // This keeps every worker's workload nearly equal.
        List<List<File>> filesPerWorker = new ArrayList<>();
        for (int i = 0; i < workerCount; i++) {
            filesPerWorker.add(new ArrayList<>());
        }
        for (int i = 0; i < foundFiles.length; i++) {
            filesPerWorker.get(i % workerCount).add(foundFiles[i]);
        }

        long startTime = System.nanoTime(); // start the stopwatch

        List<Thread> workerThreads = new ArrayList<>();
        for (int i = 0; i < workerCount; i++) {
            IndexWorker job = new IndexWorker(filesPerWorker.get(i), invertedIndex, documentWordCounts);
            Thread thread = new Thread(job, "index-worker-" + i);
            workerThreads.add(thread);
            thread.start(); // begins running job.run() in parallel
        }

        // join() makes THIS thread wait until each worker has finished.
        for (Thread thread : workerThreads) {
            thread.join();
        }

        long endTime = System.nanoTime(); // stop the stopwatch

        totalDocuments = documentWordCounts.size();
        return (endTime - startTime) / 1_000_000; // nanoseconds -> milliseconds
    }

    /**
     * Searches the index for the words in the query and returns ranked results.
     *
     * @param query  the text the user typed, e.g. "network timeout"
     * @param filter an optional lambda filter (pass null to keep everything)
     * @return matching files sorted from highest TF-IDF score to lowest
     */
    public List<SearchResult> search(String query, ResultFilter filter) {
        Map<String, Double> scoreByFile = new HashMap<>();
        Map<String, Integer> matchCountByFile = new HashMap<>();

        // Clean the query exactly like the documents were cleaned.
        String[] queryWords = NON_ALPHANUMERIC.split(query.toLowerCase(Locale.ROOT));
        Set<String> alreadyProcessed = new HashSet<>(); // so "error error" does not count twice

        for (String word : queryWords) {
            if (word.isEmpty() || !alreadyProcessed.add(word)) {
                continue;
            }

            // postings = every file that contains this word, with its count.
            Map<String, Integer> postings = invertedIndex.get(word);
            if (postings == null) {
                continue; // word never appears in any file
            }

            // IDF: the fewer files contain the word, the bigger this number.
            // The "+ 1.0" keeps the value positive even if every file has the word.
            double inverseDocumentFrequency =
                    Math.log((double) totalDocuments / postings.size()) + 1.0;

            for (Map.Entry<String, Integer> posting : postings.entrySet()) {
                String fileName = posting.getKey();
                int countInFile = posting.getValue();
                int totalWordsInFile = documentWordCounts.getOrDefault(fileName, 1);

                double termFrequency = (double) countInFile / totalWordsInFile;
                double wordScore = termFrequency * inverseDocumentFrequency;

                // Add this word's score to the file's running total.
                scoreByFile.merge(fileName, wordScore, Double::sum);
                matchCountByFile.merge(fileName, countInFile, Integer::sum);
            }
        }

        // Turn the maps into SearchResult objects and apply the optional lambda filter.
        List<SearchResult> results = new ArrayList<>();
        for (Map.Entry<String, Double> entry : scoreByFile.entrySet()) {
            String fileName = entry.getKey();
            SearchResult result = new SearchResult(fileName, entry.getValue(), matchCountByFile.get(fileName));
            if (filter == null || filter.accepts(result)) {
                results.add(result);
            }
        }

        Collections.sort(results); // uses SearchResult.compareTo => best score first
        return results;
    }

    /** @return number of distinct words stored in the index */
    public int getVocabularySize() {
        return invertedIndex.size();
    }

    /** @return number of files that were successfully indexed */
    public int getTotalDocuments() {
        return totalDocuments;
    }
}