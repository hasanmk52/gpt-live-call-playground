package com.example.gptlivecallplayground.live;

public class LiveApiException extends RuntimeException {
    private final int status;

    public LiveApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
