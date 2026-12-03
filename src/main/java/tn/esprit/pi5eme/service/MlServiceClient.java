package tn.esprit.pi5eme.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tn.esprit.pi5eme.exception.MlServiceException;
import tn.esprit.pi5eme.exception.MlValidationException;

import java.util.function.Supplier;

/** Client HTTP du service ML (FastAPI). Seul point d'appel vers Python. */
@Component
@Slf4j
public class MlServiceClient {

    private final RestClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    public MlServiceClient(@Value("${app.ml.base-url:http://127.0.0.1:8000}") String baseUrl,
                           @Value("${app.ml.timeout-ms:15000}") int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    public <T> T post(String path, Object body, Class<T> type) {
        return executer(path, () -> client.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(type));
    }

    public <T> T get(String path, Class<T> type) {
        return executer(path, () -> client.get()
                .uri(path)
                .retrieve()
                .body(type));
    }

    private <T> T executer(String path, Supplier<T> appel) {
        try {
            return appel.get();
        } catch (RestClientResponseException e) {
            String detail = extraireDetail(e.getResponseBodyAsString());
            log.warn("Service ML {} -> HTTP {} : {}", path, e.getStatusCode().value(), detail);
            if (e.getStatusCode().is4xxClientError()) {
                throw new MlValidationException(detail);
            }
            throw new MlServiceException("Le service ML a renvoyé une erreur ("
                    + e.getStatusCode().value() + ") : " + detail);
        } catch (ResourceAccessException e) {
            log.error("Service ML injoignable ({}) : {}", path, e.getMessage());
            throw new MlServiceException("Service ML indisponible. Vérifiez qu'il est lancé (uvicorn).");
        }
    }

    /** Extrait le message d'erreur du format FastAPI : {"detail": "..."} ou liste d'erreurs de validation. */
    private String extraireDetail(String corps) {
        try {
            JsonNode detail = mapper.readTree(corps).get("detail");
            if (detail != null && detail.isTextual()) {
                return detail.asText();
            }
            if (detail != null && detail.isArray() && detail.size() > 0) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Math.min(3, detail.size()); i++) {
                    JsonNode e = detail.get(i);
                    if (i > 0) {
                        sb.append(" ; ");
                    }
                    if (e.has("loc")) {
                        sb.append(e.get("loc").toString()).append(" : ");
                    }
                    sb.append(e.path("msg").asText("entrée invalide"));
                }
                return sb.toString();
            }
        } catch (Exception ignored) {
            // corps non JSON : message générique ci-dessous
        }
        return "Entrée invalide";
    }
}
