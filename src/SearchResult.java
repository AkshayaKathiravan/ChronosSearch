/**
 * SearchResult is the DATA MODEL for one matching file in a search.
 *
 * Concepts used:
 *  - Encapsulation: fields are private and final (cannot change after creation);
 *    the outside world can only read them through getter methods.
 *  - Comparable<SearchResult>: lets Collections.sort() order results
 *    automatically from the BEST score to the WORST score.
 */
public class SearchResult implements Comparable<SearchResult> {

    private final String fileName;   // name of the matching file, e.g. "server_log_007.log"
    private final double relevanceScore; // TF-IDF score (higher = more relevant)
    private final int totalMatchCount;   // how many times the query words occur in this file

    /**
     * Constructor: builds one immutable search result.
     */
    public SearchResult(String fileName, double relevanceScore, int totalMatchCount) {
        this.fileName = fileName;
        this.relevanceScore = relevanceScore;
        this.totalMatchCount = totalMatchCount;
    }

    public String getFileName() {
        return fileName;
    }

    public double getRelevanceScore() {
        return relevanceScore;
    }

    public int getTotalMatchCount() {
        return totalMatchCount;
    }

    /**
     * Defines the NATURAL ORDER of results: higher score comes first.
     * If two files have exactly the same score, we order them by file name
     * so that the output is always stable and predictable.
     *
     * Rule: return a negative number if "this" should come BEFORE "other".
     */
    @Override
    public int compareTo(SearchResult other) {
        // Notice the order: other.score first, then this.score => DESCENDING order.
        int scoreComparison = Double.compare(other.relevanceScore, this.relevanceScore);
        if (scoreComparison != 0) {
            return scoreComparison;
        }
        return this.fileName.compareTo(other.fileName);
    }

    /**
     * Pretty one-line text used when we print a result to the console.
     */
    @Override
    public String toString() {
        return String.format("%-22s | Matches: %-6d | TF-IDF Score: %.5f",
                fileName, totalMatchCount, relevanceScore);
    }
}