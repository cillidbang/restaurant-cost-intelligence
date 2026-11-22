package de.rci;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Schreibt die OpenAPI-Beschreibung nach {@code frontend/openapi.json}; daraus erzeugt
 * {@code npm run gen:api} den Angular-Client. Der Test schlägt nicht fehl, wenn sich die API ändert –
 * die Änderung erscheint als Diff in {@code openapi.json}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "server.address=127.0.0.1")
@Import(TestcontainersConfiguration.class)
class OpenApiExportTests {

    @LocalServerPort
    int port;

    @Test
    void exportOpenApi() throws Exception {
        var response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/v3/api-docs")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        Path target = Path.of("../frontend/openapi.json");
        if (Files.isDirectory(target.getParent())) {
            Files.writeString(target, prettyPrint(response.body()));
        }
    }

    private static String prettyPrint(String json) {
        return tools.jackson.databind.json.JsonMapper.builder().build().readTree(json).toPrettyString() + "\n";
    }
}
