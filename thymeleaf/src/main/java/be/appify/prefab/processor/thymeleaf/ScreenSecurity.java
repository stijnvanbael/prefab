package be.appify.prefab.processor.thymeleaf;

final class ScreenSecurity {
    private static final boolean AVAILABLE = isAvailable();

    private ScreenSecurity() {
    }

    static boolean available() {
        return AVAILABLE;
    }

    private static boolean isAvailable() {
        try {
            Class.forName("org.springframework.security.access.prepost.PreAuthorize");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
