# Ration Portal Version 2 audit

This records the source review against main at d9cf143. Browser and database verification are tracked separately from source findings.

## User blockers

- `frontend/pages/apply-ration-card.html` and `backend/src/main/java/com/rationportal/controller/RationCardApplicationController.java` require a type before submission even when a citizen needs help identifying it.
- `frontend/pages/admin-portal.html` and `backend/src/main/java/com/rationportal/service/RationCardIssuanceService.java` have no review-time type assignment.
- `frontend/js/auth-guard.js` and `backend/src/main/java/com/rationportal/security/ApprovedCitizenAccessFilter.java` broadly gate navigation and API access by card approval.
- `frontend/pages/transparency.html` links from the public homepage but demands sign-in and calls a dashboard URL the API does not map.

## UI and design

- `frontend/css/theme.css` sets a full-width maroon background on the homepage heading and overlays several legacy palettes on form fields.
- `frontend/css/harvest.css` and `frontend/js/ration-theme.js` add decorative bands and use a concealed checkbox for the menu.
- `frontend/pages/applications.html`, `family.html`, `distribution.html`, `ration-card.html`, `transparency.html`, `admin-portal.html`, `grievance-dashboard.html` and `fps-records.html` each render their own loading state.
- `frontend/pages/about.html`, `terms.html` and `privacy.html` lack source-derived update dates.

## Accessibility

- `frontend/pages/register.html`, `register-password.html`, `login.html` and `grievance.html` use competing consent controls with inconsistent checked and focus states.
- `frontend/pages/register-password.html` and `reset-password.html` resize password icons independently. `frontend/js/ration-theme.js` adds another toggle implementation on selected login pages.
- `frontend/index.html` provides a skip link, but the page shell does not provide it consistently.
- `frontend/tests/ui.spec.cjs` checks layout and console errors. The existing coverage does not assert form interaction, authenticated navigation, or contrast.

## Security

- `backend/src/main/java/com/rationportal/config/SecurityConfig.java` disables CSRF and shares origin configuration with `CorsConfig.java`.
- `backend/src/main/java/com/rationportal/security/JwtAuthenticationFilter.java`, `frontend/js/auth-guard.js` and login pages use bearer tokens in browser storage. A cookie cutover must account for the separate Render origins.
- `backend/src/main/java/com/rationportal/controller/AuthController.java` stores raw reset tokens and exposes some authentication errors to clients.
- `backend/src/main/java/com/rationportal/config/PasswordConfig.java` uses the default bcrypt cost. Admin sign-in has no configurable second factor.
- `backend/src/main/java/com/rationportal/controller/RationCardImportController.java` accepts multipart CSV, while its content and request limits need stronger validation.
- `backend/src/main/resources/application.properties` needs explicit production error, multipart and logging settings.
- `backend/src/main/resources/db/migration/` has no row-level policies. The app uses a shared database identity and needs request identity propagated into transactions before RLS can be enforced safely.
- `render.yaml` publishes the entire frontend tree with cache headers. Backups and authoring scripts are inside that tree.
- Repository/service queries reviewed use ORM or bound JDBC parameters. Mail calls use fixed HTTPS destinations. No webhook handler was found in the initial source inventory.
- The initial tracked-path history scan found only `.env.example` among environment files. A full history scan and hosting configuration review are separate verification tasks.

## Code quality and dead code

- `frontend/index.html.before-*` and `frontend/js/i18n.js.before-unicode-repair` duplicate runtime sources under the static publish path.
- `frontend/config.js`, `frontend/js/config.js`, and page-local scripts repeat service configuration and authentication state logic.
- `database/schema.sql`, `neon-schema.sql` and `backend/src/main/resources/db/migration/` contain overlapping schema definitions. Flyway is the migration path and needs to be the source for rollout verification.

## Implementation sequence

1. Remove the application type gate and unblock navigation while preserving role and record checks.
2. Fix the shared dashboard, checkbox and password controls.
3. Add shared usability features and connect loading states to actual work.
4. Harden API, deploy and database configuration, then run desktop/mobile and backend checks before promotion.
