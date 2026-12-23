package com.mori.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BakongClientTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void readsAFoundTransaction() throws Exception {
        String body = "{\"responseCode\":0,\"responseMessage\":\"Success\",\"errorCode\":null,\"data\":{"
                + "\"hash\":\"abc\",\"fromAccountId\":\"payer@bank\",\"toAccountId\":\"mori@bank\","
                + "\"currency\":\"USD\",\"amount\":4.5}}";
        Optional<BakongClient.Transaction> tx = BakongClient.parse(mapper, body);
        assertTrue(tx.isPresent());
        assertEquals(0, new BigDecimal("4.5").compareTo(tx.get().amount()));
        assertEquals("USD", tx.get().currency());
        assertEquals("mori@bank", tx.get().toAccountId());
        assertEquals(body, tx.get().raw());
    }

    @Test
    void aMissingTransactionIsNotAnError() throws Exception {
        String body = "{\"responseCode\":1,\"responseMessage\":\"Transaction could not be found\",\"errorCode\":1,\"data\":null}";
        assertTrue(BakongClient.parse(mapper, body).isEmpty());
    }

    @Test
    void successWithoutDataCountsAsNotPaid() throws Exception {
        assertTrue(BakongClient.parse(mapper, "{\"responseCode\":0,\"data\":null}").isEmpty());
    }
}
