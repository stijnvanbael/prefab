Members of a club are registered with `POST /members` (aggregate `com.example.members.Member`). Their responses, from
both `GET /members/{id}` and `GET /members`, currently contain `riskScore`.

The risk score is for internal use only and must not leave the server through any response. It must still be stored,
and `POST /members/{id}/review` must still flag members with a score of 50 or more (`flagged` becomes `true`).
Clients can neither set nor read the score; new members get 10 when their email ends with `@example.com`, otherwise 50.
