-- Users flagged here appear on the About page, in about_order (unset sorts last).
ALTER TABLE it_goes_user ADD COLUMN show_on_about boolean NOT NULL DEFAULT false;
ALTER TABLE it_goes_user ADD COLUMN about_order integer;

-- The label shown for a link, which can differ from the account name in the URL.
ALTER TABLE social_link ADD COLUMN handle varchar(100);
UPDATE social_link
SET handle = left(coalesce(nullif(regexp_replace(url, '^https?://[^/]+/@?([^/?#]*).*$', '\1'), ''), url), 100);
ALTER TABLE social_link ALTER COLUMN handle SET NOT NULL;

-- One link per platform per user.
CREATE UNIQUE INDEX social_link_user_platform_idx ON social_link(it_goes_user_id, platform_enum);
