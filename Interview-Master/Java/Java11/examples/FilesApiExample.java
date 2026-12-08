import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Stream;

/**
 * Java 11 java.nio.file.Files additions: readString, writeString.
 * The demo writes into the current working directory and deletes its file afterwards.
 *
 * Compile: javac --release 11 FilesApiExample.java
 * Run:     java FilesApiExample
 */
public class FilesApiExample {

    private static final Path DEMO_FILE = Paths.get("files-api-demo.txt");

    public static void main(String[] args) throws IOException {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    static void simpleExample() throws IOException {
        System.out.println("--- simpleExample ---");
        try {
            Files.writeString(DEMO_FILE, "hello from Java 11\n", StandardCharsets.UTF_8);
            System.out.print("readString: " + Files.readString(DEMO_FILE, StandardCharsets.UTF_8));
        } finally {
            Files.deleteIfExists(DEMO_FILE);
        }
    }

    static void intermediateExample() throws IOException {
        System.out.println("--- intermediateExample ---");
        try {
            Files.writeString(DEMO_FILE, "alpha\nbeta\ngamma\n");
            // Append mode via StandardOpenOption.
            Files.writeString(DEMO_FILE, "delta\n",
                    java.nio.file.StandardOpenOption.APPEND);
            try (Stream<String> lines = Files.lines(DEMO_FILE)) {
                System.out.println("lines: " + lines.count());
            }
            System.out.println("size bytes: " + Files.size(DEMO_FILE));
        } finally {
            Files.deleteIfExists(DEMO_FILE);
        }
    }

    static void productionExample() throws IOException {
        System.out.println("--- productionExample ---");
        try {
            // Atomic-ish update: write to a sibling file, then move it over the original.
            Path staging = Paths.get("files-api-demo.tmp");
            String content = "{\"version\":2}";
            Files.writeString(staging, content, StandardCharsets.UTF_8);
            Files.move(staging, DEMO_FILE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            System.out.println("config written: " + Files.readString(DEMO_FILE));
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            System.out.println("atomic move not supported on this file system: " + e.getMessage());
        } finally {
            Files.deleteIfExists(DEMO_FILE);
            Files.deleteIfExists(Paths.get("files-api-demo.tmp"));
        }
    }

    static void interviewExample() throws IOException {
        System.out.println("--- interviewExample ---");
        System.out.println("Q: readString vs readAllBytes?");
        System.out.println("A: readString decodes to String using a Charset; it is limited to 2 GB and loads the whole file.");
        System.out.println("Q: Does readString handle BOM? No, BOMs are not stripped.");
    }

    static void performanceExample() throws IOException {
        System.out.println("--- performanceExample ---");
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 10_000; i++) {
                sb.append("row-").append(i).append('\n');
            }
            long start = System.nanoTime();
            Files.writeString(DEMO_FILE, sb);
            String back = Files.readString(DEMO_FILE);
            long rowCount = back.lines().count();
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            System.out.println("wrote+read 10000 rows in ~" + elapsedMs + " ms (indicative), lines=" + rowCount);
        } finally {
            Files.deleteIfExists(DEMO_FILE);
        }
    }
}
