#!/usr/bin/env bash
# Restores a dump into a NEW database of the running cluster. Never touches an existing one.
set -euo pipefail
umask 077
source "$(dirname -- "$(realpath -- "${BASH_SOURCE[0]}")")/lib.sh"

usage() {
    cat <<'TEXT'
Uso: restore.sh [--no-checksum] <arquivo.dump> [nome_do_banco_novo]

Restaura somente em um banco NOVO (padrão: flow_restore_aaaammddthhmmssz).
O banco em uso não é alterado.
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
((${#arguments[@]} >= 1 && ${#arguments[@]} <= 2)) || { usage >&2; exit 2; }

file=${arguments[0]}
stamp=$(date -u +%Y%m%dt%H%M%Sz)
database=${arguments[1]-flow_restore_$stamp}

valid_name() { local LC_ALL=C; [[ $1 =~ ^[a-z][a-z0-9_]{0,62}$ ]]; }
valid_name "$database" ||
    die "nome de banco inválido: use letras minúsculas, números e _, começando por letra (até 63)."
case $database in
    flow | postgres | template0 | template1)
        die "o banco '$database' é reservado; a restauração só cria um banco novo." ;;
esac
[[ -f $file && -r $file ]] || die "arquivo não encontrado ou ilegível: $file"

check_checksum "$file" "$skip_checksum"
require_running_database
check_archive "$file" || die "o arquivo não é um backup legível; nada foi criado."

exists=$(query postgres "SELECT count(*) FROM pg_database WHERE datname = '$database'")
[[ $exists == 0 ]] || die "o banco '$database' já existe; escolha outro nome. Nada foi alterado."

created=no
restored=no
cleanup() {
    # Only the database created by this very run may be removed.
    if [[ $created == yes && $restored == no ]]; then
        if pg dropdb --force "$database" </dev/null; then
            info "O banco '$database', criado por esta execução, foi removido."
        else
            printf 'Aviso: remova manualmente o banco incompleto %s.\n' "$database" >&2
        fi
    fi
}
trap cleanup EXIT

# Ignored while creating, so an interruption cannot fall between the creation and its record.
trap '' INT TERM HUP
pg createdb --template=template0 "$database" </dev/null ||
    die "não foi possível criar o banco '$database'."
created=yes
trap 'exit 130' INT
trap 'exit 143' TERM HUP

restore_archive "$file" "$database" || die "a restauração falhou."
restored=yes

info "Restauração concluída no banco '$database'."
print_summary "$database"
info ""
info "O banco em uso ('$SOURCE_DATABASE') não foi alterado. Sessões de login não são restauradas."
info "Para passar a usar o banco restaurado (manual): pare a aplicação e, na raiz do repositório, rode:"
info ""
info "  docker compose -f infra/compose.yaml exec database sh -c 'psql -U \"\$POSTGRES_USER\" -d postgres -v ON_ERROR_STOP=1 --single-transaction \\"
info "    -c \"ALTER DATABASE flow RENAME TO flow_anterior_$stamp\" \\"
info "    -c \"ALTER DATABASE $database RENAME TO flow\"'"
info ""
info "O banco anterior é mantido como flow_anterior_$stamp."
