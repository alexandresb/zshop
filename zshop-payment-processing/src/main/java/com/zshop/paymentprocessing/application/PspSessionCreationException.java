package com.zshop.paymentprocessing.application;

public class PspSessionCreationException extends RuntimeException {
    public PspSessionCreationException() {
        super("PSP_SESSION_CREATION_FAILED");
    }
}
