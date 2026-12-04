Expose shared REST create and replace endpoints for `Photo` and `Note` documents. Photos require a file of at most
two bytes; notes have a title and no file. Use Prefab's generated services and controllers, not handwritten endpoints.
Document the note title on its create operation as `Note title` with example `Memo` in the OpenAPI schema.
