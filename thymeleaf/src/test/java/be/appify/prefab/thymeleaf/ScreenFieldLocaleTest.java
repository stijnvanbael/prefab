package be.appify.prefab.thymeleaf;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class ScreenFieldLocaleTest {
    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void formatsNumbersUsingTheRequestLocale() {
        LocaleContextHolder.setLocale(Locale.GERMANY);

        assertThat(ScreenField.number("price", new BigDecimal("1234.50")).text()).isEqualTo("1.234,50");
    }

    @Test
    void formatsDatesUsingTheRequestLocale() {
        LocaleContextHolder.setLocale(Locale.FRANCE);
        var date = LocalDate.of(2026, 12, 31);

        assertThat(ScreenField.dateTime("arrival", date).text())
                .isEqualTo(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.FRANCE).format(date));
    }

    @Test
    void enumValuesUseTheDocumentedMessageKey() {
        assertThat(ScreenField.enumeration("status", ExampleStatus.ACTIVE).valueKey())
                .isEqualTo("prefab.enum.%s.ACTIVE.label".formatted(ExampleStatus.class.getCanonicalName()));
    }

    private enum ExampleStatus {
        ACTIVE
    }
}
