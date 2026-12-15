package com.example.service;

import com.example.model.Payment;
import com.example.model.UserSpending;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * TODO (candidate): implement this class.
 *
 * Requirements recap:
 *  - Thread-safe
 *  - Unique payment ids
 *  - getPaymentById in O(1)
 *  - getTopNUsersBySpending better than O(n log n)
 *
 * Run com.example.Main to check your work.
 * Do NOT change the PaymentService interface or the Main driver.
 */
public class PaymentServiceImpl implements PaymentService {

    private final AtomicLong idGenerator = new AtomicLong();
    private final ConcurrentHashMap<Long, Payment> payments = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> totals = new ConcurrentHashMap<>();

    /** "Better" first: higher total, then lower userId. */
    private static final Comparator<UserSpending> BEST_FIRST =
            Comparator.comparingLong(UserSpending::totalSpent).reversed()
                    .thenComparing(UserSpending::userId);

    /** Heap head must be the WORST entry kept so far. */
    private static final Comparator<UserSpending> WORST_FIRST = BEST_FIRST.reversed();

    @Override
    public long createPayment(String userId, long amount) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("userId must be non-blank");
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        long id = idGenerator.incrementAndGet();
        payments.put(id, new Payment(id, userId, amount));
        totals.computeIfAbsent(userId, k -> new LongAdder()).add(amount);
        return id;
    }

    @Override
    public Optional<Payment> getPaymentById(long id) {
        return Optional.ofNullable(payments.get(id));
    }

    @Override
    public List<UserSpending> getTopNUsersBySpending(int n) {
        if (n <= 0) {
            return List.of();
        }
        int capacity = Math.min(n, Math.max(1, totals.size()));
        PriorityQueue<UserSpending> heap = new PriorityQueue<>(capacity + 1, WORST_FIRST);

        for (Map.Entry<String, LongAdder> e : totals.entrySet()) {
            UserSpending candidate = new UserSpending(e.getKey(), e.getValue().sum());
            if (heap.size() < n) {
                heap.add(candidate);
            } else if (BEST_FIRST.compare(candidate, heap.peek()) < 0) {
                heap.poll();
                heap.add(candidate);
            }
        }
        List<UserSpending> result = new ArrayList<>(heap);
        result.sort(BEST_FIRST);
        return result;
    }
}
