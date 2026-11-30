package be.appify.prefab.thymeleaf;

/**
 * A message that the next screen shows once, after a successful operation (post/redirect/get).
 *
 * @param text the message
 */
public record FlashMessage(String text) {

    /** The name under which the message is stored in the flash scope and the model of the next screen. */
    public static final String ATTRIBUTE = "flash";
}
