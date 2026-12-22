package com.zenvia.rental.vehicle.service;

public class DuplicateRegistrationException extends RuntimeException {
    public DuplicateRegistrationException() {
        super("This registration number is already listed or has an outstanding rental.");
    }
}
