package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.RestClient;

class AnsweringHealthIT extends FullContextIntegrationTest {

    @LocalServerPort
    private int serverPort;

    @Test
    void shouldReportUpOnApiPort() {
        // given
        var expected = new Health("UP");

        // when
        var actual = RestClient.create("http://localhost:" + serverPort)
                .get()
                .uri("/actuator/health")
                .retrieve()
                .body(Health.class);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private record Health(String status) {}
}
