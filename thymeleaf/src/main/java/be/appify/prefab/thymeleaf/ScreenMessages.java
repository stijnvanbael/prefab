package be.appify.prefab.thymeleaf;

import org.springframework.context.MessageSource;

import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Helpers for checking translations required by generated screen metadata. */
public final class ScreenMessages {
    private ScreenMessages() {
    }

    /**
     * Finds missing messages for a screen's generated labels and enum choices.
     *
     * @param manifest the generated screen manifest
     * @param messages the application's message source
     * @param locale   the locale to check
     * @return missing keys in deterministic order
     */
    public static Set<String> missingTranslations(
            ScreenTemplateManifest manifest,
            MessageSource messages,
            Locale locale
    ) {
        return missingTranslations(manifest.messageKeys(), messages, locale);
    }

    /**
     * Finds missing messages from an explicit set of required keys, useful for checking help keys as well.
     *
     * @param requiredKeys message keys required by the application
     * @param messages     the application's message source
     * @param locale       the locale to check
     * @return missing keys in deterministic order
     */
    public static Set<String> missingTranslations(
            Set<String> requiredKeys,
            MessageSource messages,
            Locale locale
    ) {
        var missing = new TreeSet<String>();
        requiredKeys.stream()
                .filter(key -> messages.getMessage(key, null, null, locale) == null)
                .forEach(missing::add);
        return java.util.Collections.unmodifiableSet(missing);
    }
}
