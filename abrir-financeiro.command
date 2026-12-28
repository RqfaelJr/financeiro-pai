#!/bin/bash
# Abre o Sistema Financeiro: atualiza pelo GitHub, liga o Docker, sobe os containers e abre o navegador
# (dois cliques no Finder).
#
# Tudo fica dentro de main(): o bash lê a função inteira antes de rodar, então o git pull pode trocar este arquivo
# sem bagunçar a execução em andamento.

main() {
    cd "$(dirname "$0")" || exit 1

    if [ ! -f .env ]; then
        echo "Falta o arquivo .env com a senha do banco."
        echo "Copie o .env.example para .env e troque a senha. Veja docs/instalacao.md."
        read -r -p "Tecle Enter para fechar."
        exit 1
    fi

    # Atualiza o sistema; sem internet (ou com o pull recusado) segue com a versão que já está no computador
    if [ -z "$SCF_ATUALIZADO" ]; then
        echo "Buscando atualizações..."
        antes=$(git rev-parse HEAD 2>/dev/null)
        if GIT_TERMINAL_PROMPT=0 git pull --ff-only --quiet; then
            depois=$(git rev-parse HEAD)
            # Se o próprio atalho mudou, roda a versão nova dele
            if [ "$antes" != "$depois" ] && ! git diff --quiet "$antes" "$depois" -- abrir-financeiro.command; then
                SCF_ATUALIZADO=1 exec bash "$PWD/abrir-financeiro.command"
            fi
        else
            echo "Não foi possível atualizar agora; abrindo a versão atual."
        fi
    fi

    # Liga o Docker Desktop se ele ainda não estiver rodando
    if ! docker info >/dev/null 2>&1; then
        echo "Ligando o Docker, aguarde..."
        open -a Docker
        for _ in $(seq 1 90); do
            sleep 2
            docker info >/dev/null 2>&1 && break
        done
        if ! docker info >/dev/null 2>&1; then
            echo "O Docker não ligou. Abra o Docker Desktop manualmente e tente de novo."
            read -r -p "Tecle Enter para fechar."
            exit 1
        fi
    fi

    # --build: depois de uma atualização as imagens são refeitas; sem mudança no código o cache deixa isso rápido
    echo "Iniciando o sistema..."
    if ! docker compose up -d --build; then
        echo "Não foi possível iniciar o sistema."
        read -r -p "Tecle Enter para fechar."
        exit 1
    fi

    # Espera o backend responder antes de abrir o navegador
    respondeu=false
    for _ in $(seq 1 60); do
        if curl -s -o /dev/null http://localhost:8080/api/v1; then respondeu=true; break; fi
        sleep 2
    done
    if [ "$respondeu" != true ]; then
        echo "O sistema não respondeu. Últimas mensagens do backend:"
        docker compose logs --tail 30 backend
        read -r -p "Tecle Enter para fechar."
        exit 1
    fi

    open http://localhost
    echo "Sistema aberto no navegador. Pode fechar esta janela."
}

main "$@"
exit
