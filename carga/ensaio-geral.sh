#!/bin/bash
# Ensaio geral: zera o banco, importa a carga e simula janeiro/2027 (valores fictícios).
# Uso: carga/ensaio-geral.sh [pacote.json]   — PLANILHA=painel.xlsx importa também o orçamento da aba 6.
# ATENÇÃO: apaga o volume do Postgres (docker compose down -v). Não rodar depois da carga real.
# Sobe o backend em modo ensaio (SCF_ENSAIO=true) para fechar janeiro antes de 31/01/2027.
set -u
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
PACOTE=${1:-$RAIZ/carga/pacote-carga-inicial-2027.json}
API=localhost:8080/api/v1
TMP=$(mktemp)

if [ "${PULAR_RESET:-0}" != 1 ]; then
  if [ "$(curl -s $API/contas 2>/dev/null | jq 'length' 2>/dev/null || echo 0)" != 0 ] && [ "${CONFIRMAR_RESET:-0}" != 1 ]; then
    echo "O banco já tem contas. Para apagá-lo e refazer o ensaio, rode com CONFIRMAR_RESET=1." >&2
    exit 1
  fi
  echo "== Reset do banco =="
  (cd "$RAIZ" && docker compose down -v >/dev/null 2>&1 && SCF_ENSAIO=true docker compose up -d >/dev/null 2>&1)
  for i in $(seq 1 60); do curl -sf -o /dev/null $API/contas && break; sleep 2; done
fi

req() { # método caminho [json]
  if [ $# -ge 3 ]; then printf '%s' "$3" > "$TMP"; set -- "$1" "$2" --data-binary "@$TMP"; fi
  curl -s -w '\n%{http_code}' -X "$1" "$API$2" -H 'Content-Type: application/json; charset=utf-8' "${@:3}"
}
show() { local r; r=$("$@"); echo "[$(echo "$r" | tail -1)] $2 $(echo "$r" | sed '$d' | head -c 180)"; }

echo "== Carga =="
printf '' > "$TMP"
curl -s -X POST "$API/importacao/pacote-carga-inicial" -H 'Content-Type: application/json' --data-binary "@$PACOTE" \
  | jq -c '{contasCriadas, contratosCriados, aberturas}'
CONTAS=$(curl -s $API/contas)
id() { echo "$CONTAS" | jq -r --arg c "$1" '.[] | select(.codigo==$c) | .id'; }
p() { printf '{"contaId":%s,"natureza":"%s","valor":%s}' "$(id "$1")" "$2" "$3"; }
lanc() { show req POST /lancamentos "{\"data\":\"$1\",\"historico\":\"$2\",\"titularidade\":\"$3\",\"partidas\":[$4]}"; }
contrato() { curl -s $API/contratos | jq -r --arg n "$1" '.[] | select(.numeroContrato==$n) | .id'; }
pagar() { local c; c=$(contrato "$1"); show req POST /contratos/$c/pagamentos "$(curl -s "$API/contratos/$c/pagamentos/sugestao?data=$2")"; }
doze() { printf '[%s]' "$(yes "$1" | head -12 | paste -sd,)"; }
teto() { show req POST /orcamento/itens "{\"exercicio\":2027,\"contaId\":$(id "$1"),\"rubrica\":\"$2\",\"titularidade\":\"COMUM\",\"grupo\":\"GASTO_VARIAVEL\",\"valores\":$(doze "$3"),\"motivo\":\"Ensaio geral\"}"; }
bp() { curl -s "$API/relatorios/bp?data=$1&titularidade=$2" | jq -r --arg t "$2" '"\($t): Ativo \(.totalAtivo)  Passivo \(.totalPassivo)  PL \(.totalPatrimonioLiquido)  resultado \(.resultadoExercicio)  P+PL \(.totalPassivoEPatrimonioLiquido)"'; }

echo "== BP de abertura =="
for t in CONSOLIDADO RAFAEL MARISA COMUM; do bp 2027-01-01 $t; done

# Códigos (sobrescritos por variáveis para testar outro plano de contas)
C_SAUDE=${C_SAUDE:-3.3.1.01}; C_PENSAO=${C_PENSAO:-3.2.1.01}; C_VA=${C_VA:-3.2.2.01}
C_V_ALIM=${C_V_ALIM:-3.2.2.03}; C_V_SAUDE=${C_V_SAUDE:-3.3.2.01}; C_V_TRANSP=${C_V_TRANSP:-3.4.2.01}; C_V_LAZER=${C_V_LAZER:-3.6.1.03}

if [ -n "${PLANILHA:-}" ]; then
  echo "== Orçamento 2027 pela planilha (aba 6) =="
  for sim in true false; do
    curl -s -X POST "$API/importacao/orcamento?exercicio=2027&simular=$sim" -H 'Content-Type: application/octet-stream'       --data-binary "@$PLANILHA" | jq -c '{simulacao, itensCriados, itensAlterados, codigo, mensagem, avisos: (.avisos // [] | length)}'
  done
  curl -s "$API/orcamento/teto-variavel?data=2027-01-01" | jq -c '{tetoMes: .mes.teto, tetoSemana: .semana.teto}'
else
  echo "== Tetos variáveis (Norma 3) =="
  teto $C_V_ALIM "Alimentação" 1100; teto $C_V_SAUDE "Farmácia" 100; teto $C_V_TRANSP "Transporte" 100; teto $C_V_LAZER "Lazer" 300
fi

echo "== Folha Rafael 05/01 (transitória 1.1.3.01) =="
lanc 2027-01-05 "Folha jan/27 — bruto Rafael" RAFAEL "$(p 1.1.3.01 D 9924.34),$(p 4.1.1.01 C 9924.34)"
lanc 2027-01-05 "Folha jan/27 — previdência e plano de saúde" RAFAEL "$(p 1.2.2.01 D 362.90),$(p $C_SAUDE D 794.04),$(p 1.1.3.01 C 1156.94)"
for n in 213286840 218971702 3144009 31446550 3181817; do pagar $n 2027-01-05; done
lanc 2027-01-05 "Folha jan/27 — líquido Rafael" RAFAEL "$(p 1.1.1.01 D 5220.00),$(p 1.1.3.01 C 5220.00)"
echo "== Folha Marisa 05/01 =="
lanc 2027-01-05 "Folha jan/27 — bruto Marisa" MARISA "$(p 1.1.3.01 D 2986.02),$(p 4.1.1.02 C 2986.02)"
pagar BB-MARISA 2027-01-05
lanc 2027-01-05 "Folha jan/27 — líquido Marisa" MARISA "$(p 1.1.1.01 D 2200.00),$(p 1.1.3.01 C 2200.00)"
echo "== Débito em conta e despesas =="
pagar 219535968 2027-01-10
lanc 2027-01-08 "Pensão Ana jan/27" RAFAEL "$(p $C_PENSAO D 366.24),$(p 1.1.1.01 C 366.24)"
lanc 2027-01-12 "Celesc jan/27" COMUM "$(p 3.1.2.01 D 658.00),$(p 1.1.1.01 C 658.00)"
lanc 2027-01-15 "Supermercado VA" COMUM "$(p $C_VA D 550.00),$(p 1.1.2.01 C 550.00)"
lanc 2027-01-16 "Feira e mercado" COMUM "$(p $C_V_ALIM D 950.00),$(p 1.1.1.01 C 950.00)"
curl -s "$API/orcamento/teto-variavel?data=2027-01-16" | jq -c '{mes: .mes | {teto, consumido, nivel}, semana: .semana | {teto, consumido, nivel}}'

echo "== Relatórios de janeiro =="
curl -s "$API/relatorios/balancete?inicio=2027-01-01&fim=2027-01-31" | jq -c '{totalDebitos, totalCreditos} + (.linhas // .contas // [] | map(select(.codigo=="1.1.3.01" or .codigo=="1.1.1.01")) | {transitoria_e_banco: map({codigo, saldoFinal})})'
for t in CONSOLIDADO RAFAEL MARISA COMUM; do bp 2027-01-31 $t; done
curl -s "$API/relatorios/dre?periodicidade=MES&ano=2027&periodo=1" | jq -c '{dre: {totalReceitas, totalDespesas, resultado}}'
curl -s "$API/painel/radar?data=2027-01-20" | jq -c '{radar: {semaforo, deficitTrimestral, meses: [.meses[] | {mes, saldoFinal}]}}'
curl -s "$API/contratos/avalanche" | jq -c '.ativos // . | .[0:3] | map({credor, taxaMensal, saldoAtual})? // .' | head -c 300; echo

for c in 1.1.1.01 1.1.3.01; do
  curl -s "$API/relatorios/razao?conta=$c&inicio=2027-01-01&fim=2027-01-31" | jq -c '{razao: .codigo, lancamentos: (.linhas | length), saldoFinal}'
done
echo "== Selos do exercício (pacote de auditoria) =="
for t in CONSOLIDADO RAFAEL MARISA COMUM; do
  curl -s "$API/exportacao/pacote-auditoria?exercicio=2027&titularidade=$t" | jq -r --arg t "$t" '"\($t): " + (.validacoes | map("\(.relatorio)=\(.ok)") | join(" "))'
done

echo "== Fechamento de janeiro =="
show req GET /periodos/2027-01/pre-validacao
show req POST /periodos/2027-01/fechar '{"saldoBancoConferido":true,"parcelasConferidas":true}'
lanc 2027-01-20 "Lançamento em mês fechado (deve dar 422)" COMUM "$(p 3.1.2.01 D 1.00),$(p 1.1.1.01 C 1.00)"
show req POST /periodos/2027-01/reabrir '{"justificativa":"Ensaio geral: reabertura"}'
echo "Ao terminar: docker compose up -d (sem SCF_ENSAIO) volta a trava de data do fechamento."
rm -f "$TMP"
