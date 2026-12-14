package be.appify.prefab.openapi;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for the default OpenAPI documentation.
 */
@ConfigurationProperties(prefix = "prefab.openapi")
public class OpenApiProperties {

    /** Title of the generated OpenAPI document. */
    private String title = "API Documentation";
    /** Description of the generated OpenAPI document. */
    private String description = "";
    /** API version of the generated OpenAPI document. */
    private String version = "1.0.0";

    /**
     * Returns the API title.
     *
     * @return the title
     */
    public String getTitle() {
        return title;
    }

    /**
     * Sets the API title.
     *
     * @param title
     *         the title to set
     */
    public void setTitle(String title) {
        this.title = title;
    }

    /**
     * Returns the API description.
     *
     * @return the description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Sets the API description.
     *
     * @param description
     *         the description to set
     */
    public void setDescription(String description) {
        this.description = description;
    }

    /**
     * Returns the API version.
     *
     * @return the version
     */
    public String getVersion() {
        return version;
    }

    /**
     * Sets the API version.
     *
     * @param version
     *         the version to set
     */
    public void setVersion(String version) {
        this.version = version;
    }
}
