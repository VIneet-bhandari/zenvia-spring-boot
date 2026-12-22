package com.zenvia.rental.auth.service;

public class DuplicateEmailException extends RuntimeException {
    public DuplicateEmailException() {
        super("This email is already registered.");
    }
}
