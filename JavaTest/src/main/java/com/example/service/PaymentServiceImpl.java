package com.example.service;

import com.example.model.Payment;
import com.example.model.UserSpending;

import java.util.*;
import java.util.stream.Collectors;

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

    private volatile Long counter = 1L;
    private final Map<Long,Payment> payments;


    public PaymentServiceImpl() {
        payments = new HashMap<>();
    }



    @Override
    public long createPayment(String userId, long amount) {

        if(userId == null || userId.isBlank() || amount <= 0) {
            throw new IllegalArgumentException("Invalid Inputs");
        }

        return generateIdAndPutPa(userId, amount);

    }

    @Override
    public Optional<Payment> getPaymentById(long id) {
        if(payments.containsKey(id)) {
            return Optional.of(payments.get(id));
        }else{
            return Optional.empty();
        }
    }

    @Override
    public  List<UserSpending>  getTopNUsersBySpending(int n) {
            if(n <= 0 ) {
                return new LinkedList<>();
            }

            if(n < payments.size()) {
                return calculateTotalSpent(n);
            }else{
                return calculateTotalSpent(payments.size());
            }

    }
    private List<UserSpending> calculateTotalSpent(int  n) {
         final List<UserSpending> userSpending =  new LinkedList<>();;

         Map<String, Long> collect = payments.values()
                .stream()
                .collect(Collectors.groupingBy(Payment::userId, Collectors.summingLong(Payment::amount)));

        for(Map.Entry<String, Long> entry : collect.entrySet()) {
            userSpending.add(new UserSpending(entry.getKey(),entry.getValue()));
        }


        return userSpending.stream()
                .sorted(Comparator.comparingLong(UserSpending::totalSpent).reversed().thenComparing(UserSpending::userId))
                .limit(n)
                .toList();


    }

    synchronized Long generateIdAndPutPa(String userId, long amount) {
        Long id = counter++;
        Payment payment = new Payment(id, userId, amount);
        payments.put(id, payment);
        return id;
    }


}
