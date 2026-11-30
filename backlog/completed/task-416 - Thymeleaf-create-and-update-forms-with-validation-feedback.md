---
id: TASK-416
title: Thymeleaf create and update forms with validation feedback
status: Done
assignee: []
created_date: '2026-11-29 12:00'
updated_date: '2026-11-30 16:00'
labels:
  - frontend
  - thymeleaf
  - feature
milestone: m-9
dependencies:
  - TASK-414
  - TASK-415
priority: high
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Generate forms from the request records of `@Create` and `@Update` operations, and actions for the remaining
operations.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Create and update forms are generated from request records, including nested records, lists, enums, dates and binary uploads
- [x] #2 Bean Validation constraints are reflected in the inputs, and server-side validation errors are shown per field and per form without losing input
- [x] #3 `Reference` inputs use `@Autocomplete` endpoints when available and a select otherwise
- [x] #4 `@Update` operations without input render as actions; `@Delete` asks for confirmation
- [x] #5 `ViewOf` forms (`@ViewOf` + `@Create`) and `ViewCommands` render as forms too
- [x] #6 Successful operations redirect (post/redirect/get) with a flash message
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Follow [decision-017](../decisions/decision-017%20-%20Thymeleaf-generated-frontend.md): shared templates render generated request metadata; no aggregate-specific HTML is generated. Bind create/update posts to the operation input and invoke the generated service directly. Service-level validation from TASK-425 is authoritative; map its constraint violations to field/form feedback while redisplaying submitted values. Use ordinary POST/redirect/GET and do not require JavaScript. Reference pickers must obey the same operation authorization and tenant scope as other frontend routes.
<!-- SECTION:NOTES:END -->

## Implementation Notes

<!-- SECTION:IMPLEMENTATION_NOTES:BEGIN -->
- Forms are built from the **request record** of an operation, not from generated HTML. `FormBuilder` reflects over the
  record (components, generic types, constraint annotations of the accessors) and produces a frontend-owned `FormField`
  tree; `FormBinder` turns the submitted text back into the record. Both are runtime code in `prefab-thymeleaf`, so a new
  parameter shows up as a new input and nothing is regenerated per aggregate (decision-017).
- Generated code (`FormHandlers`, `ScreenForm`, called from `ScreenControllerWriter`) stays thin: per form a
  `FormDefinition` constant (request type, title, `@Doc`/`@Example` hints, which fields are references, file rules) and
  handlers `show*` / `submit*` (create, update), `run*` (action, delete) and `confirm*` (delete). The handler body is
  `forms.page(...).submit(exchange, request -> { service call; return redirect })`; `FormPage` binds, validates, calls the
  service and answers with a redirect or the form again.
- Routes: create `GET|POST /new` (`/new/{name}` when an aggregate has several `@Create`), update `GET|POST /{id}/{command}`,
  action `POST /{id}/{command}`, delete `GET /{id}/delete` (confirmation page, no JavaScript) and `POST`. Child aggregates
  keep the parent path and the `belongsToParent` guard. Each handler carries the `@PreAuthorize` of its operation; the
  update form that is prefilled also needs the read access of the item (`FormHandlers.both`).
- Validation: `Validator.validate(request)` runs in `FormPage` because generated services are not validated yet
  (TASK-425). `FormErrors` maps violation paths (`lines[0].sku`, and `create.request.name` once services validate) to
  input paths, so a `ConstraintViolationException` of the service reaches the same inputs. `BadRequestException` and
  `ConflictException` messages become form-wide problems (422, 409). `@FileSize`, `@ContentType` and `@NotNull` of a
  `Binary` parameter sit on the operation parameter, not on the request record, so the processor copies them into the
  `FormDefinition` (`withUpload`) and `UploadRule` checks them on submit; TASK-425 should move this to the service.
- Rejected forms answer `422`, keep every submitted value (the binder renumbers list rows, so errors line up with rows),
  list an error summary with links to the inputs and set `aria-invalid` / `aria-describedby`. Lists work without
  JavaScript: one empty row is shown, "Add another" re-renders with one more, empty rows are dropped on save.
- PRG: success redirects with a `FlashMessage` in the flash scope, rendered once by the layout (`fragments/flash`).
  `th:action` makes Spring Security add the CSRF token (TASK-421 owns the rest).
- References (**AC #3 is met by the select only**): the controller of an aggregate with a list implements `ReferenceChoiceProvider` (carrying the list's
  `@PreAuthorize`) and `ReferenceChoices` asks it, like `ChildSections`; an access-denied provider means a text input for
  the id. The label is `name`, `title` or `label` (TASK-420 replaces the convention). **Deviation from AC #3:**
  `@Autocomplete` answers distinct values of a field, not ids, so it cannot identify a referenced aggregate; reference
  inputs are selects (max 200 instances) with the id input as fallback.
- Prefill reads `getById` and only the fields of the detail screen (`READABLE`), so `@Omit` fields are never copied into a
  form. A form with only a file input is not prefilled.
- `@ViewOf` + `@Create` forms and `ViewCommands` with a record body get forms at their own route (`/ui/{plural of the
  type}`) and redirect to the aggregate's screens. Commands with scalar bodies (`create(String name)`) and operations with
  REST path keys get no form.
- Tests: `FormScreenTest` (29, MockMvc over the generated controllers of the fixtures `Product`, `Booking`,
  `CategoryForm`, `CategoryEditor`), runtime unit tests (`FormBinderTest`, `FormValuesTest`, `FormErrorsTest`,
  `UploadRuleTest`, `ReferenceChoicesTest`) and generation tests. A throwaway build of the showcase with the module and
  Spring Security on the classpath generated and compiled the forms with the real `@PreAuthorize` expressions. Benchmark
  task `thymeleaf-forms`; docs: feature guide 7.22, generated artefacts 6.16, cheat sheet row, recipe `thymeleaf-forms`.
- Follow-ups: hiding actions the user may not run and links to the forms of `ViewCommands` from the aggregate's detail
  screen (TASK-417/TASK-421), labels and display fields (TASK-420), upload checks in the service (TASK-425), forms for
  polymorphic aggregates (TASK-435).
<!-- SECTION:IMPLEMENTATION_NOTES:END -->
