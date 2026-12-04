The application has `prefab-rest` and security on its dependency and processor paths. `Shape` has two variants,
`Circle` and `Rectangle`, whose create and resize operations share their respective REST endpoints.
Each endpoint includes a `{region}` path placeholder. Declare `region` as a shared service key with `@ServiceKey`;
REST binds it from the route without adding it to the JSON request bodies.

- Select REST on the aggregate, but make its operations internal by default.
- Expose the `Circle` create and resize operations through REST, restricted to the `ADMIN` role.
- Keep the `Rectangle` operations off HTTP while retaining their generated shared-service methods.
- Do this declaratively; do not write controllers or replace generated application types.
