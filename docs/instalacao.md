# Instalação no computador de uso

O sistema roda inteiro no computador, em Docker: nada fica exposto na internet e não há login (o backend só aceita
chamadas do próprio computador).

## Requisitos

- Windows 10/11 com 8 GB de RAM ou mais e a virtualização ligada na BIOS (o Docker Desktop avisa se não estiver).
- [Docker Desktop](https://www.docker.com/products/docker-desktop/) (grátis para uso pessoal) e
  [Git](https://git-scm.com/download/win).

## Primeira instalação

1. Instale o Docker Desktop (aceite o WSL 2 quando ele pedir e reinicie). Em **Settings → General**, marque
   **Start Docker Desktop when you sign in to your computer**.
2. Clone o projeto numa pasta sincronizada com a nuvem (OneDrive ou Google Drive), para a pasta `backups/` ir junto:

   ```
   git clone https://github.com/RqfaelJr/financeiro-pai.git
   ```

3. Na pasta do projeto, copie `.env.example` para `.env` e troque `troque-esta-senha` por uma senha qualquer.
4. Dê dois cliques em `abrir-financeiro.bat`. A primeira vez demora alguns minutos (o Docker monta as imagens); depois
   o navegador abre em `http://localhost`.
5. Clique com o botão direito em `abrir-financeiro.bat` → **Mostrar mais opções → Enviar para → Área de trabalho (criar
   atalho)** e renomeie o atalho para "Financeiro".

Os containers voltam sozinhos quando o Docker Desktop liga (`restart: unless-stopped`), então no dia a dia basta abrir
`http://localhost` ou usar o atalho, que também liga o Docker se ele estiver desligado.

## Levar os dados de outro computador

Na máquina de origem, faça um backup (Importação → **Fazer backup agora**) e copie o arquivo `.dump` de `backups/` para
a pasta `backups/` da máquina nova. Com o sistema já aberto uma vez na máquina nova (para o banco existir):

```
docker compose stop backend
docker exec financeiro_pai dropdb -U postgres sistema_financeiro
docker exec financeiro_pai createdb -U postgres sistema_financeiro
docker compose run --rm --no-deps --entrypoint pg_restore -e PGPASSWORD=<senha do .env> backend -h db -U postgres -d sistema_financeiro --no-owner /backups/<arquivo>.dump
docker compose start backend
```

O `pg_restore` roda num container avulso com a imagem do backend, porque o backup sai do `pg_dump` 17 e o banco é
Postgres 15. O erro `unrecognized configuration parameter "transaction_timeout"` pode ser ignorado (é um ajuste do
Postgres 17 que o 15 não conhece). As tabelas que forem mais novas que o backup são criadas quando o backend sobe.

## Atualizar o sistema

```
git pull
docker compose up -d --build
```

Os dados ficam no volume `postgres_data` do Docker e não são afetados pela atualização. Faça um backup antes, por
garantia.

## Backups

O botão **Fazer backup agora** (tela de Importação) grava um `.dump` em `backups/`. Com o projeto numa pasta do OneDrive
ou Google Drive, a cópia vai para a nuvem sozinha. Nunca apague o volume do banco (`docker compose down -v`): ele é onde
os dados moram.
