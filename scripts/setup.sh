#!/usr/bin/env bash
# QuizLY Local Bootstrap Script (Linux / macOS)
# Creates .env files with secure random secrets and prepares config-repo.

set -euo pipefail

generate_hex() {
  local bytes="${1:-32}"
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -hex "$bytes"
  else
    head -c "$bytes" /dev/urandom | od -An -tx1 | tr -d ' \n'
  fi
}

if [ ! -f ".env" ]; then
  JWT_SECRET="$(generate_hex 32)"
  DB_PASSWORD="$(generate_hex 16)"
  GRAFANA_ADMIN_PASSWORD="$(generate_hex 12)"

  sed \
    -e "s/replace-with-random-secret-at-least-32-characters/${JWT_SECRET}/" \
    -e "s/replace-with-strong-db-password/${DB_PASSWORD}/" \
    -e "s/replace-with-strong-grafana-password/${GRAFANA_ADMIN_PASSWORD}/" \
    .env.example > .env
  chmod 600 .env
  echo "Created .env with generated secrets (DB_PASSWORD, JWT_SECRET, GRAFANA_ADMIN_PASSWORD)."
else
  echo ".env already exists. Leaving it unchanged."
fi

if [ ! -f "quizly-frontend/.env" ]; then
  cp quizly-frontend/.env.example quizly-frontend/.env
  echo "Created quizly-frontend/.env from example."
else
  echo "quizly-frontend/.env already exists. Leaving it unchanged."
fi

if [ -d "config-repo" ] && [ ! -d "config-repo/.git" ]; then
  git -C config-repo init
  git -C config-repo add -A
  git -C config-repo commit -m "Initialize QuizLY config-repo"
  echo "Initialized local git repository inside config-repo."
fi

echo ""
echo "Bootstrap complete! Next steps:"
echo "  1. (Optional) Add MAIL_USERNAME, MAIL_PASSWORD, and OPENAI_API_KEY in .env"
echo "  2. Run full stack: docker compose up --build -d"
echo "  3. Open frontend:  http://localhost:3001 (Docker) or http://localhost:5173 (npm run dev)"
