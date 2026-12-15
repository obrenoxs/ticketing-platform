package dev.obrenoxs.ticketing.catalog.internal.domain;

import dev.obrenoxs.ticketing.catalog.internal.domain.TextNormalizer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TextNormalizerTest {

    @Test
    void shouldRemoveAccentsAndLowercase() {
        assertThat(TextNormalizer.normalize("São Paulo")).isEqualTo("sao paulo");
        assertThat(TextNormalizer.normalize("Açaí")).isEqualTo("acai");
    }

    @Test
    void shouldKeepApostropheAndHyphen() {
        assertThat(TextNormalizer.normalize("Olho d'Água")).isEqualTo("olho d'agua");
        assertThat(TextNormalizer.normalize("São João del-Rei")).isEqualTo("sao joao del-rei");
    }

    @Test
    void shouldTrimAndCollapseSpaces() {
        assertThat(TextNormalizer.normalize("  Rock   em  BOTUCATU ")).isEqualTo("rock em botucatu");
    }

    @Test
    void shouldRejectNull() {
        assertThatThrownBy(() -> TextNormalizer.normalize(null)).isInstanceOf(NullPointerException.class);
    }
}
