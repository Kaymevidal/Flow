#!/usr/bin/env bash
# Proves that a backup restores, in a disposable container. The Flow database is not contacted.
set -euo pipefail
umask 077
source "$(dirname -- "$(realpath -- "${BASH_SOURCE[0]}")")/lib.sh"

usage() {
    cat <<'TEXT'
Uso: verify-backup.sh [--no-checksum] <arquivo.dump>

Restaura em um contêiner descartável (sem rede e sem porta), confere e o remove.
TEXT
}

skip_checksum=no
arguments=()
for argument in "$@"; do
    case $argument in
        -h | --help) usage; exit 0 ;;
        --no-checksum) skip_checksum=yes ;;
        -*) usage >&2; exit 2 ;;
        *) arguments+=("$argument") ;;
    esac
done
((${#arguments[@]} == 1)) || { usage >&2; exit 2; }
file=${arguments[0]}
[[ -f $file && -r $file ]] || die "arquivo não encontrado ou ilegível: $file"
check_checksum "$file" "$skip_checksum"

# Placeholders only satisfy the interpolation of compose.yaml, so this works without infra/.env.
image=$(FLOW_DATABASE_USERNAME=unused FLOW_DATABASE_PASSWORD=unused compose config --images database) ||
    die "não foi possível ler a imagem em infra/compose.yaml."

container=
cleanup() {
    [[ -z $container ]] || docker rm --force --volumes "$container" >/dev/null ||
        printf 'Aviso: remova manualmente o contêiner %s.\n' "$container" >&2
}
trap cleanup EXIT

# Data lives in memory (tmpfs): no volume is created and nothing of the dump stays on disk.
# "trust" is acceptable only because the container has no network at all.
trap '' INT TERM HUP
container=$(docker run --detach --network none --tmpfs /var/lib/postgresql \
    --label io.github.kaymevidal.flow=verify-backup \
    --env POSTGRES_USER=flow --env POSTGRES_HOST_AUTH_METHOD=trust "$image") ||
    die "não foi possível criar o contêiner de verificação."
trap 'exit 130' INT
trap 'exit 143' TERM HUP

db_exec() { docker exec --interactive "$container" "$@"; }

# TCP only answers after initialisation: the temporary server of the image listens on the socket alone.
ready=no
for ((attempt = 0; attempt < 300; attempt++)); do
    if docker exec "$container" pg_isready --quiet --host=127.0.0.1; then
        ready=yes
        break
    fi
    sleep 0.2
done
[[ $ready == yes ]] || die "o PostgreSQL de verificação não ficou pronto."

check_archive "$file" || die "o arquivo não é um backup legível."
database=flow_verify
pg createdb --template=template0 "$database" </dev/null
restore_archive "$file" "$database" || die "a restauração falhou: o backup NÃO é utilizável."

expect() {
    local description=$1 sql=$2
    [[ $(query "$database" "$sql") == t ]] || die "verificação falhou: $description."
}
expect "histórico do Flyway vazio ou com migração que falhou" \
    "SELECT count(*) > 0 AND bool_and(success) FROM public.flyway_schema_history"
version=$(applied_version "$database")
for requirement in 2:users 2:password_credentials 3:spring_session 3:spring_session_attributes \
    4:audit_entries 5:tasks; do
    if ((${version%%.*} >= ${requirement%%:*})); then
        expect "falta a tabela flow.${requirement#*:}" \
            "SELECT to_regclass('flow.${requirement#*:}') IS NOT NULL"
    fi
done
expect "há restrição não validada" "SELECT NOT EXISTS (SELECT FROM pg_constraint WHERE NOT convalidated)"
expect "há índice inválido" "SELECT NOT EXISTS (SELECT FROM pg_index WHERE NOT indisvalid)"
for table in flow.spring_session flow.spring_session_attributes; do
    rows=$(count_rows "$database" "$table")
    [[ $rows == 0 || $rows == "tabela ausente" ]] || die "verificação falhou: o backup contém sessões."
done

info "Backup verificado: restaurou por completo e passou nas conferências."
print_summary "$database"
