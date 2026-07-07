package com.accenture.externalapis.demo.client;

import com.accenture.externalapis.demo.config.ExternalServiceProperties;
import com.accenture.externalapis.demo.dto.BookApiResponse;
import com.accenture.externalapis.demo.dto.BookDto;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class BookRestClientImpl implements BookRestClient {

    private final RestClient restClient;

    public BookRestClientImpl(RestClient.Builder builder, ExternalServiceProperties properties) {
        var requestFactory = ClientHttpRequestFactoryBuilder.detect()
                .build(ClientHttpRequestFactorySettings.defaults()
                        .withConnectTimeout(Duration.ofSeconds(2))
                        .withReadTimeout(Duration.ofSeconds(3)));
        this.restClient = builder.baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public BookDto getBook(Long id) {
        try {
            BookApiResponse response = restClient.get()
                    .uri("/books/{id}", id)
                    .retrieve()
                    .body(BookApiResponse.class);
            if (response == null) {
                throw new ClientException("External service returned an empty response for book " + id);
            }
            return toDto(response);
        } catch (HttpClientErrorException e) {
            throw new ClientException("Client error fetching book " + id + ": " + e.getStatusCode(), e);
        } catch (HttpServerErrorException e) {
            throw new ClientException("Server error fetching book " + id + ": " + e.getStatusCode(), e);
        } catch (ResourceAccessException e) {
            throw new ClientException("External book service unreachable while fetching book " + id, e);
        } catch (RestClientException e) {
            throw new ClientException("Unexpected error fetching book " + id, e);
        }
    }

    @Override
    public List<BookDto> getAllBooks() {
        try {
            BookApiResponse[] responses = restClient.get()
                    .uri("/books")
                    .retrieve()
                    .body(BookApiResponse[].class);
            return responses == null ? List.of() : Arrays.stream(responses).map(this::toDto).toList();
        } catch (HttpClientErrorException e) {
            throw new ClientException("Client error fetching books: " + e.getStatusCode(), e);
        } catch (HttpServerErrorException e) {
            throw new ClientException("Server error fetching books: " + e.getStatusCode(), e);
        } catch (ResourceAccessException e) {
            throw new ClientException("External book service unreachable while fetching books", e);
        } catch (RestClientException e) {
            throw new ClientException("Unexpected error fetching books", e);
        }
    }

    private BookDto toDto(BookApiResponse response) {
        return new BookDto(response.title(), response.author(), response.genre(), response.price());
    }
}