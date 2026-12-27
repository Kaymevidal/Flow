# Operação

Como criar a conta, recuperar o acesso, fazer backup e restaurar. Os comandos partem da raiz do repositório, com `infra/.env` configurado e o banco em execução ([DEVELOPMENT](DEVELOPMENT.md#banco-de-dados-local)).

## Conta

Os dois comandos são locais: não abrem porta, não existem no servidor em execução e não têm rota na API. Tudo é perguntado no terminal, e a senha não aparece ao ser digitada. **Nunca escreva a senha na linha de comando**: ela ficaria no histórico do shell.

Gere o pacote uma vez, e de novo a cada atualização do código:

```bash
cd backend
./mvnw package -DskipTests
```

### Criar a primeira conta

```bash
java -jar target/flow-backend-0.1.0-SNAPSHOT.jar create-account --spring.profiles.active=local
```

O comando pede nome, e-mail (com confirmação) e senha (duas vezes). Se já houver uma conta, ele recusa.

A senha precisa ter de 15 a 128 caracteres e não pode ser só espaços, um único caractere repetido nem o próprio e-mail. Uma frase longa é a opção mais fácil de lembrar.

### Recuperar o acesso

1. **Pare o servidor.** Isso evita que um login simultâneo com a senha antiga continue valendo e zera a espera por tentativas erradas.
2. Execute:

   ```bash
   java -jar target/flow-backend-0.1.0-SNAPSHOT.jar reset-password --spring.profiles.active=local
   ```

3. Inicie o servidor e entre com a senha nova.

A troca encerra todas as sessões e fica registrada na auditoria. Quem tem acesso à máquina e ao `infra/.env` consegue redefinir a senha: a proteção é o acesso ao computador.

### Resultado

| Código de saída | Significado |
|---|---|
| 0 | Alteração feita |
| 1 | Recusado, abandonado ou falhou |
| 2 | Uso incorreto |

Sem um terminal interativo, por exemplo com a entrada redirecionada ou por `./mvnw spring-boot:run`, os comandos recusam. A única opção aceita é `--spring.profiles.active`. Digite as respostas uma a uma: colar tudo de uma vez pode exibir a senha na tela.

Se o comando não iniciar, a causa mais comum é o banco parado. Para ver os detalhes, repita com `LOGGING_LEVEL_ROOT=error` antes de `java`.

## Backup

```bash
scripts/backup.sh
```

Cria `flow-AAAAMMDDTHHMMSSZ.dump` (horário UTC) e um `.sha256` em `~/.local/share/flow/backups`, com acesso só para o seu usuário. Para usar outro diretório, informe-o como argumento ou em `FLOW_BACKUP_DIR`; ele não pode estar no repositório nem ser acessível a outros usuários.

- **O arquivo não é cifrado.** Contém nome, e-mail, hash da senha, tarefas e auditoria.
- Sessões não são copiadas: depois de restaurar, é preciso entrar de novo. `infra/.env` também não é: guarde-o à parte.
- Nada é agendado, enviado ou apagado automaticamente. Backups antigos só saem se você os apagar.
- O `.sha256` detecta corrupção, não adulteração.

### Conferir

```bash
scripts/verify-backup.sh ~/.local/share/flow/backups/ARQUIVO.dump
```

Restaura o arquivo em um contêiner descartável, sem rede, confere e o remove. O banco do Flow não é contatado.

### Copiar para outro dispositivo

O diretório padrão fica fora do volume do Docker, mas no mesmo disco. Para sobreviver à perda do computador, mantenha uma cópia cifrada em outro dispositivo:

```bash
cd ~/.local/share/flow/backups
gpg --symmetric --no-symkey-cache --cipher-algo AES256 -o /media/DISPOSITIVO/ARQUIVO.dump.gpg ARQUIVO.dump
cp ARQUIVO.dump.sha256 /media/DISPOSITIVO/
```

Perder a frase secreta é perder a cópia: guarde-a fora deste computador. Para recuperar, copie os dois arquivos para um diretório privado e, nele:

```bash
(umask 077; gpg -o ARQUIVO.dump --decrypt ARQUIVO.dump.gpg)
```

Depois, confira com `scripts/verify-backup.sh`.

## Restauração

`restore.sh` **só restaura em um banco novo**. Ele recusa `flow` e qualquer nome já existente, e não há opção para sobrescrever. Restaure apenas backups seus: o conteúdo do arquivo é executado com a conta administradora do banco.

```bash
scripts/restore.sh ~/.local/share/flow/backups/ARQUIVO.dump flow_restaurado
```

Ao final, ele mostra a versão das migrações e as quantidades de contas, tarefas e registros. Até aqui, o banco em uso não mudou.

### Passar a usar o banco restaurado

1. Pare o servidor e feche outros clientes ligados ao banco.
2. Se o banco atual ainda funcionar, faça um backup dele.
3. Troque os nomes. As duas trocas acontecem juntas ou nenhuma acontece:

   ```bash
   docker compose -f infra/compose.yaml exec database sh -c 'psql -U "$POSTGRES_USER" -d postgres -v ON_ERROR_STOP=1 --single-transaction \
     -c "ALTER DATABASE flow RENAME TO flow_anterior_AAAAMMDD" \
     -c "ALTER DATABASE flow_restaurado RENAME TO flow"'
   ```

4. Inicie o servidor e confira os dados. A senha volta a ser a da época do backup.

O banco anterior continua guardado como `flow_anterior_AAAAMMDD`. Para voltar atrás, faça as trocas no sentido inverso. Só o apague depois de ter certeza.

### Se o volume foi perdido

1. Confira se `infra/.env` existe. A senha pode ser nova.
2. Suba o banco: `docker compose -f infra/compose.yaml up -d --wait`.
3. Siga os passos acima, renomeando o `flow` vazio para `flow_vazio`.

## Testar os scripts

```bash
scripts/test-backup.sh
```

Usa um projeto Docker próprio, com nome único e dados inventados, e o remove ao final. Não toca no banco do Flow.
