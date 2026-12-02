/**
 * ResultFilter is a FUNCTIONAL INTERFACE: an interface with exactly ONE
 * abstract method. Because of that, we can write it as a short LAMBDA
 * expression instead of creating a whole new class.
 *
 * Example lambdas that work with this interface:
 *     result -> result.getTotalMatchCount() >= 10
 *     result -> result.getRelevanceScore() > 0.01
 *     result -> result.getFileName().endsWith(".log")
 */
@FunctionalInterface
public interface ResultFilter {

    /**
     * The ONE abstract method. Return true to KEEP the result, false to drop it.
     */
    boolean accepts(SearchResult result);

    /**
     * A DEFAULT method (Java 8+): lets us combine two filters with AND.
     * Example: onlyLogs.and(manyMatches) keeps results that pass BOTH filters.
     * A default method does not break the "exactly one abstract method" rule.
     */
    default ResultFilter and(ResultFilter other) {
        // Returns a new lambda that calls this filter first, then the other one.
        return result -> this.accepts(result) && other.accepts(result);
    }
}