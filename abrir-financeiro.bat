@echo off
chcp 65001 >nul
title Sistema Financeiro
cd /d "%~dp0"

if not exist ".env" (
    echo Falta o arquivo .env com a senha do banco.
    echo Copie o .env.example para .env e troque a senha. Veja docs\instalacao.md.
    pause
    exit /b 1
)

rem Liga o Docker Desktop se ele ainda não estiver rodando
docker info >nul 2>&1
if errorlevel 1 (
    echo Ligando o Docker, aguarde...
    start "" "%ProgramFiles%\Docker\Docker\Docker Desktop.exe"
    for /l %%i in (1,1,90) do (
        ping -n 3 127.0.0.1 >nul
        docker info >nul 2>&1 && goto docker_pronto
    )
    echo O Docker não ligou. Abra o Docker Desktop manualmente e tente de novo.
    pause
    exit /b 1
)
:docker_pronto

echo Iniciando o sistema...
docker compose up -d
if errorlevel 1 (
    echo Não foi possível iniciar o sistema.
    pause
    exit /b 1
)

rem Espera o backend responder antes de abrir o navegador
for /l %%i in (1,1,60) do (
    curl -s -o nul http://localhost:8080/api/v1 && goto abrir
    ping -n 3 127.0.0.1 >nul
)

:abrir
start "" http://localhost
