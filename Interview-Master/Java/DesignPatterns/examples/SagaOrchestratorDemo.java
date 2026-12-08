import java.util.ArrayList;
import java.util.List;

/**
 * Saga orchestration demo: a central orchestrator runs local steps in order; on failure it runs the
 * compensations of already-completed steps in reverse order. Steps are assumed idempotent.
 * Compile: javac --release 17 SagaOrchestratorDemo.java
 */
public class SagaOrchestratorDemo {

    enum SagaStatus { STARTED, COMPLETED, COMPENSATING, COMPENSATED }

    /** A local transaction plus its semantic compensation. */
    record SagaStep(String name, StepAction action, StepAction compensation) { }

    @FunctionalInterface
    interface StepAction { void run(String orderId) throws Exception; }

    static final class SagaOrchestrator {
        private final List<SagaStep> steps;
        private final List<String> journal = new ArrayList<>();   // persisted saga log in real life
        private SagaStatus status = SagaStatus.STARTED;

        SagaOrchestrator(List<SagaStep> steps) { this.steps = List.copyOf(steps); }

        SagaStatus execute(String orderId) {
            List<SagaStep> completed = new ArrayList<>();
            for (SagaStep step : steps) {
                try {
                    step.action().run(orderId);
                    completed.add(step);
                    journal.add("DONE " + step.name());
                } catch (Exception ex) {
                    journal.add("FAILED " + step.name() + ": " + ex.getMessage());
                    compensate(orderId, completed);
                    return status;
                }
            }
            status = SagaStatus.COMPLETED;
            journal.add("SAGA COMPLETED");
            return status;
        }

        private void compensate(String orderId, List<SagaStep> completed) {
            status = SagaStatus.COMPENSATING;
            for (int i = completed.size() - 1; i >= 0; i--) {
                SagaStep s = completed.get(i);
                try {
                    s.compensation().run(orderId);
                    journal.add("COMPENSATED " + s.name());
                } catch (Exception ex) {
                    // In production: retry compensation with backoff and alert; compensations must eventually succeed.
                    journal.add("COMPENSATION FAILED " + s.name() + ": " + ex.getMessage());
                }
            }
            status = SagaStatus.COMPENSATED;
        }

        List<String> journal() { return List.copyOf(journal); }
    }

    /** Fake collaborators used by the steps. */
    static final class Services {
        final List<String> log = new ArrayList<>();
        boolean paymentFails;

        void reserveInventory(String o) { log.add("reserve " + o); }
        void releaseInventory(String o) { log.add("release " + o); }
        void charge(String o) throws Exception {
            if (paymentFails) throw new Exception("card declined");
            log.add("charge " + o);
        }
        void refund(String o) { log.add("refund " + o); }
        void shipOrder(String o) { log.add("ship " + o); }
        void cancelShipment(String o) { log.add("cancel-ship " + o); }
    }

    static List<SagaStep> steps(Services s) {
        return List.of(
                new SagaStep("reserveInventory", s::reserveInventory, s::releaseInventory),
                new SagaStep("chargePayment", s::charge, s::refund),
                new SagaStep("shipOrder", s::shipOrder, s::cancelShipment)
        );
    }

    public static void main(String[] args) {
        System.out.println("== Scenario A: all steps succeed ==");
        Services okServices = new Services();
        SagaOrchestrator okSaga = new SagaOrchestrator(steps(okServices));
        System.out.println("status=" + okSaga.execute("order-100"));
        okSaga.journal().forEach(line -> System.out.println("  " + line));
        System.out.println("side effects=" + okServices.log);

        System.out.println("== Scenario B: payment declined -> compensate ==");
        Services failing = new Services();
        failing.paymentFails = true;
        SagaOrchestrator failSaga = new SagaOrchestrator(steps(failing));
        System.out.println("status=" + failSaga.execute("order-200"));
        failSaga.journal().forEach(line -> System.out.println("  " + line));
        System.out.println("side effects=" + failing.log);
    }
}
