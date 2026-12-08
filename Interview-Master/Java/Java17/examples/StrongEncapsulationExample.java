// Java 17 - Strong encapsulation of JDK internals (JEP 403, Java 17)
// Compile: javac --release 17 StrongEncapsulationExample.java
// Run (default, internals locked):
//          java StrongEncapsulationExample
// Run (open one JDK package explicitly, e.g. for a legacy framework or a migration bridge):
//          java --add-opens java.base/java.lang=ALL-UNNAMED StrongEncapsulationExample
//
// In Java 16 --illegal-access=permit was the default (with warnings). Java 17 removed that
// behaviour: non-exported/non-opened packages of java.base are inaccessible by reflection.

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

public class StrongEncapsulationExample {

    static class Account {
        private long balanceCents = 500;
        private final List<String> log = new ArrayList<>();
    }

    public static void main(String[] args) throws Exception {
        // 1. Reflection on JDK internals: String.value lives in java.base/java.lang, which is not opened.
        Field stringValue = String.class.getDeclaredField("value");
        boolean opened = stringValue.trySetAccessible();   // returns false instead of throwing
        System.out.println("java.lang.String.value accessible via reflection: " + opened);
        if (!opened) {
            System.out.println("  -> blocked by strong encapsulation (JEP 403)");
        }

        // 2. Same operation with the explicit --add-opens flag shown above succeeds.
        //    Without it, a strict call would throw java.lang.reflect.InaccessibleObjectException.
        try {
            Field f = String.class.getDeclaredField("value");
            f.setAccessible(true);
            System.out.println("setAccessible succeeded (flag present)");
        } catch (java.lang.reflect.InaccessibleObjectException e) {
            System.out.println("InaccessibleObjectException: " + e.getMessage());
        }

        // 3. Application classes are always accessible to their own reflection users.
        Field balance = Account.class.getDeclaredField("balanceCents");
        balance.setAccessible(true);
        Account account = new Account();
        System.out.println("own private field read via reflection: " + balance.getLong(account));

        // 4. Public, exported APIs are unaffected by encapsulation.
        System.out.println("public API still works: " + "encapsulated".toUpperCase());

        // 5. Module information for the JDK package we attempted to reflect into.
        System.out.println("String module: " + String.class.getModule().getName());
        System.out.println("java.lang opened to unnamed module? "
                + String.class.getModule().isOpen("java.lang", StrongEncapsulationExample.class.getModule()));
    }
}
