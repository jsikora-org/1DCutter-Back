#!/usr/bin/env bash
# Wzorem create-secrets.sh w dev-whisper/CarWash — sekrety trafiają do klastra wyłącznie przez
# `kubectl apply` z CI, nigdy nie leżą w repo. Wołane z deploy-prod-k3s.yml.
#
# Wymagane zmienne: GH_USER, GH_TOKEN (ghcr-secret), DB_USERNAME, DB_PASSWORD (onedcutter-secrets)
# Opcjonalna: JWT_SECRET — gdy pusta, zostaje wartość już zapisana w klastrze, a przy pierwszym
# deployu generowana jest losowa (zmiana sekretu = wylogowanie wszystkich, więc nie losujemy co deploy).
set -euo pipefail

NAMESPACE="onedcutter-prod"

# Nieustawiony GitHub Secret rozwija się do pustego stringa — wtedy backend wstałby z pustym
# loginem do bazy i padał w pętli. Lepiej zatrzymać deploy z czytelnym komunikatem.
if [ -z "${DB_USERNAME:-}" ] || [ -z "${DB_PASSWORD:-}" ]; then
  echo "BŁĄD: DB_USERNAME/DB_PASSWORD nie są ustawione w GitHub Environment 'prod' (Secrets)." >&2
  exit 1
fi

kubectl -n "$NAMESPACE" create secret docker-registry ghcr-secret \
  --docker-server=ghcr.io \
  --docker-username="$GH_USER" \
  --docker-password="$GH_TOKEN" \
  --dry-run=client -o yaml | kubectl apply -f -

if [ -z "${JWT_SECRET:-}" ]; then
  JWT_SECRET=$(kubectl -n "$NAMESPACE" get secret onedcutter-secrets -o jsonpath='{.data.JWT_SECRET}' 2>/dev/null | base64 -d || true)
fi
if [ -z "${JWT_SECRET:-}" ]; then
  echo "JWT_SECRET nieustawiony i brak w klastrze — generuję nowy."
  JWT_SECRET=$(head -c 48 /dev/urandom | base64 | tr -d '\n')
fi

kubectl -n "$NAMESPACE" create secret generic onedcutter-secrets \
  --from-literal=DB_USERNAME="$DB_USERNAME" \
  --from-literal=DB_PASSWORD="$DB_PASSWORD" \
  --from-literal=JWT_SECRET="$JWT_SECRET" \
  --dry-run=client -o yaml | kubectl apply -f -
