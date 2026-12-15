package com.example.service;

import com.example.model.Payment;
import com.example.model.UserSpending;

import java.util.List;
import java.util.Optional;

/**
 * In-memory, thread-safe payment tracking service.
 *
 */
public interface PaymentService {

    /**
     * Creates and stores a new payment.
     *
     * @param userId non-null, non-blank user identifier
     * @param amount strictly positive amount (minor units)
     * @return a unique payment id (must never repeat, even under concurrent calls)
     * @throws IllegalArgumentException if userId is null/blank or amount <= 0
     */
    long createPayment(String userId, long amount);

    /**
     * Looks up a payment by id. Must run in O(1) average time.
     *
     * @return the payment, or {@link Optional#empty()} if the id is unknown
     */
    Optional<Payment> getPaymentById(long id);

    /**
     * Returns the top {@code n} users ranked by the total amount they have spent.
     *
     * <ul>
     *   <li>Ordering: total spent DESCENDING; ties broken by userId ASCENDING.</li>
     *   <li>If {@code n <= 0} an empty list is returned.</li>
     *   <li>If {@code n} exceeds the number of users, all users are returned.</li>
     *   <li>Must be better than O(U log U) where U is the number of distinct users.</li>
     * </ul>
     */
    List<UserSpending> getTopNUsersBySpending(int n);
}
