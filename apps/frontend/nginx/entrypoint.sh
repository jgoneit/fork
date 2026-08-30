#!/bin/sh
set -eu

: "${BACKEND_UPSTREAM:?BACKEND_UPSTREAM is required}"
: "${PUBLIC_SCHEME:?PUBLIC_SCHEME is required}"

if printf '%s' "$BACKEND_UPSTREAM" | grep -q '[[:space:]]' \
    || ! printf '%s\n' "$BACKEND_UPSTREAM" \
        | grep -Eq '^http://(\[[0-9A-Fa-f:]+\]|[A-Za-z0-9._-]+)(:[0-9]{1,5})?$'; then
    echo "BACKEND_UPSTREAM must be an internal http:// origin without a path" >&2
    exit 1
fi

case "$PUBLIC_SCHEME" in
    http|https) ;;
    *)
        echo "PUBLIC_SCHEME must be either http or https" >&2
        exit 1
        ;;
esac

mkdir -p \
    /tmp/nginx/client_temp \
    /tmp/nginx/conf.d \
    /tmp/nginx/fastcgi_temp \
    /tmp/nginx/proxy_temp \
    /tmp/nginx/scgi_temp \
    /tmp/nginx/uwsgi_temp

envsubst '${BACKEND_UPSTREAM} ${PUBLIC_SCHEME}' \
    < /etc/nginx/templates/default.conf.template \
    > /tmp/nginx/conf.d/default.conf

exec "$@"
