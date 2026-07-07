package com.accenture.externalapis.demo.client;

import com.accenture.externalapis.demo.config.ExternalServiceProperties;
import com.accenture.externalapis.demo.dto.BookApiResponse;
import com.accenture.externalapis.demo.dto.BookDto;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

@Component
public class BookWebClientImpl implements BookWebClient {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(3);
    private static final int MAX_RETRIES = 3;
    private static final Duration RETRY_BACKOFF = Duration.ofMillis(300);

    private final WebClient webClient;

    public BookWebClientImpl(WebClient.Builder builder, ExternalServiceProperties properties) {
        this.webClient = builder.baseUrl(properties.baseUrl()).build();
    }

    @Override
    public Mono<BookDto> getBookAsync(Long id) {
        return webClient.get()
                .uri("/books/{id}", id)
                .retrieve()
                .bodyToMono(BookApiResponse.class)
                .timeout(REQUEST_TIMEOUT)
                .retryWhen(retrySpec("book " + id))
                .map(this::toDto)
                .onErrorMap(this::mapError);
    }

    @Override
    public Flux<BookDto> getAllBooksAsync() {
        return webClient.get()
                .uri("/books")
                .retrieve()
                .bodyToFlux(BookApiResponse.class)
                .timeout(REQUEST_TIMEOUT)
                .retryWhen(retrySpec("all books"))
                .map(this::toDto)
                .onErrorMap(this::mapError);
    }

    @Override
    public Mono<List<BookDto>> getBooksInParallel(Long id1, Long id2) {
        return Mono.zip(getBookAsync(id1), getBookAsync(id2))
                .map(tuple -> List.of(tuple.getT1(), tuple.getT2()));
    }

    private Retry retrySpec(String context) {
        return Retry.backoff(MAX_RETRIES, RETRY_BACKOFF)
                .filter(this::isRetryable)
                .onRetryExhaustedThrow((spec, signal) ->
                        new ClientException("Retries exhausted fetching " + context, signal.failure()));
    }

    private boolean isRetryable(Throwable throwable) {
        if (throwable instanceof WebClientResponseException responseException) {
            return responseException.getStatusCode().is5xxServerError();
        }
        return throwable instanceof WebClientRequestException || throwable instanceof TimeoutException;
    }

    private Throwable mapError(Throwable throwable) {
        if (throwable instanceof ClientException) {
            return throwable;
        }
        if (throwable instanceof WebClientResponseException responseException) {
            return new ClientException("External service returned " + responseException.getStatusCode(), responseException);
        }
        if (throwable instanceof WebClientRequestException requestException) {
            return new ClientException("Failed to reach external book service", requestException);
        }
        if (throwable instanceof TimeoutException timeoutException) {
            return new ClientException("Timed out waiting for external book service", timeoutException);
        }
        return new ClientException("Unexpected error calling external book service", throwable);
    }

    private BookDto toDto(BookApiResponse response) {
        return new BookDto(response.title(), response.author(), response.genre(), response.price());
    }
}
