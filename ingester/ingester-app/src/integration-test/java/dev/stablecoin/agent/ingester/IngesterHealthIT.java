package dev.stablecoin.agent.ingester;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.web.client.RestClient;

class IngesterHealthIT extends FullContextIntegrationTest {

    @LocalManagementPort
    private int managementPort;

    @Test
    void shouldReportUpOnManagementPort() {
        // given
        var expected = new Health("UP");

        // when
        var actual = RestClient.create("http://localhost:" + managementPort)
                .get()
                .uri("/actuator/health")
                .retrieve()
                .body(Health.class);

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private record Health(String status) {}
}
