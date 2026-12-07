CREATE TABLE organizations (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    slug VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(500),
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    created_by UUID NOT NULL REFERENCES users(id),
    personal_user_id UUID UNIQUE REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE organization_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    user_id UUID NOT NULL REFERENCES users(id),
    role VARCHAR(16) NOT NULL CHECK (role IN ('OWNER', 'ADMIN', 'DEVELOPER', 'VIEWER')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (organization_id, user_id)
);
CREATE UNIQUE INDEX uk_organization_owner ON organization_members(organization_id) WHERE role = 'OWNER';
CREATE INDEX idx_members_user ON organization_members(user_id, organization_id);

CREATE FUNCTION ensure_personal_organization(account UUID) RETURNS UUID LANGUAGE plpgsql AS $$
DECLARE tenant UUID;
BEGIN
    INSERT INTO organizations(id, name, slug, created_by, personal_user_id)
    VALUES (gen_random_uuid(), 'Personal workspace', 'personal-' || account, account, account)
    ON CONFLICT (personal_user_id) DO NOTHING RETURNING id INTO tenant;
    IF tenant IS NOT NULL THEN
        INSERT INTO organization_members(organization_id, user_id, role) VALUES (tenant, account, 'OWNER');
    ELSE
        SELECT id INTO STRICT tenant FROM organizations WHERE personal_user_id = account;
    END IF;
    RETURN tenant;
END
$$;

ALTER TABLE projects ADD COLUMN organization_id UUID REFERENCES organizations(id);
SELECT ensure_personal_organization(owner_id) FROM (SELECT DISTINCT owner_id FROM projects) owners;
UPDATE projects p SET organization_id = o.id FROM organizations o WHERE o.personal_user_id = p.owner_id;
ALTER TABLE projects ALTER COLUMN organization_id SET NOT NULL;
CREATE INDEX idx_projects_organization ON projects(organization_id, created_at DESC, id DESC);

CREATE FUNCTION default_project_organization() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.organization_id IS NULL THEN
        NEW.organization_id := ensure_personal_organization(NEW.owner_id);
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER project_organization_default BEFORE INSERT ON projects
FOR EACH ROW EXECUTE FUNCTION default_project_organization();

CREATE FUNCTION require_organization_owner() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE tenant UUID;
BEGIN
    IF TG_TABLE_NAME = 'organizations' THEN
        tenant := NEW.id;
    ELSIF TG_OP = 'INSERT' THEN
        tenant := NEW.organization_id;
    ELSE
        tenant := OLD.organization_id;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM organization_members WHERE organization_id = tenant AND role = 'OWNER') THEN
        RAISE EXCEPTION 'Organization must have an owner' USING ERRCODE = '23514';
    END IF;
    RETURN NULL;
END
$$;
CREATE CONSTRAINT TRIGGER organization_owner_exists AFTER INSERT ON organizations
DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION require_organization_owner();
CREATE CONSTRAINT TRIGGER organization_member_owner_exists AFTER INSERT OR UPDATE OR DELETE ON organization_members
DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION require_organization_owner();

CREATE TABLE organization_invitations (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    email VARCHAR(254) NOT NULL,
    role VARCHAR(16) NOT NULL CHECK (role IN ('ADMIN', 'DEVELOPER', 'VIEWER')),
    token_hash BYTEA NOT NULL UNIQUE CHECK (octet_length(token_hash) = 32),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ACCEPTED','REVOKED')),
    invited_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    accepted_at TIMESTAMPTZ,
    accepted_by UUID REFERENCES users(id)
);
CREATE INDEX idx_invitations_organization ON organization_invitations(organization_id, created_at DESC, id DESC);

CREATE TABLE api_keys (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id),
    name VARCHAR(100) NOT NULL,
    key_hash BYTEA NOT NULL CHECK (octet_length(key_hash) = 32),
    scopes VARCHAR(80) NOT NULL,
    created_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    last_used_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ
);
CREATE INDEX idx_api_keys_project ON api_keys(project_id, created_at DESC, id DESC);

CREATE TABLE device_credentials (
    id UUID PRIMARY KEY,
    device_id UUID NOT NULL,
    project_id UUID NOT NULL,
    credential_hash BYTEA NOT NULL CHECK (octet_length(credential_hash) = 32),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    FOREIGN KEY (device_id, project_id) REFERENCES devices(id, project_id)
);
CREATE INDEX idx_device_credentials_scope ON device_credentials(project_id, device_id, created_at DESC, id DESC);

CREATE TABLE security_audit_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id),
    project_id UUID REFERENCES projects(id),
    actor_type VARCHAR(24) NOT NULL,
    actor_id UUID NOT NULL,
    action VARCHAR(64) NOT NULL,
    resource_type VARCHAR(32) NOT NULL,
    resource_id UUID NOT NULL,
    outcome VARCHAR(16) NOT NULL DEFAULT 'SUCCESS',
    request_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_organization ON security_audit_events(organization_id, created_at DESC, id DESC);
