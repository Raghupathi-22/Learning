import java.io.IOException;
import java.io.InputStream;

/**
 * Shows:
 *  1. The built-in loader hierarchy (bootstrap -> platform -> application).
 *  2. Parent-first delegation observed through a tracing custom loader.
 *  3. Child-first isolation: the same binary name defined by two loaders yields two Class objects.
 *
 * Run from compiled output (needed for step 3, which reads .class bytes):
 *   javac -d out ClassLoaderDemo.java
 *   java -cp out ClassLoaderDemo
 */
public class ClassLoaderDemo {

    /** Logs every request, then delegates to the parent (standard parent-first model). */
    static class TracingLoader extends ClassLoader {
        TracingLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("ClassLoaderDemo")) {
                System.out.println("  TracingLoader.loadClass(" + name + ")");
            }
            return super.loadClass(name, resolve);
        }
    }

    /** Child-first loader for one target class: defines its own copy from bytes. */
    static class ChildFirstLoader extends ClassLoader {
        private final String target;

        ChildFirstLoader(ClassLoader parent, String target) {
            super(parent);
            this.target = target;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                if (!name.equals(target)) {
                    return super.loadClass(name, resolve);
                }
                Class<?> c = findLoadedClass(name);
                if (c == null) {
                    byte[] bytes = readClassBytes(name);
                    c = defineClass(name, bytes, 0, bytes.length);
                }
                if (resolve) {
                    resolveClass(c);
                }
                return c;
            }
        }

        private byte[] readClassBytes(String name) throws ClassNotFoundException {
            String resource = name.replace('.', '/') + ".class";
            try (InputStream in = ClassLoaderDemo.class.getClassLoader().getResourceAsStream(resource)) {
                if (in == null) {
                    throw new ClassNotFoundException("No class bytes for " + name + "; run from compiled output dir");
                }
                return in.readAllBytes();
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }

    /** Has static state so we can see that each loader gets its own copy. */
    public static class Greeter {
        public static final String ID = java.util.UUID.randomUUID().toString();
    }

    public static void main(String[] args) throws Exception {
        System.out.println("== Loader hierarchy ==");
        ClassLoader app = ClassLoaderDemo.class.getClassLoader();
        ClassLoader platform = app.getParent();
        System.out.println("application : " + app);
        System.out.println("platform    : " + platform);
        System.out.println("platform parent (null = bootstrap): " + platform.getParent());
        System.out.println("String           -> " + String.class.getClassLoader() + " (null = bootstrap)");
        System.out.println("java.sql.Connection -> " + java.sql.Connection.class.getClassLoader());
        System.out.println("ClassLoaderDemo  -> " + ClassLoaderDemo.class.getClassLoader());

        System.out.println("\n== Parent-first delegation ==");
        Class<?> viaTracing = Class.forName("ClassLoaderDemo$Greeter", true, new TracingLoader(app));
        System.out.println("Greeter loaded by: " + viaTracing.getClassLoader().getClass().getSimpleName());

        System.out.println("\n== Child-first isolation ==");
        String target = "ClassLoaderDemo$Greeter";
        try {
            Class<?> g1 = new ChildFirstLoader(app, target).loadClass(target);
            Class<?> g2 = new ChildFirstLoader(app, target).loadClass(target);
            System.out.println("same Class object? " + (g1 == g2));
            System.out.println("ID via loader 1   : " + g1.getField("ID").get(null));
            System.out.println("ID via loader 2   : " + g2.getField("ID").get(null));
            System.out.println("ID via app loader : " + Greeter.ID);
        } catch (ClassNotFoundException e) {
            System.out.println("skipped: " + e.getMessage());
        }
    }
}
