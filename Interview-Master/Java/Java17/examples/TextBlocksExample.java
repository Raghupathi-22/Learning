// Java 17 - Text blocks (JEP 378, standard since Java 15)
// Compile: javac --release 17 TextBlocksExample.java
// Run:     java TextBlocksExample

public class TextBlocksExample {

    record Customer(String id, String name, int tier) {}

    // Opening delimiter must be followed by a line terminator.
    // Incidental indentation is stripped based on the closing delimiter position.
    static final String JSON_TEMPLATE = """
            {
              "type": "customer",
              "id": "%s",
              "name": "%s"
            }
            """;

    // Escape sequences: \s preserves a trailing space, \<newline> joins lines.
    static final String SINGLE_LINE_WRAPPED = """
            Dear customer, your order has been \
            shipped and will arrive soon.\s
            """;

    static String renderInvoice(Customer c, int amountCents) {
        return """
                INVOICE
                -------
                Customer : %s (%s)
                Tier     : %d
                Amount   : %.2f
                """.formatted(c.name(), c.id(), c.tier(), amountCents / 100.0);
    }

    static String sqlQuery(String table) {
        // Quotes inside a text block need no escaping unless three in a row appear.
        return """
                SELECT id, name
                FROM   %s
                WHERE  name LIKE 'A%%'
                ORDER BY id
                """.formatted(table);
    }

    public static void main(String[] args) {
        System.out.print(JSON_TEMPLATE.formatted("C-100", "Duke"));
        System.out.print(SINGLE_LINE_WRAPPED);
        System.out.print(renderInvoice(new Customer("C-100", "Duke", 3), 12345));
        System.out.print(sqlQuery("customers"));

        // Trailing whitespace is stripped by default; "\s" keeps it.
        // (javac -Xlint:text-blocks warns about the deliberate trailing spaces on the "drop" line.)
        String trailing = """
                keep\s
                drop   
                """;
        System.out.println("[" + trailing.replace("\n", "\\n") + "]");

        // stripIndent() / translateEscapes() are the same operations text blocks use internally.
        System.out.println("lines: " + JSON_TEMPLATE.lines().count());
    }
}
