# Shared by backup.sh, restore.sh and verify-backup.sh. Sourced, never executed.
# shellcheck shell=bash

SCRIPTS_DIR=$(cd -- "$(dirname -- "$(realpath -- "${BASH_SOURCE[0]}")")" && pwd -P)
REPOSITORY_DIR=$(dirname -- "$SCRIPTS_DIR")
COMPOSE_FILE_PATH=$REPOSITORY_DIR/infra/compose.yaml
SOURCE_DATABASE=flow

info() { printf '%s\n' "$*"; }
die() { printf 'Erro: %s\n' "$*" >&2; exit 1; }

# The project name comes from compose.yaml unless COMPOSE_PROJECT_NAME overrides it.
compose() { docker compose -f "$COMPOSE_FILE_PATH" "$@"; }

require_running_database() {
    local container
    container=$(compose ps --status running --quiet database) ||
        die "não foi possível consultar o Docker Compose (veja a mensagem acima)."
    [[ -n $container ]] ||
        die "o banco não está em execução. Suba-o com: docker compose -f infra/compose.yaml up -d --wait"
}

# Runs a command in the database container, forwarding stdin. verify-backup.sh replaces it.
db_exec() { compose exec -T database "$@"; }

# PostgreSQL client over the local socket of the container: no password is handled.
pg() {
    db_exec sh -c 'tool=$1; shift; exec "$tool" --username="$POSTGRES_USER" "$@"' sh "$@"
}

query() {
    local database=$1 sql=$2
    pg psql --no-psqlrc --quiet --tuples-only --no-align --set=ON_ERROR_STOP=1 \
        --dbname="$database" --command="$sql" </dev/null
}

# --list only reads the table of contents; the second pass reads every data block, so truncation is caught.
check_archive() {
    local file=$1
    pg pg_restore --list <"$file" >/dev/null &&
        pg pg_restore --file=/dev/null <"$file"
}

check_checksum() {
    local file=$1 skip=$2 expected actual
    if [[ ! -f $file.sha256 ]]; then
        [[ $skip == yes ]] ||
            die "não há $file.sha256. Para prosseguir sem conferir a integridade, use --no-checksum."
        info "Aviso: sem arquivo .sha256; integridade não conferida (--no-checksum)."
        return
    fi
    read -r expected _ <"$file.sha256" || true
    actual=$(sha256sum <"$file")
    [[ $expected == "${actual%% *}" ]] ||
        die "a soma SHA-256 não confere: o arquivo foi alterado ou está corrompido."
}

restore_archive() {
    local file=$1 database=$2
    pg pg_restore --dbname="$database" --exit-on-error --single-transaction \
        --no-owner --no-privileges <"$file"
}

applied_version() {
    query "$1" "SELECT version FROM public.flyway_schema_history
                WHERE success AND version IS NOT NULL ORDER BY installed_rank DESC LIMIT 1"
}

count_rows() {
    local database=$1 table=$2 exists
    # On its own line: inside [[ ]] a failed query would pass for a missing table.
    exists=$(query "$database" "SELECT to_regclass('$table') IS NOT NULL") || return
    if [[ $exists == t ]]; then
        query "$database" "SELECT count(*) FROM $table"
    else
        printf 'tabela ausente\n'
    fi
}

print_summary() {
    local database=$1 version users tasks entries
    version=$(applied_version "$database")
    users=$(count_rows "$database" flow.users)
    tasks=$(count_rows "$database" flow.tasks)
    entries=$(count_rows "$database" flow.audit_entries)
    info "  Versão do Flyway aplicada: ${version:-nenhuma}"
    info "  Contas: $users"
    info "  Tarefas: $tasks"
    info "  Registros de auditoria: $entries"
}
