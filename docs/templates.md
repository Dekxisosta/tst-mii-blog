# Templates: what the web controllers provide

Every form uses `th:action`, so the CSRF token is added automatically. Records work as form
objects.

## All pages

- Optional flash attributes `successMessage` and `errorMessage` (String) are shown above the page,
  as wide as its content. For that, `<main>` carries `page-narrow` on narrow pages.
- The navigation reads the security context: the admin link needs the authority `ROLE_ADMIN`.
  Log out posts to `/logout`.
- The site name comes from `mii.site.name` (default `mii-blog`).
- `/css/**`, `/vendor/**`, `/favicon.svg` and `/error` must be reachable without login.
- No template has inline scripts or styles. htmx is configured by a meta tag to work without eval
  or injected tags, so `default-src 'self'` is enough for these pages.

## Pages

| View | Model attributes | Form object and fields | Posts to |
| --- | --- | --- | --- |
| `account/register` | `registerForm` | `registerForm`: `username`, `email`, `password` | `/register` |
| `account/check-email` | `email` (optional) | | |
| `account/login` | `loginError` (optional String) | no object: `login`, `password` | `/login` |
| `account/verify-email` | `verifyEmailForm` | `verifyEmailForm`: `token` (hidden) | `/verify-email` |
| `account/verify-email-result` | `verified` (boolean) | | |
| `account/forgot-password` | `forgotPasswordForm` | `forgotPasswordForm`: `email` | `/forgot-password` |
| `account/forgot-password-sent` | | | |
| `account/reset-password` | `resetPasswordForm`, or `invalidToken=true` | `resetPasswordForm`: `token` (hidden), `password` | `/reset-password` |
| `account/profile` | `profile`, `profileForm` | `profileForm`: `displayName`, `bio` | `/profile` |
| `admin/users` | `users`, `currentUserId`, `roles` | see below | `/admin/users/{id}?page=n` |
| `error` | `status` (set by Spring Boot) | | |

- `login`: Spring Security handles the post, so set `usernameParameter("login")`. Without
  `loginError`, `?error` shows a generic message. `?logout` shows a confirmation.
- Validation errors: return the same view with the `BindingResult`. Field errors appear under the
  field and in a summary; errors added with `reject(...)` appear in the summary only.
- The summary shows `Label: message` and links to the field, so write messages that read well
  after a label. Errors on the hidden `token` field and `reject(...)` errors show the message alone.
- Messages start in lower case when they complete a label ("must not be blank"); the templates add
  the capital where a message is shown alone. The summary follows the order of the labels map, so
  list the fields there in form order.
- Passwords are never written back into the page.
- `profile`: `username`, `email`, `role` and `createdAt` (`Instant`), as in the API `Profile`.

## Admin user list

- `users`: `content`, `page` (zero based) and `totalPages`, as in the API page. Each entry has
  `id`, `username`, `email`, `displayName`, `role`, `enabled` and `emailVerified`.
- `currentUserId`: the signed-in admin's id, same type as `id`. That row has no controls.
- `roles`: `Role.values()`.
- Pagination links are `GET /admin/users?page=n`.
- Each row has two forms posting to `/admin/users/{id}`. One sends `role`, the other sends
  `enabled` (`true` or `false`), so both parameters are optional. Redirect back to
  `/admin/users?page=n` with a flash message.

## Previewing

`./mvnw -q test -Dtest=TemplateRenderingTest` writes the rendered pages to `target/preview`.
