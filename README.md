# NailStudio backend

Spring Boot 4 and Java 21 REST API for the NailStudio store.

## Local setup

1. Install and start MySQL Server. NailStudio uses its own MySQL database named `nailstudio`, separate from ProStock. The default JDBC URL creates that database on first startup when the configured MySQL user has permission; Hibernate creates or updates the tables. No H2 data is migrated automatically.
2. Set `APP_JWT_SECRET` to a Base64-encoded random key of at least 32 bytes, either as an environment variable or in a local `src/main/resources/secrets-local.properties` file in the backend root (`app.jwt.secret=...`). That local file is git-ignored. Set `ADMIN_EMAILS` and optionally `SELLER_EMAILS`; register accounts with those emails and sign in with their passwords to bootstrap the roles. Administrators can then create staff accounts and assign roles in the panel.
3. Set `FLOW_API_KEY`, `FLOW_SECRET_KEY`, `NAILSTUDIO_PUBLIC_URL`, and `NAILSTUDIO_FRONTEND_URL` to enable checkout. Without Flow credentials, checkout returns HTTP 503 and does not simulate payment.
4. Configure Gmail SMTP for password recovery. The sender and SMTP username default to `nailsstudio426@gmail.com`; create a Google App Password with two-step verification enabled and set it as `MAIL_PASSWORD`. `MAIL_HOST` defaults to `smtp.gmail.com`, `MAIL_PORT` to `587`, and `MAIL_FROM` can override the sender. Do not commit the app password or paste it into chat.
5. Configure `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` for your MySQL server if the defaults do not match your local setup. Run `.\mvnw.cmd spring-boot:run`.

For local development, set `NAILSTUDIO_FRONTEND_URL=http://localhost:5173` so recovery emails point to the local frontend; deployed environments should use the public frontend URL.

The default connection is `jdbc:mysql://localhost:3306/nailstudio?createDatabaseIfNotExist=true&serverTimezone=UTC`, with local defaults `root` and an empty password. For deployment, provide a dedicated MySQL user and a strong password through environment variables; do not point NailStudio at ProStock's schema. H2 is used only for isolated tests and is not included in the running application.

For a frontend hosted on a different site than the API, use HTTPS and configure `AUTH_COOKIE_SECURE=true` and `AUTH_COOKIE_SAME_SITE=None`. The API allows credentials only from the configured CORS origin patterns; keep that list restricted to trusted frontends.

The default Flow endpoint is `https://sandbox.flow.cl/api`. Use `FLOW_API_URL=https://www.flow.cl/api` only with production credentials and a public HTTPS backend. Keep all credentials in the server environment.

## Store API

- Public catalog: `GET /api/v1/services`, `GET /api/v1/categories`, `GET /api/v1/promotions`.
- Account registration and sign-in: `POST /api/v1/clientes` (also `POST /api/clientes`) and `POST /api/v1/clientes/login`. Registration validates required fields, email domains (`duoc.cl`, `profesor.duoc.cl`, `gmail.com`), Chilean RUN check digit, birth date, and the studio's service communes.
- Account session and logout: `GET /api/v1/clientes/session` and `POST /api/v1/clientes/logout`. Sign-in sets an `HttpOnly` JWT cookie.
- Password recovery: `POST /api/v1/clientes/password-recovery` sends a time-limited, one-use link; `POST /api/v1/clientes/password-reset` accepts its token and the new password. Reset tokens are stored hashed and expire after 30 minutes by default.
- Authenticated customer cart: `GET`, `PUT`, and `DELETE /api/v1/cart`. The cart stores service identifiers per customer; current service names and prices are read from the catalog.
- Contact messages: `POST /api/contacto` (also `POST /api/v1/contacto`) validates name, email, phone, subject, and message, then stores the request in the NailStudio MySQL database. `GET /api/v1/contacto` is administrator-only.
- Appointment checkout: `POST /api/v1/reservations` requires a service date and one of the offered appointment times; `GET /api/v1/reservations/availability?date=YYYY-MM-DD&serviceIds=id1,id2` returns available times for the selected services; `GET /api/v1/reservations/{id}` returns the requested slot. The shared studio agenda blocks overlapping paid bookings according to their service durations, and cancelled bookings no longer occupy a time. There is no delivery or shipping workflow. Reservations remain pending studio confirmation. Flow callbacks are under `/api/v1/payments/flow`.
- Administration: `/api/v1/admin/users` provides administrator-only persistent user CRUD; user passwords are BCrypt-hashed and roles/status are stored in the NailStudio MySQL database. Administrators manage reservation statuses using `PUT /api/v1/reservations/{id}/status`. Sellers can read services and reservations but have no write permission for catalog, accounts, or appointments.
- Catalog and reservation administration require an administrator JWT. Cart endpoints require a customer JWT.

The store currently serves La Florida and nearby communes in the Metropolitan Region: La Florida, Macul, Peñalolén, San Joaquín, La Granja, Puente Alto, and San José de Maipo.

Checkout totals are calculated from stored service prices. Flow payment confirmation is verified against Flow before payment status is updated. Only paid reservations occupy appointment times; payment does not confirm an appointment, which still requires studio confirmation. The appointment agenda is the NailStudio adaptation of the evaluation's product/inventory requirement; it tracks service capacity, not physical product stock. The initial administrator is bootstrapped when an account matching `ADMIN_EMAILS` signs in with its password; later staff accounts are managed by the administrator and can authenticate with their assigned passwords.
