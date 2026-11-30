-- DEV SEED DATA. Loaded only in the `dev` profile (spring.flyway.locations in application-dev.yml).
--
-- Repeatable migration (R__): Flyway re-runs it whenever this file changes, after all versioned
-- migrations. Every statement is idempotent (ON CONFLICT DO NOTHING / upsert), so re-running is safe.
--
-- Staff cannot sign up (ADR-006), so they are created here directly in auth.users with a KNOWN
-- DEV-ONLY password: password123. Never load this seed anywhere but a local database.
--
-- Result:
--   2 tenants   : ShopKart (shopkart), ABC College (abc-college)
--   3 teams each, categories incl. 'Other' mapped to the fallback team
--   1 admin + 1 member per team, e.g. payments.admin@shopkart.test / password123

-- 1. Tenants -----------------------------------------------------------------------------------
INSERT INTO tenants (id, name, slug) VALUES
    ('11111111-1111-1111-1111-111111111111', 'ShopKart',    'shopkart'),
    ('22222222-2222-2222-2222-222222222222', 'ABC College', 'abc-college')
ON CONFLICT DO NOTHING;

-- 2. Teams -------------------------------------------------------------------------------------
INSERT INTO teams (tenant_id, name)
SELECT t.id, v.team_name
FROM (VALUES
    ('shopkart',    'Payments Team'),
    ('shopkart',    'Tech Support'),
    ('shopkart',    'General Support'),
    ('abc-college', 'Fees Office'),
    ('abc-college', 'IT Helpdesk'),
    ('abc-college', 'General Desk')
) AS v (slug, team_name)
JOIN tenants t ON t.slug = v.slug
ON CONFLICT DO NOTHING;

-- 3. Categories (each maps to exactly one team; 'Other' is the mandatory fallback) -------------
INSERT INTO categories (tenant_id, team_id, name, description, sla_hours, allow_auto_resolve)
SELECT t.id, tm.id, v.category_name, v.description, v.sla_hours, v.allow_auto_resolve
FROM (VALUES
    ('shopkart',    'Payments Team',   'Payment',          'Payments, refunds, failed transactions',          8, true),
    ('shopkart',    'Tech Support',    'Technical Issue',  'App crashes, bugs, website errors',              24, true),
    ('shopkart',    'Tech Support',    'Account & Login',  'Login problems, password reset, account access', 12, true),
    ('shopkart',    'General Support', 'Other',            'Anything else',                                  48, false),
    ('abc-college', 'Fees Office',     'Fees',             'Fee payment, receipts, scholarships',            24, true),
    ('abc-college', 'IT Helpdesk',     'Portal & Login',   'Student portal access, passwords, email',        12, true),
    ('abc-college', 'General Desk',    'Exams & Results',  'Exam schedules, results, revaluation',           48, false),
    ('abc-college', 'General Desk',    'Other',            'Anything else',                                  48, false)
) AS v (slug, team_name, category_name, description, sla_hours, allow_auto_resolve)
JOIN tenants t  ON t.slug = v.slug
JOIN teams   tm ON tm.tenant_id = t.id AND tm.name = v.team_name
ON CONFLICT DO NOTHING;

-- 4. Staff -------------------------------------------------------------------------------------
CREATE TEMP TABLE seed_staff (
    email       text,
    first_name  text,
    last_name   text,
    slug        text,
    team_name   text,
    role        team_role,
    designation text
) ON COMMIT DROP;

INSERT INTO seed_staff VALUES
    ('payments.admin@shopkart.test',  'Priya',  'Nair',   'shopkart',    'Payments Team',   'admin',  'Payments Lead'),
    ('payments.member@shopkart.test', 'Arjun',  'Mehta',  'shopkart',    'Payments Team',   'member', 'Payments Executive'),
    ('tech.admin@shopkart.test',      'Kabir',  'Shah',   'shopkart',    'Tech Support',    'admin',  'Support Engineering Lead'),
    ('tech.member@shopkart.test',     'Neha',   'Iyer',   'shopkart',    'Tech Support',    'member', 'Support Engineer'),
    ('general.admin@shopkart.test',   'Rohan',  'Verma',  'shopkart',    'General Support', 'admin',  'Support Manager'),
    ('general.member@shopkart.test',  'Sana',   'Khan',   'shopkart',    'General Support', 'member', 'Support Agent'),
    ('fees.admin@abc.test',           'Meera',  'Rao',    'abc-college', 'Fees Office',     'admin',  'Accounts Officer'),
    ('fees.member@abc.test',          'Vikram', 'Joshi',  'abc-college', 'Fees Office',     'member', 'Accounts Clerk'),
    ('it.admin@abc.test',             'Anita',  'Desai',  'abc-college', 'IT Helpdesk',     'admin',  'IT Head'),
    ('it.member@abc.test',            'Sameer', 'Gupta',  'abc-college', 'IT Helpdesk',     'member', 'IT Technician'),
    ('desk.admin@abc.test',           'Pooja',  'Menon',  'abc-college', 'General Desk',    'admin',  'Registrar'),
    ('desk.member@abc.test',          'Dev',    'Patel',  'abc-college', 'General Desk',    'member', 'Office Assistant');

-- 4a. Login rows in Supabase Auth. Deterministic ids so re-runs and references are stable.
--     The empty-string token columns are required: GoTrue fails on NULLs there.
--     If the sign-up trigger is installed it also fires here and creates a 'customer' profile;
--     step 4b then corrects it to 'staff'.
INSERT INTO auth.users (
    instance_id, id, aud, role, email, encrypted_password, email_confirmed_at,
    raw_app_meta_data, raw_user_meta_data, created_at, updated_at,
    confirmation_token, recovery_token, email_change_token_new, email_change,
    email_change_token_current, phone_change, phone_change_token, reauthentication_token
)
SELECT
    '00000000-0000-0000-0000-000000000000',
    md5('staff:' || s.email)::uuid,
    'authenticated', 'authenticated', s.email,
    extensions.crypt('password123', extensions.gen_salt('bf')),
    now(),
    '{"provider": "email", "providers": ["email"]}'::jsonb,
    jsonb_build_object('tenant_slug', s.slug, 'first_name', s.first_name, 'last_name', s.last_name),
    now(), now(),
    '', '', '', '', '', '', '', ''
FROM seed_staff s
ON CONFLICT DO NOTHING;

INSERT INTO auth.identities (id, user_id, provider_id, identity_data, provider, last_sign_in_at, created_at, updated_at)
SELECT
    gen_random_uuid(),
    md5('staff:' || s.email)::uuid,
    md5('staff:' || s.email),
    jsonb_build_object('sub', md5('staff:' || s.email)::uuid::text, 'email', s.email, 'email_verified', true),
    'email', now(), now(), now()
FROM seed_staff s
ON CONFLICT DO NOTHING;

-- 4b. Profiles as staff (upsert, so it works whether or not the sign-up trigger already ran).
INSERT INTO profiles (id, tenant_id, email, first_name, last_name, user_type)
SELECT md5('staff:' || s.email)::uuid, t.id, s.email, s.first_name, s.last_name, 'staff'
FROM seed_staff s
JOIN tenants t ON t.slug = s.slug
ON CONFLICT (id) DO UPDATE
    SET user_type  = 'staff',
        first_name = EXCLUDED.first_name,
        last_name  = EXCLUDED.last_name,
        updated_at = now();

-- 4c. Team memberships.
INSERT INTO team_members (team_id, user_id, role, designation)
SELECT tm.id, md5('staff:' || s.email)::uuid, s.role, s.designation
FROM seed_staff s
JOIN tenants t  ON t.slug = s.slug
JOIN teams   tm ON tm.tenant_id = t.id AND tm.name = s.team_name
ON CONFLICT DO NOTHING;
