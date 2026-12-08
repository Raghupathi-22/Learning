// Java 26 - JEP 504: Remove the Applet API (Final in JDK 26)
// Compile: javac --release 26 Jep504_RemoveAppletApi.java
// Run:     java Jep504_RemoveAppletApi
//
// Applet classes cannot be referenced at compile time on JDK 26, so this example
// loads them reflectively by name to demonstrate the removal.
// NOTE: Not compiled or executed against JDK 26 in this repo.

public class Jep504_RemoveAppletApi {

    static boolean isAppletApiPresent() {
        try {
            Class.forName("java.applet.Applet");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    static void simpleExample() {
        System.out.println("== simpleExample ==");
        System.out.println("java.applet.Applet present: " + isAppletApiPresent());
    }

    static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        // Migration check: pick a modern replacement path at runtime if the legacy API is absent.
        String ui = isAppletApiPresent() ? "legacy applet (not expected on 26)" : "Swing/JavaFX or web UI";
        System.out.println("UI strategy: " + ui);
    }

    static void productionExample() {
        System.out.println("== productionExample ==");
        // Real migration: run `jdeps -s app.jar` and grep for java.applet / JApplet before upgrading.
        System.out.println("Use jdeps to find java.applet references; refactor before moving to JDK 26.");
    }

    static void interviewExample() {
        System.out.println("== interviewExample ==");
        // Q: What happens if code references java.applet directly on JDK 26?
        // A: It fails to compile (package missing). Reflection fails with ClassNotFoundException.
        try {
            Class.forName("javax.swing.JApplet");
            System.out.println("JApplet present");
        } catch (ClassNotFoundException e) {
            System.out.println("JApplet absent: " + e.getClass().getSimpleName());
        }
    }

    static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Removal has no runtime performance effect; the check itself is only for diagnostics.
        long start = System.nanoTime();
        int hits = 0;
        for (int i = 0; i < 1_000; i++) {
            if (isAppletApiPresent()) hits++;
        }
        System.out.println("hits=" + hits + " elapsedMs=" + (System.nanoTime() - start) / 1_000_000);
    }

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }
}
