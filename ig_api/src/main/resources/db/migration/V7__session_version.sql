-- Sign-in tokens carry this number; bumping it (on a password change) signs out every older token.
ALTER TABLE it_goes_user ADD COLUMN session_version integer NOT NULL DEFAULT 0;
