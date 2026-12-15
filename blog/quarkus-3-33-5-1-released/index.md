# Quarkus 3.33.5.1 released - LTS emergency release

Today, we released Quarkus 3.33.5.1, an emergency release for the 3.33 LTS stream.

This release fixes the following CVEs, both rated critical:

- [CVE-2026-121844](https://nvd.nist.gov/vuln/detail/CVE-2026-121844) - Quarkus Vert.x HTTP and Quarkus Keycloak Authorization: Authorization bypass via path normalization discrepancy with encoded slashes and matrix parameters
- [CVE-2026-121840](https://nvd.nist.gov/vuln/detail/CVE-2026-121840) - Quarkus Vert.x HTTP: Authorization bypass via incorrect merging of overlapping path-based HTTP security policies

Both issues could allow an unauthenticated remote attacker to reach endpoints that are protected by path-based authorization only.

We recommend that all users of the 3.33 LTS stream upgrade as soon as possible.

## Am I affected?

In the 3.33 stream, Quarkus 3.33.2.1 to 3.33.5 are affected.

These issues affect applications that secure Quarkus REST endpoints **exclusively** by matching the request path, in one of the following ways:

- **Keycloak policy enforcer** (`quarkus-keycloak-authorization`) - Applications relying on the Keycloak policy enforcer alone to protect their Quarkus REST endpoints are affected by CVE-2026-121844. No specific configuration is required.
- **HTTP permissions defined in the configuration** (`quarkus.http.auth.permission.*`) - Applications are affected by CVE-2026-121844 and CVE-2026-121840 when their configuration contains a permit policy that is restricted to specific HTTP methods (i.e. a `permit` permission with a `methods` property), next to the permissions that require authentication or roles.

Endpoints secured with security annotations on the resource classes or methods (`@RolesAllowed`, `@Authenticated`, `@PermissionsAllowed`) are **not** affected: these checks are performed on the method that is actually invoked.

## Mitigation

The only mitigation we recommend is to update to Quarkus 3.33.5.1.

Quarkus 3.33.5.1 only contains the fixes for these two issues and nothing else, to make the update as safe and easy as possible.

## Behavior change

To fix these issues at the root, when a Quarkus security extension is present, Quarkus now rejects requests with an ambiguous path with an HTTP 400 status, before authentication and authorization.

A request path is considered ambiguous when removing its matrix parameters or percent-decoding it produces a `.` or `..` segment, a backslash or a NUL character, or when it combines an encoded slash (`%2F`) with matrix parameters.

HTTP clients do not send such paths for regular requests, so most applications will not notice any difference. If your application accepts backslashes in path parameters (e.g. Windows file paths), pass these values as query parameters or in the request body instead.

Apart from that, it should be a safe upgrade for anyone already using 3.33.

## Other streams

Quarkus 4.0 is also affected by these issues. An emergency release for 4.0 is coming shortly and will be announced separately.

## Update

To update to Quarkus 3.33, we recommend updating to the latest version of the Quarkus CLI and run:

```bash
quarkus update --stream=3.33
```

Note that `quarkus update` can update your applications from any version of Quarkus (including 2.x) to Quarkus 3.33.

## Full changelog

You can get [the full changelog of 3.33.5.1 on GitHub](https://github.com/quarkusio/quarkus/releases/tag/3.33.5.1).

## Come Join Us

We value your feedback a lot so please report bugs, ask for improvements... Let's build something great together!

If you are a Quarkus user or just curious, don't be shy and join our welcoming community:

- provide feedback on [GitHub](https://github.com/quarkusio/quarkus/issues);
- craft some code and [push a PR](https://github.com/quarkusio/quarkus/pulls);
- discuss with us on [Zulip](https://quarkusio.zulipchat.com/) and on the [mailing list](https://groups.google.com/d/forum/quarkus-dev);
- ask your questions on [Stack Overflow](https://stackoverflow.com/questions/tagged/quarkus).
