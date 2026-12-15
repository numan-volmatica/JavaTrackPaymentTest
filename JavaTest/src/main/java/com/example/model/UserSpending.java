package com.example.model;

/**
 * A user together with the total amount they have spent across all their payments.
 */
public record UserSpending(String userId, long totalSpent) {
}
