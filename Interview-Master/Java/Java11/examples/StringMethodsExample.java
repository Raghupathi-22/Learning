import java.util.List;
import java.util.stream.Collectors;

/**
 * JEP-less API additions in Java 11 (java.lang.String):
 * isBlank, strip, stripLeading, stripTrailing, lines, repeat.
 *
 * Compile: javac --release 11 StringMethodsExample.java
 * Run:     java StringMethodsExample
 */
public class StringMethodsExample {

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    static void simpleExample() {
        System.out.println("--- simpleExample ---");
        System.out.println("'   '.isBlank() = " + "   ".isBlank());
        System.out.println("'' .isEmpty() = " + "".isEmpty());
        System.out.println("'[" + "  hi  ".strip() + "]'");
        System.out.println("'ab'.repeat(3) = " + "ab".repeat(3));
    }

    static void intermediateExample() {
        System.out.println("--- intermediateExample ---");
        String text = "line one\nline two\r\nline three";
        List<String> lines = text.lines().collect(Collectors.toList());
        System.out.println("lines = " + lines);

        // strip() is Unicode-aware; trim() only removes chars <= U+0020.
        String ideographicSpace = "\u3000payload\u3000";
        System.out.println("trim()  -> [" + ideographicSpace.trim() + "] (unchanged)");
        System.out.println("strip() -> [" + ideographicSpace.strip() + "]");

        System.out.println("stripLeading  -> [" + "  x  ".stripLeading() + "]");
        System.out.println("stripTrailing -> [" + "  x  ".stripTrailing() + "]");
    }

    static void productionExample() {
        System.out.println("--- productionExample ---");
        // Parsing a CSV-like config block: skip blank and comment lines safely.
        String config = "# comment\n"
                + "host = db.internal\n"
                + "\n"
                + "port = 5432\n"
                + "   \n"
                + "user = svc_app\n";
        config.lines()
                .map(String::strip)
                .filter(line -> !line.isBlank())
                .filter(line -> !line.startsWith("#"))
                .forEach(line -> System.out.println("cfg: " + line));
    }

    static void interviewExample() {
        System.out.println("--- interviewExample ---");
        System.out.println("Q: Difference between trim() and strip()?");
        System.out.println("A: trim() uses <= U+0020; strip() uses Character.isWhitespace (Unicode-aware).");
        System.out.println("Q: Does lines() treat \\r\\n as one line break? " + ("a\r\nb".lines().count() == 2));
    }

    static void performanceExample() {
        System.out.println("--- performanceExample ---");
        // repeat() pre-sizes its buffer: faster and clearer than StringBuilder loops for padding.
        long start = System.nanoTime();
        String padded = "-".repeat(10_000);
        long elapsedUs = (System.nanoTime() - start) / 1_000;
        System.out.println("repeat(10000) length=" + padded.length() + " in ~" + elapsedUs + " us (indicative)");

        int sum = 0;
        for (int i = 0; i < 1_000; i++) {
            sum += "  x  ".strip().length();
        }
        System.out.println("strip loop checksum=" + sum);
    }
}
