package dev.stablecoin.agent.ingester.api.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class OfficialSourceTest {

    @Test
    void shouldKeepSlugAsId() {
        // when
        var actual = new OfficialSource("eu-cellar");

        // then
        assertThat(actual.id()).isEqualTo("eu-cellar");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void shouldRejectMissingId(String id) {
        // when/then
        assertThatThrownBy(() -> new OfficialSource(id))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Official source id must not be blank, but was: " + (id == null ? "null" : "'" + id + "'"));
    }
}
