import javax.script.Bindings;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import javax.script.ScriptException;

/**
 * Java 8 Nashorn: a JavaScript engine embedded in the JDK, accessed through the javax.script API.
 * Deprecated in Java 11 (JEP 335) and removed in Java 15 (JEP 372).
 * This example degrades gracefully when no Nashorn engine is available.
 */
public class NashornExample {

    public static void main(String[] args) throws ScriptException {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    private static ScriptEngine nashornOrNull() {
        ScriptEngine engine = new ScriptEngineManager().getEngineByName("nashorn");
        if (engine == null) {
            System.out.println("Nashorn engine not available (removed in Java 15). Skipping script execution.");
        }
        return engine;
    }

    public static void simpleExample() throws ScriptException {
        System.out.println("== simpleExample ==");
        ScriptEngine engine = nashornOrNull();
        if (engine != null) {
            Object result = engine.eval("2 + 3 * 4");
            System.out.println("2 + 3 * 4 = " + result);
        }
    }

    public static void intermediateExample() throws ScriptException {
        System.out.println("== intermediateExample ==");
        ScriptEngine engine = nashornOrNull();
        if (engine != null) {
            engine.put("name", "Java");                          // expose a Java value to the script
            Object greeting = engine.eval("'Hello, ' + name + '!'");
            System.out.println(greeting);

            Bindings bindings = engine.createBindings();
            bindings.put("x", 10);
            System.out.println("x * x via bindings = " + engine.eval("x * x", bindings));
        }
    }

    public static void productionExample() throws ScriptException {
        System.out.println("== productionExample ==");
        ScriptEngine engine = nashornOrNull();
        if (engine != null) {
            // Business rules externalised as scripts: evaluate with bounded, validated inputs only.
            engine.eval("function discount(total) { return total > 100 ? 0.1 : 0; }");
            Object d = engine.eval("discount(150)");
            System.out.println("discount(150) = " + d);
        }
        System.out.println("Production note: prefer Java-native rules engines or GraalJS today.");
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        System.out.println("Nashorn: JEP 335 deprecated it in JDK 11; JEP 372 removed it in JDK 15.");
        System.out.println("Alternatives: GraalJS (GraalVM), or the JSR-223 API with another engine.");
    }

    public static void performanceExample() throws ScriptException {
        System.out.println("== performanceExample ==");
        ScriptEngine engine = nashornOrNull();
        if (engine != null) {
            long start = System.nanoTime();
            Object sum = engine.eval("var s = 0; for (var i = 0; i < 100000; i++) { s += i; } s;");
            System.out.println("Loop result = " + sum + " in ~" + (System.nanoTime() - start) / 1_000_000 + "ms");
        }
        System.out.println("Indicative only: script engines are much slower than JIT-compiled Java for hot loops.");
    }
}
