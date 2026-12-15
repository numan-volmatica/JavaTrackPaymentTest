package com.example;

import com.example.model.Payment;
import com.example.model.UserSpending;
import com.example.service.PaymentService;
import com.example.service.PaymentServiceImpl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Driver / checker for {@link PaymentService}.
 * Run this class to validate an implementation. It does not need to be modified.
 */
public class Main {

    // ------------------------------------------------------------------ setup
    private static PaymentService newService() {
        return new PaymentServiceImpl();
    }

    // Tunables for the concurrency / scale tests
    private static final int THREADS = 16;
    private static final int PAYMENTS_PER_THREAD = 20_000;
    private static final int CONCURRENT_USERS = 100;

    private static final int SCALE_PAYMENTS = 1_000_000;
    private static final int SCALE_USERS = 200_000;
    private static final long TOP_N_SOFT_LIMIT_MS = 1_000;

    // ---------------------------------------------------------------- harness
    private interface TestCase {
        void run() throws Exception;
    }

    private static int passed, failed, errors, notImplemented;

    private static void test(String name, TestCase t) {
        long start = System.nanoTime();
        try {
            t.run();
            passed++;
            System.out.printf("  [PASS] %s (%d ms)%n", name, ms(start));
        } catch (UnsupportedOperationException e) {
            notImplemented++;
            System.out.printf("  [TODO] %s -> %s%n", name, e.getMessage());
        } catch (AssertionError e) {
            failed++;
            System.out.printf("  [FAIL] %s -> %s%n", name, e.getMessage());
        } catch (Throwable e) {
            errors++;
            System.out.printf("  [ERR ] %s -> %s: %s%n", name, e.getClass().getSimpleName(), e.getMessage());
        }
    }

    private static long ms(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static void checkEq(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    private static void expectIllegalArgument(String msg, Runnable r) {
        try {
            r.run();
        } catch (IllegalArgumentException expected) {
            return;
        } catch (UnsupportedOperationException e) {
            throw e;
        } catch (Throwable t) {
            throw new AssertionError(msg + " -> threw " + t.getClass().getSimpleName() + " instead of IllegalArgumentException");
        }
        throw new AssertionError(msg + " -> no exception thrown");
    }

    /** Runs {@code body} on {@code threads} threads, released at the same instant. Rethrows the first failure. */
    private static void runConcurrently(int threads, ThreadBody body) throws Exception {
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        List<Thread> ts = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            final int idx = t;
            Thread th = new Thread(() -> {
                ready.countDown();
                try {
                    go.await();
                    body.run(idx);
                } catch (Throwable e) {
                    failure.compareAndSet(null, e);
                }
            }, "worker-" + t);
            ts.add(th);
            th.start();
        }
        ready.await();
        go.countDown();
        for (Thread th : ts) th.join();
        Throwable f = failure.get();
        if (f instanceof Exception ex) throw ex;
        if (f instanceof Error er) throw er;
    }

    private interface ThreadBody {
        void run(int threadIndex) throws Exception;
    }

    // ------------------------------------------------------------------ tests
    public static void main(String[] args) {
        System.out.println("=== PaymentService checker ===");

        System.out.println("\n-- Functional --");
        test("createPayment returns an id and getPaymentById returns the stored payment", Main::basicCreateAndGet);
        test("ids are unique across sequential calls", Main::sequentialUniqueIds);
        test("getPaymentById returns empty for unknown id", Main::unknownId);
        test("createPayment validates its arguments", Main::validation);
        test("topN: basic ranking with aggregation across payments", Main::topNBasic);
        test("topN: ties are broken by userId ascending", Main::topNTies);
        test("topN: n <= 0 gives empty list, n > users gives all users", Main::topNEdgeCases);
        test("topN: empty service gives empty list", Main::topNEmpty);
        test("topN: result is a snapshot (later payments do not mutate it)", Main::topNSnapshot);

        System.out.println("\n-- Concurrency --");
        test("concurrent createPayment: unique ids, nothing lost, totals exact", Main::concurrentCreate);
        test("concurrent readers + writers: no exceptions, results stay well-formed", Main::concurrentReadersWriters);

        System.out.println("\n-- Scale / performance (informational thresholds) --");
        test("scale: 1M payments / 200k users, topN(10) is fast", Main::scale);

        System.out.println("\n=== Summary ===");
        System.out.printf("passed=%d  failed=%d  errors=%d  not-implemented=%d%n",
                passed, failed, errors, notImplemented);
        System.exit((failed + errors + notImplemented) == 0 ? 0 : 1);
    }

    private static void basicCreateAndGet() {
        PaymentService s = newService();
        long id = s.createPayment("alice", 250);
        Optional<Payment> p = s.getPaymentById(id);
        check(p != null && p.isPresent(), "payment should be found by its id");
        checkEq(new Payment(id, "alice", 250), p.get(), "stored payment fields");
    }

    private static void sequentialUniqueIds() {
        PaymentService s = newService();
        Set<Long> ids = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            check(ids.add(s.createPayment("u" + (i % 7), 1 + i)), "duplicate id returned at iteration " + i);
        }
    }

    private static void unknownId() {
        PaymentService s = newService();
        long id = s.createPayment("alice", 10);
        Optional<Payment> missing = s.getPaymentById(id + 12345);
        check(missing != null, "must return Optional.empty(), not null");
        check(missing.isEmpty(), "unknown id should return Optional.empty()");
        check(s.getPaymentById(-1).isEmpty(), "negative id should return Optional.empty()");
    }

    private static void validation() {
        PaymentService s = newService();
        expectIllegalArgument("null userId", () -> s.createPayment(null, 10));
        expectIllegalArgument("blank userId", () -> s.createPayment("   ", 10));
        expectIllegalArgument("zero amount", () -> s.createPayment("alice", 0));
        expectIllegalArgument("negative amount", () -> s.createPayment("alice", -5));
        // A failed call must not leave side effects
        check(s.getTopNUsersBySpending(10).isEmpty(), "rejected payments must not affect totals");
    }

    private static void topNBasic() {
        PaymentService s = newService();
        s.createPayment("alice", 100);
        s.createPayment("bob", 500);
        s.createPayment("alice", 250);   // alice = 350
        s.createPayment("carol", 50);
        s.createPayment("bob", 100);     // bob = 600
        List<UserSpending> top2 = s.getTopNUsersBySpending(2);
        checkEq(List.of(new UserSpending("bob", 600), new UserSpending("alice", 350)), top2, "top 2");
        List<UserSpending> top1 = s.getTopNUsersBySpending(1);
        checkEq(List.of(new UserSpending("bob", 600)), top1, "top 1");
    }

    private static void topNTies() {
        PaymentService s = newService();
        s.createPayment("carol", 300);
        s.createPayment("alice", 300);
        s.createPayment("bob", 500);
        s.createPayment("dave", 100);
        List<UserSpending> top3 = s.getTopNUsersBySpending(3);
        checkEq(List.of(new UserSpending("bob", 500),
                        new UserSpending("alice", 300),
                        new UserSpending("carol", 300)),
                top3, "ties must be broken by userId ascending");
    }

    private static void topNEdgeCases() {
        PaymentService s = newService();
        s.createPayment("a", 1);
        s.createPayment("b", 2);
        s.createPayment("c", 3);
        check(s.getTopNUsersBySpending(0).isEmpty(), "n = 0 -> empty");
        check(s.getTopNUsersBySpending(-3).isEmpty(), "n < 0 -> empty");
        List<UserSpending> all = s.getTopNUsersBySpending(100);
        checkEq(3, all.size(), "n > users returns every user");
        checkEq("c", all.get(0).userId(), "first of all");
        checkEq("a", all.get(2).userId(), "last of all");
        check(s.getTopNUsersBySpending(Integer.MAX_VALUE).size() == 3,
                "n = Integer.MAX_VALUE must not blow up (e.g. do not pre-allocate n slots)");
    }

    private static void topNEmpty() {
        check(newService().getTopNUsersBySpending(5).isEmpty(), "no payments -> empty list");
    }

    private static void topNSnapshot() {
        PaymentService s = newService();
        s.createPayment("alice", 10);
        List<UserSpending> before = s.getTopNUsersBySpending(5);
        s.createPayment("alice", 90);
        checkEq(10L, before.get(0).totalSpent(), "previously returned result must not change");
        checkEq(100L, s.getTopNUsersBySpending(5).get(0).totalSpent(), "fresh result reflects new payment");
    }

    private static void concurrentCreate() throws Exception {
        PaymentService s = newService();
        long[][] ids = new long[THREADS][PAYMENTS_PER_THREAD];
        long[][] localTotals = new long[THREADS][CONCURRENT_USERS];

        runConcurrently(THREADS, t -> {
            for (int i = 0; i < PAYMENTS_PER_THREAD; i++) {
                int user = (t * 31 + i) % CONCURRENT_USERS;
                long amount = 1 + (i % 10);
                ids[t][i] = s.createPayment("user-" + user, amount);
                localTotals[t][user] += amount;
            }
        });

        // 1. uniqueness
        Set<Long> unique = new HashSet<>(THREADS * PAYMENTS_PER_THREAD * 2);
        for (long[] row : ids) for (long id : row) {
            check(unique.add(id), "duplicate payment id under concurrency: " + id);
        }

        // 2. nothing lost / corrupted
        for (int t = 0; t < THREADS; t++) {
            for (int i = 0; i < PAYMENTS_PER_THREAD; i++) {
                int user = (t * 31 + i) % CONCURRENT_USERS;
                Optional<Payment> p = s.getPaymentById(ids[t][i]);
                check(p != null && p.isPresent(), "payment lost: id=" + ids[t][i]);
                checkEq(new Payment(ids[t][i], "user-" + user, 1 + (i % 10)), p.get(), "payment content");
            }
        }

        // 3. totals exact
        long[] expected = new long[CONCURRENT_USERS];
        for (long[] row : localTotals) for (int u = 0; u < CONCURRENT_USERS; u++) expected[u] += row[u];
        List<UserSpending> all = s.getTopNUsersBySpending(CONCURRENT_USERS);
        checkEq(CONCURRENT_USERS, all.size(), "number of distinct users");
        for (UserSpending us : all) {
            int u = Integer.parseInt(us.userId().substring("user-".length()));
            checkEq(expected[u], us.totalSpent(), "total for " + us.userId() + " (lost update?)");
        }
    }

    private static void concurrentReadersWriters() throws Exception {
        PaymentService s = newService();
        int writers = 4, readers = 4, perWriter = 50_000;
        AtomicBoolean writersDone = new AtomicBoolean(false);
        CountDownLatch writersFinished = new CountDownLatch(writers);
        AtomicReference<Throwable> readerFailure = new AtomicReference<>();

        runConcurrently(writers + readers, t -> {
            if (t < writers) {
                for (int i = 0; i < perWriter; i++) {
                    long id = s.createPayment("u" + ((i * 13 + t) % 500), 1 + (i % 50));
                    if ((i & 1023) == 0) check(s.getPaymentById(id).isPresent(), "read-your-write failed");
                }
                writersFinished.countDown();
                if (writersFinished.getCount() == 0) writersDone.set(true);
            } else {
                while (!writersDone.get() && readerFailure.get() == null) {
                    List<UserSpending> top = s.getTopNUsersBySpending(10);
                    check(top.size() <= 10, "returned more than n entries");
                    for (int i = 1; i < top.size(); i++) {
                        UserSpending a = top.get(i - 1), b = top.get(i);
                        boolean ok = a.totalSpent() > b.totalSpent()
                                || (a.totalSpent() == b.totalSpent() && a.userId().compareTo(b.userId()) < 0);
                        if (!ok) {
                            Throwable err = new AssertionError("result not sorted correctly: " + a + " before " + b);
                            readerFailure.compareAndSet(null, err);
                            throw (AssertionError) err;
                        }
                    }
                }
            }
        });
    }

    private static void scale() throws Exception {
        PaymentService s = newService();
        int perThread = SCALE_PAYMENTS / THREADS;

        long t0 = System.nanoTime();
        runConcurrently(THREADS, t -> {
            for (int i = 0; i < perThread; i++) {
                s.createPayment("user-" + ((t * perThread + i) % SCALE_USERS), 1 + (i % 1000));
            }
        });
        long createMs = ms(t0);

        t0 = System.nanoTime();
        List<UserSpending> top10 = s.getTopNUsersBySpending(10);
        long top10Ms = ms(t0);
        check(top10.size() == 10, "expected 10 results");

        t0 = System.nanoTime();
        List<UserSpending> topAll = s.getTopNUsersBySpending(SCALE_USERS);
        long topAllMs = ms(t0);
        check(topAll.size() == SCALE_USERS, "expected every user");

        t0 = System.nanoTime();
        for (int id = 1; id <= 200_000; id++) s.getPaymentById(id);
        long lookupMs = ms(t0);

        System.out.printf("         create %,d payments on %d threads: %d ms%n", SCALE_PAYMENTS, THREADS, createMs);
        System.out.printf("         getPaymentById x200,000: %d ms%n", lookupMs);
        System.out.printf("         getTopNUsersBySpending(10) over %,d users: %d ms%n", SCALE_USERS, top10Ms);
        System.out.printf("         getTopNUsersBySpending(all): %d ms (reference: full sort cost)%n", topAllMs);

        // top-10 must agree with the head of the full ranking
        checkEq(topAll.subList(0, 10), top10, "top 10 must match head of the full ranking");
        check(top10Ms <= TOP_N_SOFT_LIMIT_MS,
                "topN(10) took " + top10Ms + " ms (> " + TOP_N_SOFT_LIMIT_MS
                        + " ms). Are you sorting everything / holding a global lock?");
    }
}
