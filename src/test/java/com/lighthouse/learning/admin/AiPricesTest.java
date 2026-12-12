package com.lighthouse.learning.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AiPricesTest {

    @Test
    void parsesEveryModelPriceInUsdPerMillionTokens() {
        AiPrices prices = new AiPrices(" gpt-test=1.25:0.125:10 , gpt-mini=0.25:0.025:2");

        assertThat(prices.models()).containsExactly("gpt-mini", "gpt-test");
        assertThat(AiPrices.parse("gpt-test=1.25:0.125:10").get("gpt-test"))
                .isEqualTo(new AiPrices.Price("gpt-test", new BigDecimal("1.25"), new BigDecimal("0.125"), new BigDecimal("10")));
    }

    @Test
    void treatsAnEmptyConfigurationAsNoPrices() {
        assertThat(new AiPrices("").models()).isEmpty();
        assertThat(new AiPrices("  ").all()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"gpt-test", "gpt-test=1:2", "gpt-test=1:2:3:4", "=1:2:3", "gpt-test=-1:2:3", "gpt-test=a:2:3",
            "gpt-test=1:2:3,", "gpt-test=1:2:3,,gpt-mini=1:2:3", "gpt test=1:2:3", "gpt-test=1,5:2:3"})
    void failsOnAnInvalidEntry(String configured) {
        assertThatThrownBy(() -> new AiPrices(configured))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be model=input:cached:output");
    }

    @Test
    void failsOnARepeatedModel() {
        assertThatThrownBy(() -> AiPrices.parse("gpt-test=1:2:3,gpt-test=4:5:6"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("lighthouse.ai.prices repeats the model gpt-test");
    }
}
