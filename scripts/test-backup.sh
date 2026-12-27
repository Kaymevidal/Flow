#!/usr/bin/env bash
# Real test of the backup scripts in a throwaway Compose project. It can never reach project "flow".
set -euo pipefail
umask 077

scripts=$(cd -- "$(dirname -- "$(realpath -- "${BASH_SOURCE[0]}")")" && pwd -P)
repository=$(dirname -- "$scripts")
compose_file=$repository/infra/compose.yaml
migrations=$repository/backend/src/main/resources/db/migration

random=$(od -An -N6 -tx1 /dev/urandom | tr -d ' \n')
readonly project=flow-backup-test-$random
assert_test_project() {
    [[ $project =~ ^flow-backup-test-[0-9a-f]{12}$ && ${COMPOSE_PROJECT_NAME:-} == "$project" ]] || {
        echo "ERRO: nome de projeto inesperado; abortando." >&2
        exit 99
    }
}

unset COMPOSE_FILE COMPOSE_PROFILES FLOW_BACKUP_DIR
export COMPOSE_PROJECT_NAME=$project
export FLOW_DATABASE_USERNAME=flowtester
export FLOW_DATABASE_PASSWORD=Segredo$random$random
assert_test_project

# A port nothing answers on; the range avoids the default 5432.
for _ in {1..50}; do
    port=$((20000 + RANDOM % 20000))
    (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null || break
done
export FLOW_DATABASE_PORT=$port

dc() { assert_test_project; docker compose --project-name "$project" -f "$compose_file" "$@"; }

[[ $(dc config | sed -n 's/^name: //p') == "$project" ]] || { echo "ERRO: o Compose não usa o projeto de teste." >&2; exit 99; }
[[ -z $(docker ps -aq --filter "label=com.docker.compose.project=$project") &&
    -z $(docker volume ls -q --filter "label=com.docker.compose.project=$project") ]] ||
    { echo "ERRO: o projeto de teste já existe." >&2; exit 99; }

real_state() {
    docker ps -a --filter label=com.docker.compose.project=flow --format '{{.ID}} {{.Status}}' | sed 's/ \(Up\|Exited\).*/ \1/'
    docker volume ls -q --filter label=com.docker.compose.project=flow
}
real_before=$(real_state)
verify_containers() { docker ps -aq --filter label=io.github.kaymevidal.flow=verify-backup; }
verify_before=$(verify_containers)

work=$(mktemp -d "${TMPDIR:-/tmp}/flow teste ção XXXXXX")
forbidden=$repository/backups-test-$random
cleanup() {
    local status=$?
    trap - EXIT
    wait || true
    dc down --volumes --remove-orphans >/dev/null 2>&1 || { echo "AVISO: falha ao remover o projeto $project" >&2; status=1; }
    rm -rf -- "$work" "$forbidden"
    exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM HUP

fail() { echo "FALHOU: $*" >&2; [[ ! -f $work/log ]] || sed 's/^/    | /' "$work/log" >&2; exit 1; }
ok() { echo "ok - $*"; }
succeeds() { "$@" >"$work/log" 2>&1 </dev/null || fail "esperava sucesso: $*"; }
# Fails unless the command exits non-zero and says why.
refuses() {
    local expected=$1 log
    shift
    log=$(mktemp "$work/refusal.XXXXXX")
    if "$@" >"$log" 2>&1 </dev/null; then
        cat "$log" >&2
        fail "esperava recusa: $*"
    fi
    grep -qF -- "$expected" "$log" || { cat "$log" >&2; fail "recusa sem '$expected': $*"; }
}

psql_in() {
    local database=$1
    shift
    dc exec -T database psql --username="$FLOW_DATABASE_USERNAME" --dbname="$database" \
        --no-psqlrc --quiet --tuples-only --no-align --set=ON_ERROR_STOP=1 "$@"
}
sql() { psql_in "$1" --command="$2" </dev/null; }
databases() { sql postgres "SELECT datname FROM pg_database ORDER BY 1"; }

# One line per table: name, row count and digest of all rows.
digest() {
    local database=$1 table
    for table in $(sql "$database" "SELECT schemaname || '.' || tablename FROM pg_tables
            WHERE schemaname IN ('flow', 'public') ORDER BY 1"); do
        echo "$table $(sql "$database" "SELECT count(*) || ' ' || md5(coalesce(string_agg(t::text, chr(10) ORDER BY t::text), '')) FROM $table t")"
    done
}
structure() {
    sql "$1" "SELECT conrelid::regclass || ' ' || conname || ' ' || pg_get_constraintdef(oid)
              FROM pg_constraint WHERE connamespace = 'flow'::regnamespace ORDER BY 1"
    sql "$1" "SELECT indexdef FROM pg_indexes WHERE schemaname IN ('flow', 'public') ORDER BY 1"
}
without_sessions() { grep -v '^flow\.spring_session'; }

# --- schema and invented data ------------------------------------------------
dc up --detach --wait >"$work/log" 2>&1 || fail "o banco de teste não subiu"

psql_in flow <<'SQL'
CREATE TABLE public.flyway_schema_history (
    installed_rank int PRIMARY KEY, version varchar(50), description varchar(200) NOT NULL,
    type varchar(20) NOT NULL, script varchar(1000) NOT NULL, checksum int,
    installed_by varchar(100) NOT NULL, installed_on timestamp NOT NULL DEFAULT now(),
    execution_time int NOT NULL, success boolean NOT NULL);
SQL
rank=0
latest=
while IFS= read -r script; do
    psql_in flow --single-transaction <"$migrations/$script"
    version=${script#V}
    version=${version%%__*}
    rank=$((rank + 1))
    sql flow "INSERT INTO public.flyway_schema_history
        VALUES ($rank, '$version', 'teste', 'SQL', '$script', 0, 'teste', now(), 1, true)"
    latest=$version
done < <(cd -- "$migrations" && printf '%s\n' V*__*.sql | sort -V)

psql_in flow <<SQL
INSERT INTO flow.users (id, email, created_at, display_name) VALUES
    ('00000000-0000-0000-0000-000000000001', 'joao@example.invalid', now(), 'João Ávila'),
    ('00000000-0000-0000-0000-000000000002', 'zoe@example.invalid', now(), 'Zoë 🚀');
INSERT INTO flow.password_credentials VALUES
    ('00000000-0000-0000-0000-000000000001', '{fake}hash-um', now()),
    ('00000000-0000-0000-0000-000000000002', '{fake}hash-dois', now());
INSERT INTO flow.tasks
    (id, user_id, title, description, priority, due_date, completed_at, created_at, updated_at, version) VALUES
    ('10000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000001',
     'Revisão da ação 📝', E'linha um\nlinha dois\r\n\tcom "aspas", \\\\ barra e ç', 'HIGH', '2027-01-31', NULL, now(), now(), 0),
    ('10000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000002',
     'Comprar pão', NULL, 'LOW', NULL, now(), now(), now(), 3);
INSERT INTO flow.audit_entries VALUES
    ('20000000-0000-0000-0000-000000000001', now(), '00000000-0000-0000-0000-000000000001',
     'PERSON', 'WEB', 'task.create', 'task', '10000000-0000-0000-0000-000000000001', 'SUCCESS', '{title,description}'),
    ('20000000-0000-0000-0000-000000000002', now(), NULL, 'PERSON', 'WEB', 'login', NULL, NULL, 'FAILURE', '{}');
INSERT INTO flow.spring_session VALUES
    ('30000000-0000-0000-0000-000000000001', 'SESSAO-SECRETA-$random', 0, 0, 1800, 9999999999999, 'principal');
INSERT INTO flow.spring_session_attributes VALUES
    ('30000000-0000-0000-0000-000000000001', 'ATRIBUTO-SECRETO-$random', '\x01');
SQL
original=$(digest flow)
grep -q '^flow.spring_session 1 ' <<<"$original" || fail "a sessão de teste não foi inserida"
ok "esquema até V$latest e dados inventados em projeto isolado ($project)"

# --- backup ------------------------------------------------------------------
export XDG_DATA_HOME="$work/dados do usuário"
directory=$XDG_DATA_HOME/flow/backups
(cd / && succeeds "$scripts/backup.sh")
dumps=("$directory"/*.dump)
dump=${dumps[0]}
[[ ${#dumps[@]} == 1 && -f $dump ]] || fail "backup não encontrado no diretório padrão"
[[ ${dump##*/} =~ ^flow-[0-9]{8}T[0-9]{6}Z\.dump$ ]] || fail "nome inesperado: $dump"
[[ $(stat -c %a "$directory") == 700 && $(stat -c %a "$dump") == 600 &&
    $(stat -c %a "$dump.sha256") == 600 ]] || fail "permissões incorretas"
(cd "$directory" && sha256sum --check --quiet "${dump##*/}.sha256") || fail ".sha256 não confere"
[[ -z $(find "$directory" -name '.partial-*') ]] || fail "sobrou arquivo temporário"
ok "nome, permissões 700/600, soma e nenhum temporário"

dc exec -T database pg_restore --list <"$dump" >"$work/list"
for entry in 'TABLE flow users' 'TABLE DATA flow tasks' 'TABLE DATA flow audit_entries' \
    'TABLE DATA public flyway_schema_history' 'TABLE flow spring_session'; do
    grep -qF " $entry " "$work/list" || fail "falta no conteúdo: $entry"
done
! grep -q 'TABLE DATA flow spring_session' "$work/list" || fail "há dados de sessão"
dc exec -T database pg_restore --file=- <"$dump" >"$work/plain.sql"
! grep -qE "SESSAO-SECRETA|ATRIBUTO-SECRETO|$FLOW_DATABASE_PASSWORD|CREATE ROLE|PASSWORD '" "$work/plain.sql" ||
    fail "o backup contém segredo"
! grep -aqF "$FLOW_DATABASE_PASSWORD" "$dump" || fail "o backup contém a senha do banco"
ok "conteúdo completo, sem dados de sessão, papéis ou senha do banco"

# --- restore -----------------------------------------------------------------
(cd / && succeeds "$scripts/restore.sh" "$dump" flow_copy)
grep -qF "Contas: 2" "$work/log" && grep -qF "Tarefas: 2" "$work/log" &&
    grep -qF "auditoria: 2" "$work/log" && grep -qF "aplicada: $latest" "$work/log" ||
    fail "resumo incorreto"
[[ $(without_sessions <<<"$(digest flow_copy)") == "$(without_sessions <<<"$original")" ]] ||
    fail "linhas restauradas diferentes"
[[ $(grep -c '^flow\.spring_session[a-z_]* 0 ' <<<"$(digest flow_copy)") == 2 ]] || fail "sessões restauradas"
[[ $(structure flow_copy) == "$(structure flow)" ]] || fail "restrições ou índices diferentes"
refuses users_email_unique sql flow_copy "INSERT INTO flow.users (id, email, created_at, display_name)
    VALUES (gen_random_uuid(), 'joao@example.invalid', now(), 'João Ávila')"
refuses tasks_user_fk sql flow_copy "INSERT INTO flow.tasks
    (id, user_id, title, description, priority, due_date, completed_at, created_at, updated_at, version) VALUES (gen_random_uuid(), gen_random_uuid(),
    'x', NULL, 'LOW', NULL, NULL, now(), now(), 0)"
succeeds "$scripts/restore.sh" "$dump"
[[ $(databases | grep -cE '^flow_restore_[0-9]{8}t[0-9]{6}z$') == 1 ]] || fail "nome padrão inesperado"
ok "restauração idêntica por tabela, restrições em vigor e nome padrão"

# --- refusals ----------------------------------------------------------------
before=$(databases)
cp -- "$dump" "$work/sem soma.dump"
{ cat -- "$dump"; printf 'x'; } >"$work/alterado.dump"
cp -- "$dump.sha256" "$work/alterado.dump.sha256"
head -c 3000 -- "$dump" >"$work/truncado.dump"
(cd "$work" && sha256sum truncado.dump >truncado.dump.sha256)
printf 'isto não é um backup' >"$work/lixo.dump"
(cd "$work" && sha256sum lixo.dump >lixo.dump.sha256)

pids=()
expect_refusal() { refuses "$@" & pids+=($!); }
for name in flow postgres template0 template1; do
    expect_refusal reservado "$scripts/restore.sh" "$dump" "$name"
done
for name in Flow_X 1abc a-b 'a;drop database flow' '' "a$(printf 'b%.0s' {1..63})"; do
    expect_refusal inválido "$scripts/restore.sh" "$dump" "$name"
done
expect_refusal "já existe" "$scripts/restore.sh" "$dump" flow_copy
expect_refusal "não há" "$scripts/restore.sh" "$work/sem soma.dump" refused_a
expect_refusal "não confere" "$scripts/restore.sh" "$work/alterado.dump" refused_b
expect_refusal "não é um backup" "$scripts/restore.sh" "$work/truncado.dump" refused_c
expect_refusal "não é um backup" "$scripts/restore.sh" "$work/lixo.dump" refused_d
expect_refusal "não confere" "$scripts/verify-backup.sh" "$work/alterado.dump"
for pid in "${pids[@]}"; do wait "$pid" || fail "uma recusa não ocorreu"; done
[[ $(databases) == "$before" ]] || fail "uma recusa alterou a lista de bancos"
succeeds "$scripts/restore.sh" --no-checksum "$work/sem soma.dump" flow_unchecked
ok "recusa de bancos reservados, existentes, nomes inválidos e arquivos sem soma ou corrompidos"

# --- failure in the middle of a restore --------------------------------------
# A check that only holds in its own database makes the data load fail elsewhere.
sql postgres "CREATE DATABASE broken"
psql_in broken <<'SQL'
CREATE TABLE public.first AS SELECT 1 AS n;
CREATE TABLE public.second (n int CHECK (current_database() = 'broken'));
INSERT INTO public.second VALUES (1);
SQL
dc exec -T database pg_dump --username="$FLOW_DATABASE_USERNAME" --format=custom broken >"$work/quebrado.dump" </dev/null
(cd "$work" && sha256sum quebrado.dump >quebrado.dump.sha256)
before=$(databases)
refuses "foi removido" "$scripts/restore.sh" "$work/quebrado.dump" half_restored
[[ $(databases) == "$before" ]] || fail "sobrou banco pela metade ou um banco sumiu"
ok "falha no meio da restauração remove só o banco criado por ela"

# --- disposable verification -------------------------------------------------
env -u FLOW_DATABASE_USERNAME -u FLOW_DATABASE_PASSWORD "$scripts/verify-backup.sh" "$dump" >"$work/verify.log" 2>&1 </dev/null &
good=$!
refuses "NÃO é utilizável" "$scripts/verify-backup.sh" "$work/quebrado.dump" &
bad=$!
wait "$good" || { cat "$work/verify.log" >&2; fail "verificação do backup bom"; }
wait "$bad" || fail "a verificação aceitou um backup quebrado"
grep -qF "Tarefas: 2" "$work/verify.log" || fail "resumo da verificação"
[[ $(verify_containers) == "$verify_before" ]] || fail "sobrou contêiner de verificação"
ok "verificação em contêiner descartável, removido nos dois casos"

# --- backup refusals and failures --------------------------------------------
listing() { find "$directory" -mindepth 1 -printf '%f %s %m\n' | sort; sha256sum -- "$dump"; }
before=$(listing)

mkdir -m 755 "$work/aberto"
chmod 755 "$work/aberto"
refuses "acessível" "$scripts/backup.sh" "$work/aberto"
[[ $(stat -c %a "$work/aberto") == 755 && -z $(ls -A "$work/aberto") ]] || fail "diretório aberto foi alterado"
refuses "dentro do repositório" "$scripts/backup.sh" "$forbidden"
ln -s -- "$repository" "$work/atalho"
refuses "dentro do repositório" "$scripts/backup.sh" "$work/atalho/${forbidden##*/}"
[[ ! -e $forbidden ]] || fail "criou diretório no repositório"
ok "recusa de diretório aberto ou dentro do repositório"

# A stand-in "docker" that damages only the dump.
real_docker=$(command -v docker)
mkdir "$work/bin"
cat >"$work/bin/docker" <<SHIM
#!/usr/bin/env bash
if [[ " \$* " == *" pg_dump "* ]]; then
    case \$FAULT in
        fail) "$real_docker" "\$@" | head -c 500; exit 1 ;;
        truncate) "$real_docker" "\$@" | head -c 3000; exit 0 ;;
        interrupt) "$real_docker" "\$@" | head -c 500; kill -TERM "\$PPID"; exit 0 ;;
    esac
fi
exec "$real_docker" "\$@"
SHIM
chmod 700 "$work/bin/docker"
refuses "pg_dump falhou" env FAULT=fail PATH="$work/bin:$PATH" "$scripts/backup.sh"
refuses "validação" env FAULT=truncate PATH="$work/bin:$PATH" "$scripts/backup.sh"
refuses "interrompido" env FAULT=interrupt PATH="$work/bin:$PATH" "$scripts/backup.sh"
[[ $(listing) == "$before" ]] || fail "falha ou interrupção deixou arquivo"
ok "pg_dump com erro, truncado ou interrompido não deixa arquivo"

# Occupies the names of the next seconds: the script must not overwrite any of them.
now=$(date -u +%s)
taken=$work/ocupado
mkdir -m 700 "$taken"
for offset in {0..20}; do
    echo sentinela >"$taken/flow-$(date -u -d "@$((now + offset))" +%Y%m%dT%H%M%SZ).dump"
done
refuses "já existe" "$scripts/backup.sh" "$taken"
[[ $(cat "$taken"/* | sort | uniq -c | tr -s ' ') == " 21 sentinela" ]] || fail "sobrescreveu ou criou arquivo"
[[ -z $(find "$taken" -name '.partial-*') ]] || fail "sobrou temporário"
FLOW_BACKUP_DIR="$directory" succeeds "$scripts/backup.sh"
[[ $(find "$directory" -name '*.dump' | wc -l) == 2 ]] || fail "o backup anterior não foi preservado"
[[ $(digest flow) == "$original" ]] || fail "o banco original mudou"
ok "nada sobrescrito, backups antigos preservados, banco original intacto"

# --- switching to the restored database (the documented manual step) ----------
switch_to() {
    local restored=$1 kept=$2
    dc exec -T database sh -c 'psql -U "$POSTGRES_USER" -d postgres -v ON_ERROR_STOP=1 --single-transaction \
        -c "ALTER DATABASE flow RENAME TO '"$kept"'" \
        -c "ALTER DATABASE '"$restored"' RENAME TO flow"' >"$work/log" 2>&1 </dev/null
}
! switch_to does_not_exist flow_anterior || fail "troca com banco inexistente deveria falhar"
databases | grep -qx flow || fail "troca malsucedida deixou o cluster sem 'flow'"
switch_to flow_copy flow_anterior || fail "a troca manual falhou"
[[ $(without_sessions <<<"$(digest flow)") == "$(without_sessions <<<"$original")" &&
    $(digest flow_anterior) == "$original" ]] || fail "dados após a troca"
ok "troca manual atômica, mantendo o banco anterior"

# --- volume lost ---------------------------------------------------------------
dc down --volumes >"$work/log" 2>&1 || fail "down -v"
dc up --detach --wait >"$work/log" 2>&1 || fail "o banco não voltou"
succeeds "$scripts/restore.sh" "$dump" flow_recovered
switch_to flow_recovered flow_vazio || fail "a troca após perda do volume falhou"
[[ $(without_sessions <<<"$(digest flow)") == "$(without_sessions <<<"$original")" ]] || fail "recuperação incompleta"
ok "recuperação com o volume perdido"

# --- database stopped ----------------------------------------------------------
dc stop database >"$work/log" 2>&1
before=$(listing)
refuses "não está em execução" "$scripts/backup.sh"
refuses "não está em execução" "$scripts/restore.sh" "$dump" flow_stopped
[[ $(listing) == "$before" ]] || fail "banco parado deixou arquivo"
ok "banco parado: falha sem deixar arquivo"

[[ $(real_state) == "$real_before" ]] || fail "o projeto real 'flow' mudou"
echo "Todos os testes passaram em ${SECONDS}s."
