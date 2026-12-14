# NailStudio backend

Spring Boot 4 and Java 21 REST API for the NailStudio store.

## Local setup

1. Install and start MySQL Server. NailStudio uses its own MySQL database named `nailstudio`, separate from ProStock. The default JDBC URL creates that database on first startup when the configured MySQL user has permission; Hibernate creates or updates the tables. No H2 data is migrated automatically.
2. Set `APP_JWT_SECRET` to a Base64-encoded random key of at least 32 bytes, either as an environment variable or in a local `src/main/resources/secrets-local.properties` file in the backend root (`app.jwt.secret=...`). That local file is git-ignored. Set `ADMIN_EMAILS` and optionally `SELLER_EMAILS`; register accounts with those emails and sign in with their passwords to bootstrap the roles. Administrators can then create staff accounts and assign roles in the panel.
3. Set `MERCADOPAGO_ACCESS_TOKEN`, `MERCADOPAGO_WEBHOOK_SECRET`, `NAILSTUDIO_PUBLIC_URL`, and `NAILSTUDIO_FRONTEND_URL` to enable Mercado Pago Checkout Pro. Checkout defaults to Mercado Pago test mode; set `MERCADOPAGO_SANDBOX=false` with production credentials before accepting real payments.
4. Configure Gmail SMTP for password recovery. The sender and SMTP username default to `nailsstudiofull@gmail.com`; create a Google App Password with two-step verification enabled and set it as `MAIL_PASSWORD`. `MAIL_HOST` defaults to `smtp.gmail.com`, `MAIL_PORT` to `587`, and `MAIL_FROM` can override the sender. Do not commit the app password or paste it into chat.
5. Configure `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` for your MySQL server if the defaults do not match your local setup. Run `.\mvnw.cmd spring-boot:run`.

For local development, set `NAILSTUDIO_FRONTEND_URL=http://localhost:5173` so recovery emails point to the local frontend; deployed environments should use the public frontend URL.

The default connection is `jdbc:mysql://localhost:3306/nailstudio?createDatabaseIfNotExist=true&serverTimezone=UTC`, with local defaults `root` and an empty password. For deployment, provide a dedicated MySQL user and a strong password through environment variables; do not point NailStudio at ProStock's schema. H2 is used only for isolated tests and is not included in the running application.

For a frontend hosted on a different site than the API, use HTTPS and configure `AUTH_COOKIE_SECURE=true` and `AUTH_COOKIE_SAME_SITE=None`. The API allows credentials only from the configured CORS origin patterns; keep that list restricted to trusted frontends.

Mercado Pago uses `https://api.mercadopago.com` by default. Configure the webhook secret from the Mercado Pago application settings and register `https://<backend>/api/v1/payments/mercadopago/webhook` for payment notifications. Keep credentials only in the server environment.

## Deploying on Railway

1. Create a Railway project from this GitHub repository and add a MySQL service. Railway will build the backend from the included `Dockerfile` and provide the public HTTPS domain for the backend.
2. In the backend service variables, connect `SPRING_DATASOURCE_URL` to the MySQL service using `jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?serverTimezone=UTC` (replace `MySQL` with the exact Railway service name). Set `SPRING_DATASOURCE_USERNAME` to `${{MySQL.MYSQLUSER}}` and `SPRING_DATASOURCE_PASSWORD` to `${{MySQL.MYSQLPASSWORD}}`.
3. Add `APP_JWT_SECRET` as a Base64-encoded random key of at least 32 bytes. Set `AUTH_COOKIE_SECURE=true`, `AUTH_COOKIE_SAME_SITE=None`, and `APP_CORS_ALLOWED_ORIGIN_PATTERNS` to the exact HTTPS frontend origin (for GitHub Pages, for example, `https://valentina0411005.github.io`).
4. Set `NAILSTUDIO_PUBLIC_URL` to the backend's public HTTPS URL and `NAILSTUDIO_FRONTEND_URL` to the frontend URL. Add `MAIL_PASSWORD` if password-recovery emails should be sent.
5. To accept real payments, set the production Mercado Pago access token and webhook secret, then set `MERCADOPAGO_SANDBOX=false`. The default is test checkout mode; do not use production credentials until sandbox payments and notifications are verified.

Keep all credentials in Railway's service variables, never in GitHub or committed files. A successful deployment still requires supplying the actual database, JWT, SMTP, and Mercado Pago configuration values.

## Store API

- Public catalog: `GET /api/v1/services`, `GET /api/v1/categories`, `GET /api/v1/promotions`.
- Account registration and sign-in: `POST /api/v1/clientes` (also `POST /api/clientes`) and `POST /api/v1/clientes/login`. Registration validates required fields, email domains (`duoc.cl`, `profesor.duoc.cl`, `gmail.com`), Chilean RUN check digit, birth date, and the studio's service communes.
- Account session and logout: `GET /api/v1/clientes/session` and `POST /api/v1/clientes/logout`. Sign-in sets an `HttpOnly` JWT cookie.
- Password recovery: `POST /api/v1/clientes/password-recovery` sends a time-limited, one-use link; `POST /api/v1/clientes/password-reset` accepts its token and the new password. Reset tokens are stored hashed and expire after 30 minutes by default.
- Authenticated customer cart: `GET`, `PUT`, and `DELETE /api/v1/cart`. The cart stores service identifiers per customer; current service names and prices are read from the catalog.
- Contact messages: `POST /api/contacto` (also `POST /api/v1/contacto`) validates name, email, phone, subject, and message, then stores the request in the NailStudio MySQL database. `GET /api/v1/contacto` is administrator-only.
- Appointment checkout: `POST /api/v1/reservations` requires a service date and one of the offered appointment times; `GET /api/v1/reservations/availability?date=YYYY-MM-DD&serviceIds=id1,id2` returns available times for the selected services; `GET /api/v1/reservations/{id}` returns the requested slot. The shared studio agenda blocks overlapping paid bookings according to their service durations, and cancelled bookings no longer occupy a time. There is no delivery or shipping workflow. Reservations remain pending studio confirmation. Mercado Pago payment notifications are received at `/api/v1/payments/mercadopago/webhook`.
- Administration: `/api/v1/admin/users` provides administrator-only persistent user CRUD; user passwords are BCrypt-hashed and roles/status are stored in the NailStudio MySQL database. Administrators manage reservation statuses using `PUT /api/v1/reservations/{id}/status`. Sellers can read services and reservations but have no write permission for catalog, accounts, or appointments.
- Catalog and reservation administration require an administrator JWT. Cart endpoints require a customer JWT.

The store currently serves La Florida and nearby communes in the Metropolitan Region: La Florida, Macul, Peñalolén, San Joaquín, La Granja, Puente Alto, and San José de Maipo.

Checkout totals are calculated from stored service prices. Mercado Pago payment notifications are signature-verified and payment status, reservation reference, currency, and amount are checked against Mercado Pago before updating a reservation. Only paid reservations occupy appointment times; payment does not confirm an appointment, which still requires studio confirmation. The appointment agenda is the NailStudio adaptation of the evaluation's product/inventory requirement; it tracks service capacity, not physical product stock. The initial administrator is bootstrapped when an account matching `ADMIN_EMAILS` signs in with its password; later staff accounts are managed by the administrator and can authenticate with their assigned passwords.
