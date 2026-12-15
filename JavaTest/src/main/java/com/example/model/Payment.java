package com.example.model;

/**
 * Immutable payment record. Amount is expressed in minor units (e.g. paisa/cents)
 * to avoid floating point issues.
 */
public record Payment(long id, String userId, long amount) {
}
