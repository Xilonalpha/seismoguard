# Research relay deployment

Requires Docker Compose v2, a public DNS name pointing to the server, and inbound TCP 80/443. This is a research relay, not a public earthquake warning service.

From this directory:

```sh
umask 077
printf 'RELAY_DOMAIN=%s\nSEISMOGUARD_RELAY_TOKEN=%s\n' 'YOUR_REAL_DNS_NAME' "$(openssl rand -hex 32)" > .env
chmod 600 .env
docker compose config --quiet
docker compose up -d
docker compose ps
```

Replace YOUR_REAL_DNS_NAME before starting. Never commit .env or share the token publicly. Configure the Android research endpoint as https://YOUR_REAL_DNS_NAME/research and enroll independently verified station keys.

Check authenticated polling without submitting artificial observations:

```sh
set -a
. ./.env
set +a
curl --fail --silent --show-error --max-time 15 \
  -H "Authorization: Bearer $SEISMOGUARD_RELAY_TOKEN" \
  -H 'Content-Type: application/octet-stream' \
  --data-binary 'SGPOLL1:0' "https://$RELAY_DOMAIN/research" | od -An -tx1
unset SEISMOGUARD_RELAY_TOKEN
```

A fresh empty relay returns 53 47 52 31 (SGR1). Existing records may follow the header. Check unauthenticated requests return 401. Do not treat successful connectivity as scientific validation. Deployment must be tested on the actual host; shared-token access is intended for a small trusted research group.
