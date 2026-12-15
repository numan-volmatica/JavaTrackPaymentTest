package com.example.service;

import com.example.model.Payment;
import com.example.model.UserSpending;

import java.util.List;
import java.util.Optional;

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

    public PaymentServiceImpl() {
        // TODO: initialise your data structures here
    }

    @Override
    public long createPayment(String userId, long amount) {
        throw new UnsupportedOperationException("TODO: implement createPayment");
    }

    @Override
    public Optional<Payment> getPaymentById(long id) {
        throw new UnsupportedOperationException("TODO: implement getPaymentById");
    }

    @Override
    public List<UserSpending> getTopNUsersBySpending(int n) {
        throw new UnsupportedOperationException("TODO: implement getTopNUsersBySpending");
    }
}
