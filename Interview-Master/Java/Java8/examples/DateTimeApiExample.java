import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

/**
 * Java 8 java.time API (JSR-310): immutable, thread-safe value types for dates, times, zones and durations.
 * Replaces the mutable, non-thread-safe java.util.Date and java.util.Calendar.
 */
public class DateTimeApiExample {

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    public static void simpleExample() {
        System.out.println("== simpleExample ==");
        LocalDate today = LocalDate.of(2024, 3, 15);
        LocalTime time = LocalTime.of(9, 30);
        LocalDateTime dateTime = LocalDateTime.of(today, time);
        System.out.println("LocalDate: " + today + ", LocalTime: " + time + ", LocalDateTime: " + dateTime);
        System.out.println("Is leap year 2024? " + today.isLeapYear());
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        LocalDate date = LocalDate.of(2024, 1, 31);
        System.out.println("Plus one month (clamped): " + date.plusMonths(1));
        System.out.println("First Monday of month: " + date.with(TemporalAdjusters.firstInMonth(DayOfWeek.MONDAY)));
        System.out.println("Period between 2020-01-01 and 2024-03-15: "
                + Period.between(LocalDate.of(2020, 1, 1), LocalDate.of(2024, 3, 15)));

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm");
        System.out.println("Formatted: " + LocalDateTime.of(2024, 3, 15, 18, 45).format(fmt));
        System.out.println("Parsed: " + LocalDate.parse("2024-12-25"));
    }

    public static void productionExample() {
        System.out.println("== productionExample ==");
        // Store and exchange instants in UTC; convert to a zone only for display.
        Instant created = Instant.parse("2024-03-15T10:15:30Z");
        ZonedDateTime inIndia = created.atZone(ZoneId.of("Asia/Kolkata"));
        ZonedDateTime inNewYork = created.atZone(ZoneId.of("America/New_York"));
        System.out.println("UTC instant: " + created);
        System.out.println("Asia/Kolkata: " + inIndia);
        System.out.println("America/New_York: " + inNewYork);

        Duration sla = Duration.ofMinutes(90);
        Instant deadline = created.plus(sla);
        System.out.println("SLA deadline (UTC): " + deadline + ", seconds=" + sla.getSeconds());
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        // Immutability: plus/minus return NEW objects; the original is unchanged
        LocalDate original = LocalDate.of(2024, 5, 1);
        LocalDate shifted = original.plusDays(10);
        System.out.println("original=" + original + " shifted=" + shifted);

        // Duration is time-based (seconds/nanos); Period is date-based (years/months/days)
        System.out.println("Duration between 08:00 and 17:30: "
                + Duration.between(LocalTime.of(8, 0), LocalTime.of(17, 30)));
        System.out.println("Days between: " + ChronoUnit.DAYS.between(LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31)));

        // SimpleDateFormat is NOT thread-safe; DateTimeFormatter IS thread-safe and can be a constant.
        DateTimeFormatter shared = DateTimeFormatter.ISO_LOCAL_DATE;
        System.out.println("Shared formatter: " + shared.format(original));
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Cache formatters in static finals; building them per call is wasteful.
        DateTimeFormatter cached = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        long start = System.nanoTime();
        int n = 0;
        for (int i = 0; i < 10_000; i++) {
            n += LocalDate.of(2024, 1, 1).plusDays(i % 365).format(cached).length();
        }
        System.out.println("Formatted 10k dates (checksum " + n + ") in ~" + (System.nanoTime() - start) / 1_000_000 + "ms");
        System.out.println("Indicative only: measure formatter caching with JMH.");
    }
}
