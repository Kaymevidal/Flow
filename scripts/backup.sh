#!/usr/bin/env bash
# Writes a validated dump of the flow database, without login sessions, to a private directory.
set -euo pipefail
umask 077
source "$(dirname -- "$(realpath -- "${BASH_SOURCE[0]}")")/lib.sh"

usage() {
    cat <<'TEXT'
Uso: backup.sh [diretório]

Gera flow-AAAAMMDDTHHMMSSZ.dump (hora UTC) e o .sha256 correspondente.
Diretório padrão: $FLOW_BACKUP_DIR ou ~/.local/share/flow/backups.
O arquivo NÃO é cifrado e contém e-mails, hashes de senha e tarefas.
TEXT
}

case ${1:-} in
    -h | --help) usage; exit 0 ;;
    --) shift ;;
    -*) usage >&2; exit 2 ;;
esac
(($# <= 1)) || { usage >&2; exit 2; }

directory=${1:-${FLOW_BACKUP_DIR:-${XDG_DATA_HOME:-$HOME/.local/share}/flow/backups}}
directory=$(realpath -m -- "$directory")
repository=$(realpath -- "$REPOSITORY_DIR")
[[ $directory != "$repository" && $directory != "$repository"/* ]] ||
    die "o diretório $directory fica dentro do repositório Git. Escolha um fora dele."

[[ -e $directory ]] || mkdir -p -m 700 -- "$directory"
# Checked even when just created: someone else could have created it first.
[[ -d $directory ]] || die "$directory não é um diretório."
[[ -O $directory ]] || die "o diretório $directory pertence a outro usuário."
mode=$(stat -c %a -- "$directory")
if ((8#$mode & 8#077)); then
    die "o diretório $directory está acessível a grupo ou outros (modo $mode). Nada foi alterado; se ele for só para backups, rode: chmod 700 '$directory'"
fi

require_running_database

name=flow-$(date -u +%Y%m%dT%H%M%SZ).dump
target=$directory/$name
[[ ! -e $target && ! -e $target.sha256 ]] ||
    die "$target já existe; nada foi sobrescrito. Tente de novo em um segundo."

partial=
partial_sum=
published_sum=
cleanup() {
    [[ -z $partial ]] || rm -f -- "$partial"
    [[ -z $partial_sum ]] || rm -f -- "$partial_sum"
    # A checksum without its dump is ours to remove.
    [[ -z $published_sum || -e $target ]] || rm -f -- "$published_sum"
}
trap cleanup EXIT
trap 'echo "Erro: backup interrompido; nenhum arquivo foi criado." >&2; exit 130' INT
trap 'echo "Erro: backup interrompido; nenhum arquivo foi criado." >&2; exit 143' TERM HUP

# Hidden and without the .dump suffix: even after kill -9 it does not pass for a backup.
partial=$(mktemp -- "$directory/.partial-XXXXXXXX")
partial_sum=$(mktemp -- "$directory/.partial-XXXXXXXX")

pg pg_dump --dbname="$SOURCE_DATABASE" --format=custom \
    --exclude-table-data=flow.spring_session \
    --exclude-table-data=flow.spring_session_attributes </dev/null >"$partial" ||
    die "o pg_dump falhou; nenhum backup foi criado."
check_archive "$partial" || die "o arquivo gerado não passou na validação; nenhum backup foi criado."

sum=$(sha256sum <"$partial")
printf '%s  %s\n' "${sum%% *}" "$name" >"$partial_sum"
sync -- "$partial" "$partial_sum"

# Hard links publish atomically and fail, instead of overwriting, if the name exists.
ln -T -- "$partial_sum" "$target.sha256" ||
    die "não foi possível publicar $target.sha256 (o sistema de arquivos precisa aceitar links físicos)."
published_sum=$target.sha256
ln -T -- "$partial" "$target" || die "não foi possível publicar $target."
# From here on the backup exists, so an interruption must not say otherwise.
trap 'exit 130' INT
trap 'exit 143' TERM HUP
sync -- "$directory"

info "Backup criado: $target"
info "Soma de verificação: $target.sha256"
info "Atenção: o arquivo não é cifrado (contém e-mails, hashes de senha e tarefas)."
