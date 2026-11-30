package be.appify.prefab.thymeleaf;

/** Implemented by generated screen controllers to describe their valid template overrides. */
public interface ScreenTemplateProvider {
    /** The screen names, kinds, fields and types generated for this controller. */
    ScreenTemplateManifest templateManifest();
}
