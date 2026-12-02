# ChronosSearch
Multi-threaded document and log search engine in core Java (JDK 17, no external libraries).

- Inverted index built in parallel with worker threads and ConcurrentHashMap
- TF-IDF relevance ranking with lambda-based result filters
- Custom exception handling, regex text cleaning

## Benchmark (100 auto-generated files, 12 cores, avg of 3 runs after warm-up)
- 1 thread: 726 ms
- 4 threads: 252 ms (2.88x speedup)

## Run
javac -d out src\*.java
java -cp out Main