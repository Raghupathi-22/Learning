// Java 17 - Switch expressions (JEP 361, standard since Java 14)
// Compile: javac --release 17 SwitchExpressionsExample.java
// Run:     java SwitchExpressionsExample

public class SwitchExpressionsExample {

    enum Day { MON, TUE, WED, THU, FRI, SAT, SUN }

    enum Tier { BRONZE, SILVER, GOLD }

    // Arrow form: no fall-through, multiple labels, value returned directly.
    static String dayType(Day day) {
        return switch (day) {
            case SAT, SUN -> "weekend";
            case MON, TUE, WED, THU, FRI -> "weekday";
        };   // no default needed: enum switch expressions must be exhaustive
    }

    // Block body with yield for multi-statement arms.
    static int letterCount(Day day) {
        return switch (day) {
            case MON, FRI, SUN -> 6;
            case TUE -> 7;
            case THU, SAT -> 8;
            case WED -> {
                int n = "Wednesday".length();
                yield n;
            }
        };
    }

    // Classic colon form also works as an expression, using yield.
    static double discount(Tier tier) {
        return switch (tier) {
            case BRONZE:
                yield 0.0;
            case SILVER:
                yield 0.05;
            case GOLD:
                yield 0.15;
            default:
                throw new IllegalStateException("Unknown tier: " + tier);
        };
    }

    // String switch expression with a default arm.
    static String httpReason(int code) {
        return switch (code) {
            case 200 -> "OK";
            case 404 -> "Not Found";
            case 500 -> "Internal Server Error";
            default -> "Unmapped (" + code + ")";
        };
    }

    static String command(String cmd) {
        return switch (cmd) {
            case "start", "run" -> "starting";
            case "stop" -> "stopping";
            default -> throw new IllegalArgumentException("Unknown command: " + cmd);
        };
    }

    public static void main(String[] args) {
        for (Day d : Day.values()) {
            System.out.println(d + " -> " + dayType(d) + ", letters=" + letterCount(d));
        }
        for (Tier t : Tier.values()) {
            System.out.println(t + " discount " + discount(t));
        }
        System.out.println(httpReason(200));
        System.out.println(httpReason(418));
        System.out.println(command("run"));
        try {
            command("explode");
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }
}
