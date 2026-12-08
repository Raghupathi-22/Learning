package Java.Java8.examples;

import java.util.Arrays;
import java.util.Collections;
import java.util.DoubleSummaryStatistics;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Java 8 Collectors: groupingBy, partitioningBy, toMap (with merge function and map supplier),
 * joining, mapping, summarizing and collectingAndThen.
 */
public class CollectorsExample {

    static class Employee {
        final String name;
        final String dept;
        final double salary;
        final String city;

        Employee(String name, String dept, double salary, String city) {
            this.name = name;
            this.dept = dept;
            this.salary = salary;
            this.city = city;
        }

        String getName() {
            return name;
        }

        String getDept() {
            return dept;
        }

        double getSalary() {
            return salary;
        }

        String getCity() {
            return city;
        }
    }

    static List<Employee> sampleData() {
        return Arrays.asList(
                new Employee("Asha", "Engineering", 150_000, "Pune"),
                new Employee("Ben", "Engineering", 130_000, "Austin"),
                new Employee("Chen", "Sales", 90_000, "Pune"),
                new Employee("Dev", "Sales", 95_000, "Delhi"),
                new Employee("Eve", "HR", 70_000, "Austin"));
    }

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    public static void simpleExample() {
        System.out.println("== simpleExample ==");
        String joined = sampleData().stream()
                .map(Employee::getName)
                .collect(Collectors.joining(", ", "[", "]"));
        System.out.println("Names: " + joined);

        List<String> cities = sampleData().stream()
                .map(Employee::getCity)
                .distinct()
                .collect(Collectors.toList());
        System.out.println("Distinct cities: " + cities);
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        Map<String, Long> countByDept = sampleData().stream()
                .collect(Collectors.groupingBy(Employee::getDept, Collectors.counting()));
        System.out.println("Count per dept: " + new TreeMap<>(countByDept));

        Map<String, List<String>> namesByDept = sampleData().stream()
                .collect(Collectors.groupingBy(Employee::getDept,
                        TreeMap::new,
                        Collectors.mapping(Employee::getName, Collectors.toList())));
        System.out.println("Names per dept: " + namesByDept);

        Map<Boolean, List<String>> highEarners = sampleData().stream()
                .collect(Collectors.partitioningBy(e -> e.getSalary() >= 100_000,
                        Collectors.mapping(Employee::getName, Collectors.toList())));
        System.out.println("Partition (>=100k): " + highEarners);

        DoubleSummaryStatistics stats = sampleData().stream()
                .collect(Collectors.summarizingDouble(Employee::getSalary));
        System.out.printf("Salary stats: min=%.0f max=%.0f avg=%.1f%n", stats.getMin(), stats.getMax(), stats.getAverage());
    }

    public static void productionExample() {
        System.out.println("== productionExample ==");
        // toMap with a merge function resolves duplicate keys; LinkedHashMap keeps insertion order
        Map<String, Double> maxSalaryByDept = sampleData().stream()
                .collect(Collectors.toMap(
                        Employee::getDept,
                        Employee::getSalary,
                        Math::max,
                        LinkedHashMap::new));
        System.out.println("Max salary per dept: " + maxSalaryByDept);

        // collectingAndThen post-processes the collected result (here: make it unmodifiable)
        List<String> frozenNames = sampleData().stream()
                .map(Employee::getName)
                .collect(Collectors.collectingAndThen(Collectors.toList(), Collections::unmodifiableList));
        System.out.println("Frozen names: " + frozenNames);
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        // toMap WITHOUT a merge function throws IllegalStateException on duplicate keys
        try {
            Map<String, String> byDept = sampleData().stream()
                    .collect(Collectors.toMap(Employee::getDept, Employee::getName));
            System.out.println("Unexpected success: " + byDept);
        } catch (IllegalStateException ex) {
            System.out.println("Duplicate key detected: " + ex.getMessage());
        }

        // toMap returns HashMap (no ordering guarantee); use toCollection(TreeSet::new) for sorted output
        Set<String> depts = sampleData().stream()
                .map(Employee::getDept)
                .collect(Collectors.toCollection(TreeSet::new));
        System.out.println("Sorted depts via toCollection: " + depts);
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        // groupingBy with a downstream collector is a single pass over the stream.
        // Avoid building intermediate lists just to count or sum them.
        Map<String, Long> counts = sampleData().stream()
                .collect(Collectors.groupingBy(Employee::getCity, Collectors.counting()));
        System.out.println("Employees per city: " + new TreeMap<>(counts));
        System.out.println("Indicative only: measure grouping strategies with JMH on realistic data sizes.");
    }
}
