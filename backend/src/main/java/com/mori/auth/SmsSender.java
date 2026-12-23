package com.mori.auth;

/** Outbound SMS abstraction. Swap the implementation for a real Cambodian SMS provider in production. */
public interface SmsSender {

    void send(String phoneE164, String message);
}
