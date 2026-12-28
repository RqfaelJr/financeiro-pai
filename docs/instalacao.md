# Instalação no computador de uso (Mac)

O sistema roda inteiro no computador, em Docker: nada fica exposto na internet e não há login (o backend só aceita
chamadas do próprio computador). Ele só liga quando alguém abre o atalho; não sobe sozinho com o Mac.

## Requisitos

- macOS recente com 8 GB de RAM ou mais (Intel ou Apple Silicon: as imagens têm as duas versões).
- [Docker Desktop](https://www.docker.com/products/docker-desktop/) (grátis para uso pessoal; baixe a versão do chip do
  Mac: Apple Silicon ou Intel).
- Git: no Terminal, `git --version`. Se não estiver instalado, o macOS oferece instalar as Ferramentas de Linha de
  Comando; aceite.

## Primeira instalação

1. Instale o Docker Desktop (arraste para Aplicativos e abra uma vez para aceitar os termos). Em **Settings → General**,
   desmarque **Start Docker Desktop when you sign in to your computer**: quem liga o Docker é o atalho.
2. No Terminal, clone o projeto (por exemplo, nos Documentos):

   ```
   cd ~/Documents
   git clone https://github.com/RqfaelJr/financeiro-pai.git
   cd financeiro-pai
   cp .env.example .env
   open -e .env
   ```

   No TextEdit que abrir, troque `troque-esta-senha` por uma senha qualquer e salve.
3. No Finder, dê dois cliques em `abrir-financeiro.command`. A primeira vez demora alguns minutos (o Docker monta as
   imagens); depois o navegador abre em `http://localhost`, com o sistema vazio.
4. Carregue os dados pela tela **Importação / Exportação**, com o pacote JSON de carga inicial.
5. Para ter o atalho à mão, arraste `abrir-financeiro.command` para o lado direito do Dock (perto da Lixeira), ou
   clique nele com o botão direito → **Criar Atalho** e leve o atalho para a Mesa.

## No dia a dia

- **Abrir:** dois cliques no atalho. Ele liga o Docker, sobe o sistema e abre o navegador; a janela do Terminal pode
  ser fechada depois.
- **Fechar:** clique na baleia do Docker na barra de menus → **Quit Docker Desktop**. O sistema para junto e os dados
  ficam guardados.

## Atualizar o sistema

É automático: toda vez que abre, o atalho busca a versão nova no GitHub (`git pull`) e refaz as imagens com ela. Sem
internet, ele avisa e abre a versão que já está no computador. Se o navegador ainda mostrar a versão anterior,
recarregue com **⌘ Command + Shift + R**.

Os dados ficam no volume `postgres_data` do Docker e não são afetados pela atualização. Faça um backup antes, por
garantia.

## Backups

O botão **Fazer backup agora** (tela Importação / Exportação) grava um `.dump` na pasta `backups/` do projeto. De vez em quando,
copie o mais recente para um pendrive ou para a nuvem: se o disco do Mac falhar, o banco e os backups vão juntos. Nunca
apague o volume do banco (`docker compose down -v`): ele é onde os dados moram.

### Restaurar um backup

Com o `.dump` na pasta `backups/` e o Docker ligado, no Terminal, na pasta do projeto:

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

## Problemas

**Abre uma versão antiga do sistema** ou o atalho acusa `container name ... is already in use`: há containers de uma
instalação anterior (outra pasta) com os mesmos nomes. Para ver de qual pasta cada um veio:

```
docker ps -a --format '{{.Names}}  {{.Label "com.docker.compose.project.working_dir"}}'
```

Na pasta certa, apague os containers (o banco fica no volume e não é apagado) e abra de novo pelo atalho:

```
docker rm -f financeiro_pai sistema-financeiro-backend sistema-financeiro-frontend
```
