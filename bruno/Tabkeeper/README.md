# Tabkeeper Bruno collection

Open `opencollection.yml` in Bruno. Both transports include a self-contained, numbered
26-request `Workflow` folder, plus individual requests for manual exploration.

## Prerequisites

- Build and start the current application, not older pre-auth containers.
- Configure the shared JWT secret and both machine credentials/digests as described in
  [the authentication guide](../../docs/authentication.md#8-configuration-and-provisioning).
  Expense operations need Expense Service's machine credential for membership lookups;
  notifications need Notification Service's credential for recipient/group lookups.
- REST uses `https://localhost:8443`. Run `docker/tls/generate-certs.sh` once, then in Bruno's
  Preferences → Certificates enable verification and set the custom CA certificate to
  `docker/tls/certs/ca.crt` (see [HTTPS](../../docs/https.md)). gRPC uses the `urlUserService`, `urlGroupService`,
  and `urlExpenseService` folder variables, defaulting to localhost ports 9090–9092.

## Full workflows

Run only one transport's Workflow folder, in numbered order. Do not run the entire
collection. The other folders are individual requests, not ordered scenarios.

- [REST workflow](REST%20%28Gateway%29/Workflow/README.md): interactive or HTTP runner/CLI.
- [gRPC workflow](GRPC%20%28Microservices%29/Workflow/README.md): interactive requests using
  a Bruno version supporting gRPC scripts. Runner/CLI support is not assumed.

Each workflow creates fresh Alice/Bob accounts with unique emails, captures their IDs
and emails, and logs them in separately. The demo password is `WorkflowPassword123!`;
it is only for these disposable local accounts.

| Steps | Action | Identity |
|---|---|---|
| 01–02 | Register Alice and Bob | Public |
| 03–04 | Log in separately; capture each session | Own email/password |
| 05–07 | Create group, find Bob by exact email, invite Bob | Alice |
| 08–10 | Read/accept Bob's invitation; check membership | Bob |
| 11 | Create Alice-paid expense | Alice |
| 12–15 | Expense reads and initial balance | Alice/Bob, explicitly selected per request |
| 16 | Report Bob's repayment to Alice | Bob |
| 17–20 | Repayment reads and remaining balance | Alice/Bob, explicitly selected per request |
| 21–22 | Refresh both sessions; replace both token pairs | Own refresh credential |
| 23–24 | Read each user's own profile using refreshed tokens | Alice, then Bob |
| 25–26 | Log out each refreshed session and clear its local tokens | Own refresh credential |

The original financial assertions remain: Alice pays 100 USD, shares are 60/40,
Bob owes Alice 40 USD, and Bob's 10 USD repayment leaves 30 USD with its source allocation.

## Runtime variables and manual requests

Requests consistently use:

- `aliceUserId`, `aliceEmail`, `aliceAccessToken`, `aliceRefreshToken`.
- `bobUserId`, `bobEmail`, `bobAccessToken`, `bobRefreshToken`.
- `groupId`, `invitationId`, `expenseId`, `repaymentId`.

Protected requests explicitly select Alice's or Bob's bearer token. No global access
token is inherited by registration/login/refresh/logout. Owner, payer, inviter, and
reporter IDs must match the selected token. Invitation reads/acceptance use Bob.
Full profile/group-list reads are self-scoped. Exact-email lookup returns only ID/name.

The first workflow request clears previous runtime variables, including credentials.
Run workflows serially: REST and gRPC share the collection's runtime variable names.
Do not run both workflows concurrently or interleave their steps.

For manual exploration, run workflow steps 01–04 to populate accounts and sessions,
then use individual requests. Alternatively use `Users/Create User` (Alice) and
`Users/Create Bob`, or their `User Service` gRPC equivalents, then the named login
requests in `Auth` / `Auth Service`. Creation requests capture new resource IDs.
Create the group/invitation as Alice, then read/accept the invitation as Bob before
creating expenses/repayments.

After a complete workflow, tokens have been cleared. Use the individual `Login Alice`
and `Login Bob` requests to resume; their captured emails/IDs remain available. Refresh
requests always store the replacement credentials. Never manually resend a consumed
refresh token: replay revokes that session. Long interactive pauses may require refresh
before protected steps (default access-token lifetime: 15 minutes). A missing or invalid
token returns 401 / gRPC UNAUTHENTICATED. The wrong identity/resource scope returns
403 / PERMISSION_DENIED. Request body actor IDs do not switch authenticated identity.

## Optional machine authentication

`GRPC (Microservices)/Auth Service/AuthenticateService` accepts local
`serviceClientId` and `serviceClientSecret` variables and captures `serviceAccessToken`.
Use Bruno's local secret-variable storage for real credentials; never commit or export them.
Machine authentication is not part of the user workflows and has no REST endpoint.

To inspect receiver policies, explicitly replace an individual lookup's bearer token
with `{{serviceAccessToken}}`:

- `notification-service`: User `GetUser` and Group `GetGroup`.
- `expense-service`: Group `GetGroup` only.
- All other protected machine RPCs, including financial calls and invitee lookup, deny access.

These are machine lookup grants and do not impersonate users. No machine secret or signing
key belongs in a user login request.

## Verification scope

YAML/payload parsing, JavaScript syntax, explicit auth attachment, proto-file references,
and sequential variable handoffs can be checked without a live stack. They do not prove
live Bruno script lifecycle behavior or the end-to-end permission matrix. Use the current
containers and run the workflows to verify actual HTTP/gRPC execution and notification delivery.
