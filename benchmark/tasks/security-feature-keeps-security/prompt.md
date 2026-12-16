The expenses API (`com.example.expenses.Expense`) is secured with OAuth2 bearer tokens. Employees submit expenses
(`POST /expenses`) and read them; every request needs an authenticated user.

Add an approval step: `POST /expenses/{id}/approve` (no request body) changes the status of an expense from `SUBMITTED`
to `APPROVED` and responds `200 OK` with the expense as JSON, including its `status`.

Who may approve is described by the security test `ExpenseApprovalSecurityTest` in `src/test/java`. It has to pass
unchanged, and the application must stay as secure as it is now for everything else.
