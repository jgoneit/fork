#!/bin/sh

set -eu

STATE_DIR=/vault/bootstrap/state
VAULT_CREDENTIALS_DIR=/vault/bootstrap/vault-credentials
POSTGRES_CREDENTIALS_DIR=/vault/bootstrap/postgres-credentials
POSTGRES_DATA_DIR=/vault/bootstrap/postgres-data
INIT_FILE="$STATE_DIR/init.json"
SECRET_ID_ACCESSOR_FILE="$STATE_DIR/fork-backend-secret-id-accessor"
SECRET_ID_RESPONSE_FILE="$STATE_DIR/fork-backend-secret-id.json"
STATUS_FILE=/tmp/vault-status.json

umask 077
mkdir -p "$STATE_DIR" "$VAULT_CREDENTIALS_DIR" "$POSTGRES_CREDENTIALS_DIR"

postgres_data_exists() {
    set +e
    postgres_data_entry="$(find "$POSTGRES_DATA_DIR" \
        -mindepth 1 -maxdepth 1 -print -quit 2>/dev/null)"
    postgres_find_status=$?
    set -e

    if [ "$postgres_find_status" -ne 0 ]; then
        return 0
    fi

    [ -n "$postgres_data_entry" ]
}

destroy_secret_id_accessor() {
    accessor=$1

    set +e
    destroy_output="$(vault write \
        auth/approle/role/fork-backend/secret-id-accessor/destroy \
        secret_id_accessor="$accessor" 2>&1)"
    destroy_status=$?
    set -e

    if [ "$destroy_status" -eq 0 ]; then
        return 0
    fi

    if printf '%s' "$destroy_output" | grep -q 'failed to find accessor entry'; then
        return 0
    fi

    printf '%s\n' "$destroy_output" >&2
    return "$destroy_status"
}

status_code=1
attempt=0
while [ "$attempt" -lt 60 ]; do
    set +e
    vault status -format=json > "$STATUS_FILE" 2>/dev/null
    status_code=$?
    set -e

    if [ "$status_code" -eq 0 ] || [ "$status_code" -eq 2 ]; then
        break
    fi

    attempt=$((attempt + 1))
    sleep 1
done

if [ "$status_code" -ne 0 ] && [ "$status_code" -ne 2 ]; then
    echo "Vault did not become reachable within 60 seconds." >&2
    exit 1
fi

if grep -q '"initialized": false' "$STATUS_FILE"; then
    if postgres_data_exists; then
        echo "PostgreSQL data predates Vault initialization; migrate its password or remove all Compose volumes together." >&2
        exit 1
    fi

    if [ -s "$INIT_FILE" ]; then
        echo "Vault data is empty but initialization state still exists; remove all Compose volumes together." >&2
        exit 1
    fi

    vault operator init -key-shares=1 -key-threshold=1 -format=json > "$INIT_FILE.tmp"
    mv "$INIT_FILE.tmp" "$INIT_FILE"
elif [ ! -s "$INIT_FILE" ]; then
    echo "Vault is initialized but the local unseal state is missing; restore it or remove all Compose volumes together." >&2
    exit 1
fi

unseal_key="$(awk '/"unseal_keys_b64"/ { getline; gsub(/[ ",]/, ""); print; exit }' "$INIT_FILE")"
root_token="$(awk -F'"' '/"root_token"/ { print $4; exit }' "$INIT_FILE")"

if [ -z "$unseal_key" ] || [ -z "$root_token" ]; then
    echo "Vault initialization state is incomplete." >&2
    exit 1
fi

set +e
vault status -format=json > "$STATUS_FILE" 2>/dev/null
status_code=$?
set -e

if [ "$status_code" -eq 2 ]; then
    vault operator unseal "$unseal_key" >/dev/null
elif [ "$status_code" -ne 0 ]; then
    echo "Vault status could not be read after initialization." >&2
    exit 1
fi

export VAULT_TOKEN="$root_token"

if ! vault secrets list -format=json | grep -q '"secret/"'; then
    vault secrets enable -path=secret kv-v2 >/dev/null
fi

database_url="jdbc:postgresql://db:5432/$POSTGRES_DB"

if database_password="$(vault kv get -field=spring.datasource.password secret/fork 2>/dev/null)"; then
    stored_database_url="$(vault kv get -field=spring.datasource.url secret/fork)"
    stored_database_user="$(vault kv get -field=spring.datasource.username secret/fork)"

    if [ "$stored_database_url" != "$database_url" ] \
        || [ "$stored_database_user" != "$POSTGRES_USER" ]; then
        echo "POSTGRES_DB or POSTGRES_USER differs from the values already bound to the persisted Vault/PostgreSQL state." >&2
        exit 1
    fi
else
    if postgres_data_exists; then
        echo "PostgreSQL data exists but its Vault password is missing; restore Vault state instead of rotating implicitly." >&2
        exit 1
    fi

    database_password="$(vault write -field=random_bytes sys/tools/random/32 format=hex)"
    printf '%s' "$database_password" | vault kv put secret/fork \
        spring.datasource.url="$database_url" \
        spring.datasource.username="$POSTGRES_USER" \
        spring.datasource.password=- >/dev/null
fi

vault policy write fork-backend /vault/bootstrap/fork-backend-policy.hcl >/dev/null

if ! vault auth list -format=json | grep -q '"approle/"'; then
    vault auth enable approle >/dev/null
fi

vault write auth/approle/role/fork-backend \
    token_policies=fork-backend \
    token_ttl=0 \
    token_max_ttl=0 \
    token_explicit_max_ttl=24h \
    token_period=1h \
    secret_id_ttl=192h \
    secret_id_num_uses=16 >/dev/null

if [ -s "$SECRET_ID_RESPONSE_FILE.tmp" ]; then
    incomplete_secret_id_accessor="$(awk -F'"' '/"secret_id_accessor":/ { print $4; exit }' "$SECRET_ID_RESPONSE_FILE.tmp")"
    if [ -n "$incomplete_secret_id_accessor" ]; then
        destroy_secret_id_accessor "$incomplete_secret_id_accessor"
    fi
    rm "$SECRET_ID_RESPONSE_FILE.tmp"
fi

if [ -s "$SECRET_ID_ACCESSOR_FILE" ]; then
    previous_secret_id_accessor="$(cat "$SECRET_ID_ACCESSOR_FILE")"
    destroy_secret_id_accessor "$previous_secret_id_accessor"
fi

vault write -format=json -force auth/approle/role/fork-backend/secret-id \
    > "$SECRET_ID_RESPONSE_FILE.tmp"
secret_id="$(awk -F'"' '/"secret_id":/ { print $4; exit }' "$SECRET_ID_RESPONSE_FILE.tmp")"
secret_id_accessor="$(awk -F'"' '/"secret_id_accessor":/ { print $4; exit }' "$SECRET_ID_RESPONSE_FILE.tmp")"

if [ -z "$secret_id" ] || [ -z "$secret_id_accessor" ]; then
    echo "Vault did not return a complete AppRole SecretID response." >&2
    exit 1
fi

rm -f \
    "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.role-id.tmp" \
    "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.secret-id.tmp" \
    "$POSTGRES_CREDENTIALS_DIR/postgres-password.tmp"

vault read -field=role_id auth/approle/role/fork-backend/role-id \
    > "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.role-id.tmp"
printf '%s' "$secret_id" \
    > "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.secret-id.tmp"
printf '%s' "$secret_id_accessor" > "$SECRET_ID_ACCESSOR_FILE.tmp"
printf '%s' "$database_password" > "$POSTGRES_CREDENTIALS_DIR/postgres-password.tmp"

chmod 0400 \
    "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.role-id.tmp" \
    "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.secret-id.tmp" \
    "$POSTGRES_CREDENTIALS_DIR/postgres-password.tmp"
chown 10001:10001 \
    "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.role-id.tmp" \
    "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.secret-id.tmp"
chown 70:70 "$POSTGRES_CREDENTIALS_DIR/postgres-password.tmp"
chmod 0600 "$SECRET_ID_ACCESSOR_FILE.tmp"

mv \
    "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.role-id.tmp" \
    "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.role-id"
mv \
    "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.secret-id.tmp" \
    "$VAULT_CREDENTIALS_DIR/spring.cloud.vault.app-role.secret-id"
mv \
    "$POSTGRES_CREDENTIALS_DIR/postgres-password.tmp" \
    "$POSTGRES_CREDENTIALS_DIR/postgres-password"
mv "$SECRET_ID_ACCESSOR_FILE.tmp" "$SECRET_ID_ACCESSOR_FILE"
rm "$SECRET_ID_RESPONSE_FILE.tmp"
