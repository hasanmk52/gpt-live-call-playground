package com.example.gptlivecallplayground.lookup;

/** Values taken from the call itself, never from the model: the customer on the call and their phone number. */
public record LookupContext(String customerId, String msisdn) {
}
