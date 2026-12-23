package com.mori.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Calls the Bakong Open API to find out whether a KHQR has been paid. */
@Component
@ConditionalOnProperty(name = "mori.payment.provider", havingValue = "bakong")
public class BakongClient {

    private static final Logger log = LoggerFactory.getLogger(BakongClient.class);

    /** A transaction Bakong reports for a QR. {@code raw} is the response body, kept for the audit trail. */
    public record Transaction(String hash, String fromAccountId, String toAccountId, String currency,
                              BigDecimal amount, String raw) {
    }

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final BakongProperties props;
    private final ObjectMapper mapper;

    public BakongClient(BakongProperties props, ObjectMapper mapper) {
        this.props = props;
        this.mapper = mapper;
    }

    /** @return the transaction if the QR with this MD5 has been paid, empty if Bakong has no such transaction yet */
    public Optional<Transaction> checkByMd5(String md5) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(props.baseUrl() + "/v1/check_transaction_by_md5"))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + props.apiToken())
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(java.util.Map.of("md5", md5))))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        int status = response.statusCode();
        if (status == 401 || status == 403) {
            throw new IOException("Bakong rejected the API token (HTTP " + status + "); it may have expired");
        }
        if (status >= 500) {
            throw new IOException("Bakong is unavailable (HTTP " + status + ")");
        }
        return parse(mapper, response.body());
    }

    /** Reads a check_transaction_by_md5 response. responseCode 0 with data means the transaction exists. */
    static Optional<Transaction> parse(ObjectMapper mapper, String body) throws IOException {
        JsonNode root = mapper.readTree(body);
        JsonNode data = root.path("data");
        if (root.path("responseCode").asInt(-1) == 0 && data.isObject() && data.hasNonNull("amount")) {
            return Optional.of(new Transaction(
                    data.path("hash").asText(null),
                    data.path("fromAccountId").asText(null),
                    data.path("toAccountId").asText(null),
                    data.path("currency").asText(null),
                    data.get("amount").decimalValue(),
                    body));
        }
        if (root.path("responseCode").asInt(-1) != 0) {
            // Not found is the normal answer while the customer has not paid yet; keep other messages visible.
            log.debug("Bakong: no transaction yet ({})", root.path("responseMessage").asText(""));
        }
        return Optional.empty();
    }
}
